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

import android.app.supervision.PackageUsagePolicy
import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SupervisionAppLimitsRepositoryTest {

    private val mockContext = mock<Context>()
    private val mockPackageManager = mock<PackageManager>()
    private val mockSupervisionManager = mock<SupervisionManager>()

    private lateinit var repository: SupervisionAppLimitsRepositoryImpl

    @Before
    fun setUp() {
        whenever(mockContext.packageManager).thenReturn(mockPackageManager)
        whenever(mockContext.getSystemService(SupervisionManager::class.java))
            .thenReturn(mockSupervisionManager)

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

    private fun createResolveInfo(packageName: String): ResolveInfo {
        return ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { this.packageName = packageName }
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
}
