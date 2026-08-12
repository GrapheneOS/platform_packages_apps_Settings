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

package com.android.settings.supervision.applimits.data

import android.app.admin.DevicePolicyManager
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.SupervisionManager
import android.app.usage.AppUsageDuration
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.AlarmClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SupervisionAppLimitsRepositoryTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockContext = mock<Context>()
    private val mockPackageManager = mock<PackageManager>()
    private val mockSupervisionManager = mock<SupervisionManager>()
    private val mockResources = mock<Resources>()
    private val mockUserManager = mock<UserManager>()
    private val mockDevicePolicyManager = mock<DevicePolicyManager>()
    private val mockUsageStatsManager = mock<UsageStatsManager>()

    private lateinit var repository: SupervisionAppLimitsRepositoryImpl
    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        whenever(mockContext.packageManager).thenReturn(mockPackageManager)
        whenever(mockContext.resources).thenReturn(mockResources)
        whenever(mockContext.getSystemService(SupervisionManager::class.java))
            .thenReturn(mockSupervisionManager)
        whenever(mockContext.getSystemService(UserManager::class.java)).thenReturn(mockUserManager)
        whenever(mockContext.getSystemService(DevicePolicyManager::class.java))
            .thenReturn(mockDevicePolicyManager)
        whenever(mockContext.getSystemService(UsageStatsManager::class.java))
            .thenReturn(mockUsageStatsManager)

        repository = SupervisionAppLimitsRepositoryImpl(mockContext)
    }

    @Test
    fun loadInstalledApps_returnsDistinctAppsFromLauncherAndHomeIntents() {
        runBlocking {
            val launcherPackage = "com.example.launcher"
            val homePackage = "com.example.home"
            val bothPackage = "com.example.both"

            val launcherIntentApps =
                listOf(createResolveInfo(launcherPackage), createResolveInfo(bothPackage))
            val homeIntentApps =
                listOf(createResolveInfo(homePackage), createResolveInfo(bothPackage))

            whenever(
                    mockPackageManager.queryIntentActivities(
                        any(),
                        any<PackageManager.ResolveInfoFlags>(),
                    )
                )
                .thenAnswer { invocation ->
                    val intent = invocation.arguments[0] as Intent
                    if (intent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true) {
                        launcherIntentApps
                    } else if (intent.categories?.contains(Intent.CATEGORY_HOME) == true) {
                        homeIntentApps
                    } else {
                        emptyList()
                    }
                }

            mockPackageInfo(launcherPackage, "Launcher App", 1000L)
            mockPackageInfo(homePackage, "Home App", 2000L)
            mockPackageInfo(bothPackage, "Both App", 3000L)

            whenever(mockSupervisionManager.getPolicies()).thenReturn(emptyList())

            val apps = repository.loadInstalledApps()

            assertThat(apps).hasSize(3)
            assertThat(apps.map { it.packageName })
                .containsExactly(launcherPackage, bothPackage, homePackage)
            val appMap = apps.associateBy { it.packageName }
            assertThat(appMap[launcherPackage]?.appName).isEqualTo("Launcher App")
            assertThat(appMap[homePackage]?.appName).isEqualTo("Home App")
            assertThat(appMap[bothPackage]?.appName).isEqualTo("Both App")
            assertThat(appMap[launcherPackage]?.installationTime?.toEpochMilli()).isEqualTo(1000L)
        }
    }

    @Test
    fun loadInstalledApps_handlesPackageManagerExceptionGracefully() {
        runBlocking {
            val validPackage = "com.example.valid"
            val errorPackage = "com.example.error"

            val resolveInfos =
                listOf(createResolveInfo(validPackage), createResolveInfo(errorPackage))

            whenever(
                    mockPackageManager.queryIntentActivities(
                        any(),
                        any<PackageManager.ResolveInfoFlags>(),
                    )
                )
                .thenAnswer { invocation ->
                    val intent = invocation.arguments[0] as Intent
                    if (intent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true) {
                        resolveInfos
                    } else {
                        emptyList()
                    }
                }

            mockPackageInfo(validPackage, "Valid App", 1000L)
            whenever(
                    mockPackageManager.getPackageInfo(
                        eq(errorPackage),
                        any<PackageManager.PackageInfoFlags>(),
                    )
                )
                .thenThrow(PackageManager.NameNotFoundException())

            whenever(mockSupervisionManager.getPolicies()).thenReturn(emptyList())

            val apps = repository.loadInstalledApps()

            assertThat(apps).hasSize(1)
            assertThat(apps[0].packageName).isEqualTo(validPackage)
        }
    }

    @Test
    fun getPolicies_returnsPoliciesFromSupervisionManager() {
        runBlocking {
            val mockPolicy = mock<PackageUsagePolicy>()
            whenever(mockSupervisionManager.getPolicies()).thenReturn(listOf(mockPolicy))

            val policies = repository.getPolicies()

            assertThat(policies).containsExactly(mockPolicy)
        }
    }

    @Test
    fun setPolicy_callsSupervisionManager() {
        runBlocking {
            val mockPolicy = mock<PackageUsagePolicy>()

            repository.setPolicy(mockPolicy)

            verify(mockSupervisionManager).setPolicy(eq(mockPolicy))
        }
    }

    @Test
    fun getAppData_returnsCorrectData() {
        runBlocking {
            val packageName = "com.example.app"
            val appLabel = "Test App"
            val installTime = 1000L
            mockPackageInfo(packageName, appLabel, installTime)

            val mockPolicy = mock<PackageUsagePolicy>()

            val appData = repository.getAppData(packageName, mockPolicy)

            assertThat(appData).isNotNull()
            assertThat(appData?.packageName).isEqualTo(packageName)
            assertThat(appData?.appName).isEqualTo(appLabel)
            assertThat(appData?.policy).isEqualTo(mockPolicy)
        }
    }

    @Test
    fun getAppData_handlesPackageManagerException() {
        runBlocking {
            val packageName = "com.example.error"
            whenever(
                    mockPackageManager.getPackageInfo(
                        eq(packageName),
                        any<PackageManager.PackageInfoFlags>(),
                    )
                )
                .thenThrow(PackageManager.NameNotFoundException())

            val appData = repository.getAppData(packageName, null)

            assertThat(appData).isNull()
        }
    }

    @Test
    fun canBeDisabled_packageInKeepEnabledPackages_returnsFalse() {
        runBlocking {
            val packageName = "com.example.keepenabled"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(setOf(packageName))
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    @Test
    fun canBeDisabled_packageIsUnsuspendable_returnsFalse() {
        runBlocking {
            val packageName = "com.example.unsuspendable"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(arrayOf(packageName))

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    @Test
    fun canBeDisabled_packageNotInKeepEnabledPackagesAndUnsuspendable_returnsTrue() {
        runBlocking {
            val packageName = "com.example.notforceenabled"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val mockAppInfo = mock<ApplicationInfo>()
            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenReturn(mockAppInfo)

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isTrue()
        }
    }

    @Test
    fun canBeDisabled_packageNotFound_returnsTrue() {
        runBlocking {
            val packageName = "com.example.notfound"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenThrow(PackageManager.NameNotFoundException())

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isTrue()
        }
    }

    @Test
    fun canBeDisabled_isSignedWithPlatformKey_returnsFalse() {
        runBlocking {
            val packageName = "com.example.platformapp"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val mockAppInfo = mock<ApplicationInfo>()
            whenever(mockAppInfo.isSignedWithPlatformKey).thenReturn(true)
            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenReturn(mockAppInfo)

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    @Test
    fun canBeDisabled_isResourceOverlay_returnsFalse() {
        runBlocking {
            val packageName = "com.example.overlay"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val mockAppInfo = mock<ApplicationInfo>()
            whenever(mockAppInfo.isResourceOverlay).thenReturn(true)
            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenReturn(mockAppInfo)

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    @Test
    fun canBeDisabled_isHomeApp_returnsFalse() {
        runBlocking {
            val packageName = "com.example.home"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val mockAppInfo = mock<ApplicationInfo>()
            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenReturn(mockAppInfo)

            whenever(mockPackageManager.getHomeActivities(any())).thenAnswer { invocation ->
                @Suppress("UNCHECKED_CAST")
                val list = invocation.arguments[0] as MutableList<ResolveInfo>
                list.add(createResolveInfo(packageName))
                null
            }

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    @Test
    fun canBeDisabled_isDisallowControl_returnsFalse() {
        runBlocking {
            val packageName = "com.example.disallowcontrol"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val mockAppInfo = mock<ApplicationInfo>()
            mockAppInfo.packageName = packageName
            mockAppInfo.uid = 1000
            whenever(mockPackageManager.getApplicationInfo(eq(packageName), any<Int>()))
                .thenReturn(mockAppInfo)

            whenever(
                    mockUserManager.hasBaseUserRestriction(
                        eq(UserManager.DISALLOW_APPS_CONTROL),
                        any(),
                    )
                )
                .thenReturn(true)

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    private fun createResolveInfo(packageName: String, flags: Int = 0): ResolveInfo {
        return ResolveInfo().apply {
            activityInfo =
                ActivityInfo().apply {
                    this.packageName = packageName
                    applicationInfo =
                        ApplicationInfo().apply {
                            this.packageName = packageName
                            this.flags = flags
                        }
                }
        }
    }

    @Test
    fun canBeDisabled_packageIsSystemAlarmApp_returnsFalse() {
        runBlocking {
            val packageName = "com.example.clock"
            whenever(featureFactory.applicationFeatureProvider.keepEnabledPackages)
                .thenReturn(emptySet<String>())
            whenever(mockPackageManager.getUnsuspendablePackages(arrayOf(packageName)))
                .thenReturn(emptyArray())

            val systemAlarmResolveInfo = createResolveInfo(packageName, ApplicationInfo.FLAG_SYSTEM)
            whenever(mockPackageManager.queryIntentActivities(any<Intent>(), any<Int>()))
                .thenAnswer { invocation ->
                    val intent = invocation.arguments[0] as Intent
                    if (intent.action == AlarmClock.ACTION_SHOW_ALARMS) {
                        listOf(systemAlarmResolveInfo)
                    } else {
                        emptyList()
                    }
                }

            val canBeDisabled = repository.canBeDisabled(packageName)

            assertThat(canBeDisabled).isFalse()
        }
    }

    private fun mockPackageInfo(packageName: String, appLabel: String, installTime: Long) {
        val packageInfo =
            PackageInfo().apply {
                this.packageName = packageName
                firstInstallTime = installTime
                applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            }
        whenever(
                mockPackageManager.getPackageInfo(
                    eq(packageName),
                    any<PackageManager.PackageInfoFlags>(),
                )
            )
            .thenReturn(packageInfo)

        val mockApplicationInfo = mock<ApplicationInfo>()
        whenever(mockApplicationInfo.loadLabel(mockPackageManager)).thenReturn(appLabel)
        packageInfo.applicationInfo = mockApplicationInfo
    }

    @Test
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun getAppUsageDurations_flagDisabled_returnsEmptyMap() {
        runBlocking {
            val packageName = "com.example.app"
            val duration = 60000L

            val appUsageDuration = AppUsageDuration(packageName, duration, 0L, 1000L)
            whenever(mockUsageStatsManager.queryAppUsageDuration(any()))
                .thenReturn(listOf(appUsageDuration))

            val durations = repository.getAppUsageDurations(0L, 1000L)

            assertThat(durations).isEmpty()
        }
    }

    @Test
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun getAppUsageDurations_flagEnabled_returnsCorrectMap() {
        runBlocking {
            val packageName1 = "com.example.app1"
            val packageName2 = "com.example.app2"
            val duration1 = 60000L // 1 min
            val duration2 = 120000L // 2 mins

            val appUsageDuration1 = AppUsageDuration(packageName1, duration1, 0L, 1000L)
            val appUsageDuration2 = AppUsageDuration(packageName2, duration2, 0L, 1000L)

            whenever(mockUsageStatsManager.queryAppUsageDuration(any()))
                .thenReturn(listOf(appUsageDuration1, appUsageDuration2))

            val durations = repository.getAppUsageDurations(0L, 1000L)

            assertThat(durations).hasSize(2)
            assertThat(durations[packageName1]).isEqualTo(Duration.ofMillis(duration1))
            assertThat(durations[packageName2]).isEqualTo(Duration.ofMillis(duration2))
        }
    }

    @Test
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun getAppUsageDurations_queryThrowsException_returnsEmptyMap() {
        runBlocking {
            whenever(mockUsageStatsManager.queryAppUsageDuration(any()))
                .thenThrow(RuntimeException("Query failed"))

            val durations = repository.getAppUsageDurations(0L, 1000L)

            assertThat(durations).isEmpty()
        }
    }

    @Test
    fun getAppData_returnsCorrectDataWithUsageDuration() {
        runBlocking {
            val packageName = "com.example.app"
            val appLabel = "Test App"
            val installTime = 1000L
            val usageDuration = Duration.ofMinutes(30)
            mockPackageInfo(packageName, appLabel, installTime)

            val mockPolicy = mock<PackageUsagePolicy>()

            val appData = repository.getAppData(packageName, mockPolicy, usageDuration)

            assertThat(appData).isNotNull()
            assertThat(appData?.packageName).isEqualTo(packageName)
            assertThat(appData?.appName).isEqualTo(appLabel)
            assertThat(appData?.policy).isEqualTo(mockPolicy)
            assertThat(appData?.usageDuration).isEqualTo(usageDuration)
        }
    }

    @Test
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun loadInstalledApps_flagEnabled_populatesUsageDurations() {
        runBlocking {
            val packageName = "com.example.app"
            val duration = 60000L // 1 min

            val resolveInfos = listOf(createResolveInfo(packageName))
            whenever(
                    mockPackageManager.queryIntentActivities(
                        any(),
                        any<PackageManager.ResolveInfoFlags>(),
                    )
                )
                .thenAnswer { invocation ->
                    val intent = invocation.arguments[0] as Intent
                    if (intent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true) {
                        resolveInfos
                    } else {
                        emptyList()
                    }
                }

            mockPackageInfo(packageName, "Test App", 1000L)
            whenever(mockSupervisionManager.getPolicies()).thenReturn(emptyList())

            val appUsageDuration = AppUsageDuration(packageName, duration, 0L, 1000L)
            whenever(mockUsageStatsManager.queryAppUsageDuration(any()))
                .thenReturn(listOf(appUsageDuration))

            val apps = repository.loadInstalledApps()

            assertThat(apps).hasSize(1)
            assertThat(apps[0].packageName).isEqualTo(packageName)
            assertThat(apps[0].usageDuration).isEqualTo(Duration.ofMillis(duration))
        }
    }
}
