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

package com.android.settings.applications.specialaccess

import android.Manifest.permission.SCHEDULE_EXACT_ALARM
import android.Manifest.permission.USE_EXACT_ALARM
import android.app.AlarmManager
import android.app.compat.CompatChanges
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.PowerExemptionManager
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settings.api.SettingsApiContext
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(
    shadows =
        [ShadowUserManager::class, ShadowCompatChanges::class, MyShadowPowerExemptionManager::class]
)
class AlarmsAndRemindersPackageNameTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private val packageManager = mock<PackageManager>()
    private lateinit var shadowUserManager: ShadowUserManager

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }

        val userManager = context.getSystemService(UserManager::class.java)!!
        shadowUserManager = Shadow.extract(userManager)
        clearCache()
        AppListRepositoryImpl.useCaching = false
        ShadowCompatChanges.reset()
    }

    @After
    fun cleanUp() {
        ShadowUserManager.reset()
        clearCache()
        AppListRepositoryImpl.useCaching = false
        ShadowCompatChanges.reset()
    }

    @Test
    fun getKey_excludeSystemAppsFalse_returnsCorrectKey() {
        assertThat(AlarmsAndRemindersPackageName(excludeSystemApps = false).getKey())
            .isEqualTo("AlarmsAndRemindersPackageName:all")
    }

    @Test
    fun getKey_excludeSystemAppsTrue_returnsCorrectKey() {
        assertThat(AlarmsAndRemindersPackageName(excludeSystemApps = true).getKey())
            .isEqualTo("AlarmsAndRemindersPackageName:non-system")
    }

    @Test
    fun getOptions_filtersCorrectly() {
        runBlocking {
            val app1 = buildAppInfo("package1", uid = 101)
            val app2 = buildAppInfo("package2", uid = 102)
            val app3 = buildAppInfo("package3", uid = 103) // trumped by UseExactAlarm
            val app4 = buildAppInfo("package4", uid = 104) // trumped by PowerAllowList
            val app5 = buildAppInfo("package5", uid = 105) // no ScheduleExactAlarm
            val app6 = buildAppInfo(context.packageName, uid = 106) // excluded as own package

            val pkg1 = buildPackageInfo("package1", SCHEDULE_EXACT_ALARM)
            val pkg2 = buildPackageInfo("package2", SCHEDULE_EXACT_ALARM)
            val pkg3 = buildPackageInfo("package3", SCHEDULE_EXACT_ALARM, USE_EXACT_ALARM)
            val pkg4 = buildPackageInfo("package4", SCHEDULE_EXACT_ALARM)
            val pkg5 = buildPackageInfo("package5", "SOME_OTHER_PERMISSION")
            val pkg6 = buildPackageInfo(context.packageName, SCHEDULE_EXACT_ALARM)

            packageManager.stub {
                on {
                    getInstalledApplicationsAsUser(
                        any<PackageManager.ApplicationInfoFlags>(),
                        anyInt(),
                    )
                } doReturn listOf(app1, app2, app3, app4, app5, app6)
                on {
                    getInstalledPackagesAsUser(any<PackageManager.PackageInfoFlags>(), anyInt())
                } doReturn listOf(pkg1, pkg2, pkg3, pkg4, pkg5, pkg6)
            }

            ShadowCompatChanges.setEnabled(AlarmManager.REQUIRE_EXACT_ALARM_PERMISSION, true)
            ShadowCompatChanges.setEnabled(AlarmManager.ENABLE_USE_EXACT_ALARM, true)

            val powerExemptionManager =
                context.getSystemService(PowerExemptionManager::class.java)!!
            val shadowPower: MyShadowPowerExemptionManager = Shadow.extract(powerExemptionManager)
            shadowPower.addToAllowList(104)

            val options = AlarmsAndRemindersPackageName().getOptions(context, SettingsApiContext(context))

            val packageNames = options.map { it.first.value }
            assertThat(packageNames).containsExactly("package1", "package2")
        }
    }

    private fun buildAppInfo(packageNameString: String, uid: Int = 0): ApplicationInfo =
        ApplicationInfo().apply {
            packageName = packageNameString
            sourceDir = "/data/app/$packageNameString"
            flags = 0
            this.uid = uid
        }

    private fun buildPackageInfo(
        packageNameString: String,
        vararg permissions: String,
    ): PackageInfo =
        PackageInfo().apply {
            packageName = packageNameString
            requestedPermissions = permissions.toList().toTypedArray()
        }
}

@Implements(CompatChanges::class)
class ShadowCompatChanges {
    companion object {
        private val enabledChanges = mutableSetOf<Long>()

        fun setEnabled(changeId: Long, enabled: Boolean) {
            if (enabled) enabledChanges.add(changeId) else enabledChanges.remove(changeId)
        }

        fun reset() {
            enabledChanges.clear()
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, packageName: String, user: UserHandle): Boolean {
            return enabledChanges.contains(changeId)
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, user: UserHandle): Boolean {
            return enabledChanges.contains(changeId)
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, packageName: String): Boolean {
            return enabledChanges.contains(changeId)
        }
    }
}

@Implements(PowerExemptionManager::class)
class MyShadowPowerExemptionManager {
    private val allowListIds = mutableSetOf<Int>()

    @Implementation
    fun __constructor__(context: Context) {
        // Do nothing to avoid NPE in real constructor
    }

    @Implementation
    fun getAllowListedAppIds(includingIdle: Boolean): IntArray {
        return allowListIds.toIntArray()
    }

    fun addToAllowList(uid: Int) {
        allowListIds.add(uid)
    }
}
