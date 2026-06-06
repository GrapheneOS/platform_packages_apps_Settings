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

import android.Manifest.permission.CHANGE_WIFI_STATE
import android.Manifest.permission.NETWORK_SETTINGS
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUserManager::class])
class WifiControlPackageNameTest {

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
    }

    @After
    fun cleanUp() {
        ShadowUserManager.reset()
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    fun getKey_excludeSystemAppsFalse_returnsCorrectKey() {
        assertThat(WifiControlPackageName(excludeSystemApps = false).getKey())
            .isEqualTo("WifiControlPackageName:all")
    }

    @Test
    fun getKey_excludeSystemAppsTrue_returnsCorrectKey() {
        assertThat(WifiControlPackageName(excludeSystemApps = true).getKey())
            .isEqualTo("WifiControlPackageName:non-system")
    }

    @Test
    fun getOptions_filtersCorrectly() {
        runBlocking {
            val app1 = buildAppInfo("package1", uid = 101)
            val app2 = buildAppInfo("package2", uid = 102) // trumped by NETWORK_SETTINGS
            val app3 = buildAppInfo("package3", uid = 103) // no CHANGE_WIFI_STATE
            val app4 = buildAppInfo(context.packageName, uid = 104) // excluded as own package

            val pkg1 = buildPackageInfo("package1", CHANGE_WIFI_STATE)
            val pkg2 = buildPackageInfo("package2", CHANGE_WIFI_STATE, NETWORK_SETTINGS)
            val pkg3 = buildPackageInfo("package3", "SOME_OTHER_PERMISSION")
            val pkg4 = buildPackageInfo(context.packageName, CHANGE_WIFI_STATE)

            packageManager.stub {
                on {
                    getInstalledApplicationsAsUser(
                        any<PackageManager.ApplicationInfoFlags>(),
                        anyInt(),
                    )
                } doReturn listOf(app1, app2, app3, app4)
                on {
                    getInstalledPackagesAsUser(any<PackageManager.PackageInfoFlags>(), anyInt())
                } doReturn listOf(pkg1, pkg2, pkg3, pkg4)
            }

            val options = WifiControlPackageName().getOptions(context, SettingsApiContext(context))

            val packageNames = options.map { it.first.value }
            assertThat(packageNames).containsExactly("package1")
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
