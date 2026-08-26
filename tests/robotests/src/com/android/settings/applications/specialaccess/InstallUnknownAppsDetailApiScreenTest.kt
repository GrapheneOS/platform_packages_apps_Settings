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

import android.Manifest.permission.REQUEST_INSTALL_PACKAGES
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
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

@RunWith(AndroidJUnit4::class)
class InstallUnknownAppsDetailApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private val packageManager = mock<PackageManager>()

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }
        FeatureFactory.setFactory(context, FakeFeatureFactory())
        tester = ApiTester(InstallUnknownAppsDetailApiScreen(), context)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionApps() {
        assertThat(tester.getScreenTags()).contains(PreferencesApiScreen.APP_FUNCTION_APPS)
    }

    @Test
    fun key_isCorrect() {
        val screen = InstallUnknownAppsDetailApiScreen()
        assertThat(screen.key).isEqualTo(InstallUnknownAppsDetailApiScreen.KEY)
    }

    @Test
    fun category_isApps() {
        val screen = InstallUnknownAppsDetailApiScreen()
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.APPS)
    }

    @Test
    fun getSpaRoute_validPackage_returnsCorrectRoute() {
        setupPackage(PACKAGE_NAME, heldPermissions = arrayOf(REQUEST_INSTALL_PACKAGES))
        val screen = InstallUnknownAppsDetailApiScreen()
        screen.initializeParameters(
            screen.parametersSchema!!.prepare(
                InstallUnknownAppsDetailApiScreen.ARG_PACKAGE_NAME to PACKAGE_NAME
            )
        )

        val route = screen.getSpaRoute()

        assertThat(route)
            .isEqualTo(
                "TogglePermissionAppInfoPage/InstallUnknownApps/$PACKAGE_NAME/${UserHandle.myUserId()}"
            )
    }

    @Test
    fun initializeScreenParameters_invalidPackage_throwsException() {
        setupPackage(PACKAGE_NAME, heldPermissions = emptyArray())

        assertThrows(IllegalArgumentException::class.java) {
            tester.initializeScreenParameters(
                Parameters(InstallUnknownAppsDetailApiScreen.ARG_PACKAGE_NAME to PACKAGE_NAME)
            )
        }
    }

    private fun setupPackage(packageName: String, heldPermissions: Array<String>) {
        val appInfo =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.enabled = true
                this.flags = ApplicationInfo.FLAG_INSTALLED
            }
        val pkgInfo =
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo = appInfo
                requestedPermissions = heldPermissions
            }
        packageManager.stub {
            on {
                getInstalledApplicationsAsUser(any<PackageManager.ApplicationInfoFlags>(), anyInt())
            } doReturn listOf(appInfo)
            on { getPackageInfo(anyString(), anyInt()) } doReturn pkgInfo
        }
    }

    companion object {
        private const val PACKAGE_NAME = "com.test.package"
    }
}
