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

package com.android.settings.spa.app.specialaccess

import android.Manifest.permission.PACKAGE_USAGE_STATS
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.IPackageManager
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUserManager::class, UsageDataShadowAppGlobals::class])
class UsageDataAppDetailApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private val packageManager = mock<PackageManager>()
    private val iPackageManager = mock<IPackageManager>()
    private lateinit var shadowUserManager: ShadowUserManager

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }
        val userManager = context.getSystemService(UserManager::class.java)!!
        shadowUserManager = Shadow.extract(userManager)

        UsageDataShadowAppGlobals.setPackageManager(iPackageManager)
        clearCache()
        AppListRepositoryImpl.useCaching = false

        tester = ApiTester(UsageDataAppDetailApiScreen(), context)
    }

    @After
    fun tearDown() {
        ShadowUserManager.reset()
        UsageDataShadowAppGlobals.reset()
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionApps() {
        assertThat(tester.getScreenTags()).contains(PreferencesApiScreen.APP_FUNCTION_APPS)
    }

    @Test
    fun getSpaRoute_validPackage_returnsCorrectRoute() {
        setupPackage(PACKAGE_NAME, hasPermission = true)
        val screen = UsageDataAppDetailApiScreen()
        screen.initializeParameters(
            screen.parametersSchema!!.prepare(
                UsageDataAppDetailApiScreen.ARG_PACKAGE_NAME to PACKAGE_NAME
            )
        )

        val route = screen.getSpaRoute()

        assertThat(route)
            .isEqualTo(
                "TogglePermissionAppInfoPage/UsageAccess/$PACKAGE_NAME/${UserHandle.myUserId()}"
            )
    }

    @Test
    fun initializeScreenParameters_invalidPackage_throwsException() {
        setupPackage(PACKAGE_NAME, hasPermission = false)

        assertFailsWith<IllegalArgumentException> {
            tester.initializeScreenParameters(
                Parameters(UsageDataAppDetailApiScreen.ARG_PACKAGE_NAME to PACKAGE_NAME)
            )
        }
    }

    private fun setupPackage(packageName: String, hasPermission: Boolean) {
        val appInfo =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.enabled = true
                this.flags = ApplicationInfo.FLAG_INSTALLED
                this.uid = 12345
            }
        val pkgInfo =
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo = appInfo
            }
        packageManager.stub {
            on {
                getInstalledApplicationsAsUser(any<PackageManager.ApplicationInfoFlags>(), anyInt())
            } doReturn listOf(appInfo)
            on { getPackageInfo(anyString(), anyInt()) } doReturn pkgInfo
        }
        iPackageManager.stub {
            on { getAppOpPermissionPackages(PACKAGE_USAGE_STATS, UserHandle.myUserId()) } doReturn
                if (hasPermission) arrayOf(packageName) else emptyArray()
            on { isPackageAvailable(packageName, UserHandle.myUserId()) } doReturn true
        }
    }

    companion object {
        private const val PACKAGE_NAME = "com.test.package"
    }
}
