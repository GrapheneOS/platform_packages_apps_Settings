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
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.icu.text.Collator
import android.os.Process
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.MutableLiveData
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.app.AppLockActivity
import com.android.internal.app.AppLockPermissionReviewActivity
import com.android.settings.R
import com.android.settingslib.spaprivileged.model.app.AppEntry
import com.android.settingslib.spaprivileged.template.app.AppListItemModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class AppLockListModelTest {

    @JvmField @Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = mock<AppLockRepository>()
    private lateinit var context: Context
    private lateinit var testPackageManager: PackageManager
    private lateinit var model: AppLockListModel
    private val collator = Collator.getInstance()

    private var launchAppPermissionReviewCalled = false
    private var lastReviewType = AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID
    private var lastRecord: AppLockRecord? = null

    private val launchAppPermissionReview: (AppLockRecord, Int) -> Unit = { record, reviewType ->
        launchAppPermissionReviewCalled = true
        lastReviewType = reviewType
        lastRecord = record
    }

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
    private val app4_notSupported_enabled =
        ApplicationInfo().apply {
            packageName = "com.app4"
            uid = 10004
            isAppLockSupported = false
            isAppLockEnabled = true
        }

    @Before
    fun setUp() {
        val activity = composeTestRule.activity
        context = spy(activity)
        testPackageManager = spy(activity.packageManager)
        whenever(context.packageManager).thenReturn(testPackageManager)
        whenever(context.applicationContext).thenReturn(context)

        val testDrawable = mock<Drawable>()
        doReturn(testDrawable)
            .whenever(testPackageManager)
            .getApplicationIcon(any<ApplicationInfo>())
        doReturn(testDrawable).whenever(testPackageManager).getApplicationIcon(any<String>())
        doReturn(testDrawable).whenever(testPackageManager).getUserBadgedIcon(any(), any())

        val injector =
            object : AppLockActivity.Injector() {
                override fun getCallingUid(): Int {
                    return Process.SYSTEM_UID
                }

                override fun getRoleHolders(context: Context, roleName: String): List<String> {
                    return emptyList()
                }
            }
        AppLockActivity.setInjectorForTesting(injector)
        model = AppLockListModel(context, repository, launchAppPermissionReview)
    }

    @After
    fun tearDown() {
        AppLockActivity.setInjectorForTesting(null)
    }

    @Test
    fun transform_filtersSupportedOrEnabledApps() = runTest {
        val userIdFlow = flowOf(UserHandle.myUserId())
        val appListFlow =
            flowOf(listOf(app1_supported, app2_notSupported, app4_notSupported_enabled))
        whenever(repository.getRecentAppsFlow(any())).thenReturn(flowOf(emptyMap()))

        val result = model.transform(userIdFlow, appListFlow).first()

        assertThat(result).hasSize(2)
        assertThat(result.map { it.app.packageName })
            .containsExactly(app1_supported.packageName, app4_notSupported_enabled.packageName)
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
        val record =
            AppLockRecord(
                app = app,
                label = app.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )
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
    fun filter_lockedAtTop_stateUnchanged_returnsSameRecordInstance() = runTest {
        val app =
            ApplicationInfo().apply {
                packageName = "com.test"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val record =
            AppLockRecord(
                app = app,
                label = app.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )
        val recordListFlow = flowOf(listOf(record))

        val initialList =
            model.filter(flowOf(0), SpinnerItem.LockedAtTop.ordinal, recordListFlow).first()

        // Filter call when option remains LockedAtTop and state is unchanged.
        val updatedList =
            model.filter(flowOf(0), SpinnerItem.LockedAtTop.ordinal, recordListFlow).first()

        assertThat(updatedList[0]).isSameInstanceAs(initialList[0])
    }

    @Test
    fun filter_recentAllOptions_doNotReloadAppLockEnabledInitiallySnapshot() = runTest {
        val app =
            ApplicationInfo().apply {
                packageName = "com.test"
                isAppLockSupported = true
                isAppLockEnabled = false
            }
        val record =
            AppLockRecord(
                app = app,
                label = app.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )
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
        val recordA =
            AppLockRecord(
                app = appA,
                label = appA.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )

        // Create another app that was initially App Lock enabled.
        val appZ =
            ApplicationInfo().apply {
                packageName = "com.test.stable2"
                isAppLockSupported = true
                isAppLockEnabled = true
            }
        val recordZ =
            AppLockRecord(
                app = appZ,
                label = appZ.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )

        // Simulate in-place state change (toggle ON).
        appA.isAppLockEnabled = true

        val comparator = model.getComparator(SpinnerItem.LockedAtTop.ordinal)
        val entryA = AppEntry(recordA, appA.packageName, collator.getCollationKey(appA.packageName))
        val entryZ = AppEntry(recordZ, appZ.packageName, collator.getCollationKey(appZ.packageName))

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
        val appLocked =
            ApplicationInfo().apply {
                packageName = "com.locked"
                isAppLockEnabled = true
            }
        val recordAppLockEnabled =
            AppLockRecord(
                app = appLocked,
                label = appLocked.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )
        val appUnlocked =
            ApplicationInfo().apply {
                packageName = "com.unlocked"
                isAppLockEnabled = false
            }
        val recordAppLockDisabled =
            AppLockRecord(
                app = appUnlocked,
                label = appUnlocked.packageName,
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
        val recordA =
            AppLockRecord(
                app = appA,
                label = appA.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )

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
        val appLocked =
            ApplicationInfo().apply {
                packageName = "com.locked"
                isAppLockEnabled = true
            }
        val recordAppLockEnabled =
            AppLockRecord(
                app = appLocked,
                label = appLocked.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )
        val appUnlocked =
            ApplicationInfo().apply {
                packageName = "com.unlocked"
                isAppLockEnabled = false
            }
        val recordAppLockDisabled =
            AppLockRecord(
                app = appUnlocked,
                label = appUnlocked.packageName,
                controller = mock(),
                lastTimeUsed = 0L,
            )

        assertThat(model.getGroupTitle(SpinnerItem.Recent.ordinal, recordAppLockEnabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.Recent.ordinal, recordAppLockDisabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.All.ordinal, recordAppLockEnabled)).isNull()
        assertThat(model.getGroupTitle(SpinnerItem.All.ordinal, recordAppLockDisabled)).isNull()
    }

    @Test
    fun appItem_togglePhotosAppOn_launchesPermissionReviewDialog() {
        testToggleAppLock(
            packageName = TEST_PHOTOS_PACKAGE,
            initialEnabled = false,
            mockAsPhotosApp = true,
        ) { record, controller ->
            assertThat(launchAppPermissionReviewCalled).isTrue()
            assertThat(lastReviewType).isEqualTo(AppLockPermissionReviewActivity.REVIEW_TYPE_PHOTOS)
            assertThat(lastRecord).isEqualTo(record)
            verify(controller, never()).setEnabled(any())
        }
    }

    @Test
    fun appItem_toggleFilesAppOn_launchesPermissionReviewDialog() {
        testToggleAppLock(
            packageName = TEST_FILES_PACKAGE,
            initialEnabled = false,
            mockAsFilesApp = true,
        ) { record, controller ->
            assertThat(launchAppPermissionReviewCalled).isTrue()
            assertThat(lastReviewType).isEqualTo(AppLockPermissionReviewActivity.REVIEW_TYPE_FILES)
            assertThat(lastRecord).isEqualTo(record)
            verify(controller, never()).setEnabled(any())
        }
    }

    @Test
    fun appItem_togglePhotosAppOff_disablesDirectlyWithoutPermissionReview() {
        testToggleAppLock(
            packageName = TEST_PHOTOS_PACKAGE,
            initialEnabled = true,
            mockAsPhotosApp = true,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(false)
        }
    }

    @Test
    fun appItem_toggleFilesAppOff_disablesDirectlyWithoutPermissionReview() {
        testToggleAppLock(
            packageName = TEST_FILES_PACKAGE,
            initialEnabled = true,
            mockAsFilesApp = true,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(false)
        }
    }

    @Test
    fun appItem_toggleAppForAppLockEnablement_onEnablementSuccess_doesNotShowToast() {
        testToggleAppLock(
            packageName = "com.normal",
            initialEnabled = false,
            stubControllerSetEnabledResult = true,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(true)
            verify(context, never())
                .getString(
                    eq(com.android.internal.R.string.enable_app_lock_failure_toast_message),
                    any(),
                )
        }
    }

    @Test
    fun appItem_toggleAppForAppLockEnablement_onEnablementFailure_showsFailureToast() {
        testToggleAppLock(
            packageName = "com.normal",
            initialEnabled = false,
            stubControllerSetEnabledResult = false,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(true)

            verify(context)
                .getString(
                    com.android.internal.R.string.enable_app_lock_failure_toast_message,
                    "com.normal",
                )
        }
    }

    @Test
    fun appItem_toggleAppForAppLockDisablement_onDisablementSuccess_doesNotShowToast() {
        testToggleAppLock(
            packageName = "com.normal",
            initialEnabled = true,
            stubControllerSetEnabledResult = true,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(false)
            verify(context, never())
                .getString(
                    eq(com.android.internal.R.string.enable_app_lock_failure_toast_message),
                    any(),
                )
        }
    }

    @Test
    fun appItem_toggleAppForAppLockDisablement_onDisablementFailure_doesNotShowToast() {
        testToggleAppLock(
            packageName = "com.normal",
            initialEnabled = true,
            stubControllerSetEnabledResult = false,
        ) { _, controller ->
            assertThat(launchAppPermissionReviewCalled).isFalse()
            verify(controller).setEnabled(false)
            verify(context, never())
                .getString(
                    eq(com.android.internal.R.string.enable_app_lock_failure_toast_message),
                    any(),
                )
        }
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
                label = label,
                controller = mock(),
                lastTimeUsed = lastTimeUsed,
            )
        return AppEntry(
            record = record,
            label = label,
            labelCollationKey = collator.getCollationKey(label),
        )
    }

    /** Simulates toggling an app's App Lock switch state and runs custom verification. */
    private fun testToggleAppLock(
        packageName: String,
        initialEnabled: Boolean,
        mockAsPhotosApp: Boolean = false,
        mockAsFilesApp: Boolean = false,
        stubControllerSetEnabledResult: Boolean? = null,
        verifyAction: (record: AppLockRecord, controller: AppLockController) -> Unit,
    ) {
        val app =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.uid = TEST_UID
                this.isAppLockSupported = true
                this.isAppLockEnabled = initialEnabled
                if (mockAsPhotosApp || mockAsFilesApp) {
                    this.flags = this.flags or ApplicationInfo.FLAG_SYSTEM
                }
            }
        doReturn(app)
            .whenever(testPackageManager)
            .getApplicationInfo(eq(packageName), any<PackageManager.ApplicationInfoFlags>())

        val controller = mock<AppLockController>()
        val record =
            AppLockRecord(
                app = app,
                label = packageName,
                controller = controller,
                lastTimeUsed = 0L,
            )
        whenever(controller.isEnabled).thenReturn(MutableLiveData(initialEnabled))
        stubControllerSetEnabledResult?.let { result ->
            whenever(controller.setEnabled(any())).thenReturn(result)
        }

        doAnswer { invocation ->
                val intent = invocation.getArgument<Intent?>(/* index= */ 0)
                val matchesPhotos =
                    mockAsPhotosApp && intent?.hasCategory(Intent.CATEGORY_APP_GALLERY) == true
                val matchesFiles =
                    mockAsFilesApp && intent?.hasCategory(Intent.CATEGORY_APP_FILES) == true
                if (matchesPhotos || matchesFiles) {
                    ResolveInfo()
                } else {
                    null
                }
            }
            .whenever(testPackageManager)
            .resolveActivity(any<Intent>(), any<PackageManager.ResolveInfoFlags>())

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                with(model) {
                    AppListItemModel(record = record, label = packageName, summary = { "" })
                        .AppItem()
                }
            }
        }

        composeTestRule.onNodeWithText(packageName).performClick()

        verifyAction(record, controller)
    }

    companion object {
        private const val TEST_PHOTOS_PACKAGE = "com.photos"
        private const val TEST_FILES_PACKAGE = "com.files"
        private const val TEST_UID = 10001
    }
}
