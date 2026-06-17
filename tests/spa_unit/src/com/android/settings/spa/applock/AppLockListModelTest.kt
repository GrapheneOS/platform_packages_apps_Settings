/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.spa.applock

import android.content.Context
import android.content.pm.ApplicationInfo
import android.icu.text.Collator
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settingslib.spaprivileged.model.app.AppEntry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.`when` as whenever
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class AppLockListModelTest {

    @JvmField @Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    private val repository = mock<AppLockRepository>()
    private lateinit var context: Context
    private lateinit var model: AppLockListModel
    private val collator = Collator.getInstance()

    private val app1_supported =
        ApplicationInfo().apply {
            packageName = "com.app1"
            uid = 10001
            isAppLockSupported = true
        }
    private val app2_notSupported =
        ApplicationInfo().apply {
            packageName = "com.app2"
            uid = 10002
            isAppLockSupported = false
        }
    private val app3_profile =
        ApplicationInfo().apply {
            packageName = "com.app3"
            uid = 1010001
            isAppLockSupported = true
        }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        model = AppLockListModel(context, repository)
    }

    @Test
    fun transform_filtersSupportedApps() = runTest {
        val userIdFlow = flowOf(UserHandle.myUserId())
        val appListFlow = flowOf(listOf(app1_supported, app2_notSupported))
        whenever(repository.getRecentAppsFlow(any())).thenReturn(flowOf(emptyMap()))

        val result = model.transform(userIdFlow, appListFlow).first()

        assertThat(result).hasSize(1)
        assertThat(result[0].app.packageName).isEqualTo(app1_supported.packageName)
    }

    @Test
    fun transform_mapsRecordsWithRecency() = runTest {
        val userIdFlow = flowOf(UserHandle.myUserId())
        val appListFlow = flowOf(listOf(app1_supported))
        whenever(repository.getRecentAppsFlow(any()))
            .thenReturn(flowOf(mapOf(app1_supported.packageName to 5000L)))

        val result = model.transform(userIdFlow, appListFlow).first()

        assertThat(result).hasSize(1)
        assertThat(result[0].app.packageName).isEqualTo(app1_supported.packageName)
        assertThat(result[0].lastTimeUsed).isEqualTo(5000L)
    }

    @Test
    fun transform_multipleUsers_stillFiltersBySupportedApps() = runTest {
        val userIdFlow = flowOf(UserHandle.myUserId())
        // The input list may contain apps from different users. AppLockListModel filters based on
        // isAppLockSupported status, assuming the caller provides relevant apps.
        val appListFlow = flowOf(listOf(app1_supported, app2_notSupported, app3_profile))
        whenever(repository.getRecentAppsFlow(any())).thenReturn(flowOf(emptyMap()))

        val result = model.transform(userIdFlow, appListFlow).first()

        assertThat(result).hasSize(2)
        assertThat(result.map { it.app.packageName })
            .containsExactly(app1_supported.packageName, app3_profile.packageName)
    }

    @Test
    fun filter_lockedAtTop_reloadsAppLockEnabledInitiallySnapshot() = runTest {
        val app =
            ApplicationInfo().apply {
                packageName = "com.test"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val record = AppLockRecord(app = app, controller = mock(), lastTimeUsed = 0L)
        val recordListFlow = flowOf(listOf(record))

        // Initial state load.
        val initialList =
            model.filter(flowOf(0), SpinnerItem.LockedAtTop.ordinal, recordListFlow).first()
        assertThat(initialList[0].isAppLockEnabledInitially).isFalse()

        // Simulate state change (toggle ON).
        app.isAppLockEnabled = true

        // Simulate filter call when option remains LockedAtTop.
        val updatedList =
            model.filter(flowOf(0), SpinnerItem.LockedAtTop.ordinal, recordListFlow).first()
        assertThat(updatedList[0].isAppLockEnabledInitially).isTrue()
    }

    @Test
    fun filter_recentAllOptions_doNotReloadAppLockEnabledInitiallySnapshot() = runTest {
        val app =
            ApplicationInfo().apply {
                packageName = "com.test"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val record = AppLockRecord(app = app, controller = mock(), lastTimeUsed = 0L)
        val recordListFlow = flowOf(listOf(record))

        // Initial state load.
        val initialListRecent =
            model.filter(flowOf(0), SpinnerItem.Recent.ordinal, recordListFlow).first()
        assertThat(initialListRecent[0].isAppLockEnabledInitially).isFalse()

        val initialListAll =
            model.filter(flowOf(0), SpinnerItem.All.ordinal, recordListFlow).first()
        assertThat(initialListAll[0].isAppLockEnabledInitially).isFalse()

        // Simulate state change (toggle ON).
        app.isAppLockEnabled = true

        // Filter calls under other options should not update the snapshot.
        val updatedListRecent =
            model.filter(flowOf(0), SpinnerItem.Recent.ordinal, recordListFlow).first()
        assertThat(updatedListRecent[0].isAppLockEnabledInitially).isFalse()

        val updatedListAll =
            model.filter(flowOf(0), SpinnerItem.All.ordinal, recordListFlow).first()
        assertThat(updatedListAll[0].isAppLockEnabledInitially).isFalse()
    }

    @Test
    fun getComparator_lockedAtTop_ordersLockedFirst() {
        val entryLocked = createAppEntry(packageName = "com.a", isAppLockEnabled = true)
        val entryNotLocked = createAppEntry(packageName = "com.b", isAppLockEnabled = false)

        val comparator = model.getComparator(SpinnerItem.LockedAtTop.ordinal)

        val result = comparator.compare(entryLocked, entryNotLocked)
        assertThat(result).isLessThan(0) // Locked should come first
    }

    @Test
    fun getComparator_lockedAtTop_sameLockStatus_ordersAlphabetically() {
        val entryLabelA =
            createAppEntry(packageName = "com.a", label = "a", isAppLockEnabled = true)
        val entryLabelB =
            createAppEntry(packageName = "com.b", label = "b", isAppLockEnabled = true)

        val comparator = model.getComparator(SpinnerItem.LockedAtTop.ordinal)

        assertThat(comparator.compare(entryLabelA, entryLabelB)).isLessThan(0)
        assertThat(comparator.compare(entryLabelB, entryLabelA)).isGreaterThan(0)
    }

    @Test
    fun getComparator_lockedAtTop_remainStableWhenAppLockStateChanges() {
        val appA =
            ApplicationInfo().apply {
                packageName = "com.test.stable1"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val recordA = AppLockRecord(app = appA, controller = mock(), lastTimeUsed = 0L)

        // Create another app that was initially App Lock enabled.
        val appZ =
            ApplicationInfo().apply {
                packageName = "com.test.stable2"
                isAppLockSupported = true
                isAppLockEnabled = true
            }
        val recordZ = AppLockRecord(app = appZ, controller = mock(), lastTimeUsed = 0L)

        // Simulate in-place state change (toggle ON).
        appA.isAppLockEnabled = true

        val comparator = model.getComparator(SpinnerItem.LockedAtTop.ordinal)
        val entryA = AppEntry(recordA, "A App", collator.getCollationKey("A App"))
        val entryZ = AppEntry(recordZ, "Z App", collator.getCollationKey("Z App"))

        // Even though "A App" (entryA) is alphabetically first, since it was initially App Lock
        // disabled, it should be sorted after "Z App" (entryZ) which was initially App Lock
        // enabled.
        assertThat(comparator.compare(entryZ, entryA)).isLessThan(0)
    }

    @Test
    fun getComparator_recent_ordersByLastTimeUsed() {
        val entryRecent = createAppEntry(packageName = "com.a", lastTimeUsed = 1000L)
        val entryOld = createAppEntry(packageName = "com.b", lastTimeUsed = 500L)

        val comparator = model.getComparator(SpinnerItem.Recent.ordinal)

        assertThat(comparator.compare(entryRecent, entryOld)).isLessThan(0)
        assertThat(comparator.compare(entryOld, entryRecent)).isGreaterThan(0)
    }

    @Test
    fun getComparator_recent_sameLastTimeUsed_ordersAlphabetically() {
        val entryLabelA = createAppEntry(packageName = "com.a", label = "a", lastTimeUsed = 1000L)
        val entryLabelB = createAppEntry(packageName = "com.b", label = "b", lastTimeUsed = 1000L)

        val comparator = model.getComparator(SpinnerItem.Recent.ordinal)

        assertThat(comparator.compare(entryLabelA, entryLabelB)).isLessThan(0)
        assertThat(comparator.compare(entryLabelB, entryLabelA)).isGreaterThan(0)
    }

    @Test
    fun getComparator_all_ordersAlphabetically() {
        val entryLabelA = createAppEntry(packageName = "com.a", label = "a")
        val entryLabelB = createAppEntry(packageName = "com.b", label = "b")

        val comparator = model.getComparator(SpinnerItem.All.ordinal)

        assertThat(comparator.compare(entryLabelA, entryLabelB)).isLessThan(0)
        assertThat(comparator.compare(entryLabelB, entryLabelA)).isGreaterThan(0)
    }

    @Test
    fun getComparator_all_sameLabel_ordersByPackageName() {
        val entryPackageA = createAppEntry(packageName = "com.a", label = "same")
        val entryPackageB = createAppEntry(packageName = "com.b", label = "same")

        val comparator = model.getComparator(SpinnerItem.All.ordinal)

        assertThat(comparator.compare(entryPackageA, entryPackageB)).isLessThan(0)
        assertThat(comparator.compare(entryPackageB, entryPackageA)).isGreaterThan(0)
    }

    @Test
    fun getGroupTitle_lockedAtTop_returnsCorrectTitle() {
        val recordAppLockEnabled =
            AppLockRecord(
                app = ApplicationInfo().apply { isAppLockEnabled = true },
                controller = mock(),
                lastTimeUsed = 0L,
            )
        val recordAppLockDisabled =
            AppLockRecord(
                app = ApplicationInfo().apply { isAppLockEnabled = false },
                controller = mock(),
                lastTimeUsed = 0L,
            )

        assertThat(model.getGroupTitle(SpinnerItem.LockedAtTop.ordinal, recordAppLockEnabled))
            .isEqualTo(context.getString(R.string.app_lock_locked_header))
        assertThat(model.getGroupTitle(SpinnerItem.LockedAtTop.ordinal, recordAppLockDisabled))
            .isEqualTo(context.getString(R.string.app_lock_not_locked_header))
    }

    @Test
    fun getGroupTitle_lockedAtTop_remainStableWhenAppLockStateChanges() {
        val appA =
            ApplicationInfo().apply {
                packageName = "com.test.stable1"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val recordA = AppLockRecord(app = appA, controller = mock(), lastTimeUsed = 0L)

        // Verify initial state is App Lock disabled.
        assertThat(model.getGroupTitle(SpinnerItem.LockedAtTop.ordinal, recordA))
            .isEqualTo(context.getString(R.string.app_lock_not_locked_header))

        // Simulate in-place state change (toggle ON)
        appA.isAppLockEnabled = true

        // Verify group title remains stable.
        assertThat(model.getGroupTitle(SpinnerItem.LockedAtTop.ordinal, recordA))
            .isEqualTo(context.getString(R.string.app_lock_not_locked_header))
    }

    @Test
    fun getGroupTitle_recentAndAll_returnNull() {
        val recordAppLockEnabled =
            AppLockRecord(
                app = ApplicationInfo().apply { isAppLockEnabled = true },
                controller = mock(),
                lastTimeUsed = 0L,
            )
        val recordAppLockDisabled =
            AppLockRecord(
                app = ApplicationInfo().apply { isAppLockEnabled = false },
                controller = mock(),
                lastTimeUsed = 0L,
            )

        assertThat(model.getGroupTitle(SpinnerItem.Recent.ordinal, recordAppLockEnabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.Recent.ordinal, recordAppLockDisabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.All.ordinal, recordAppLockEnabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.All.ordinal, recordAppLockDisabled)).isNull()
    }

    private fun createAppEntry(
        packageName: String,
        isAppLockEnabled: Boolean = false,
        lastTimeUsed: Long = 0L,
        label: String = packageName,
    ): AppEntry<AppLockRecord> {
        val record =
            AppLockRecord(
                app =
                    ApplicationInfo().apply {
                        this.packageName = packageName
                        this.isAppLockEnabled = isAppLockEnabled
                    },
                controller = mock(),
                lastTimeUsed = lastTimeUsed,
            )
        return AppEntry(
            record = record,
            label = label,
            labelCollationKey = collator.getCollationKey(label),
        )
    }
}
