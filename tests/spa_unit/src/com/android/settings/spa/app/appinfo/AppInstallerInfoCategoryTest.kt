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

package com.android.settings.spa.app.appinfo

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.InstallSourceInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.util.Pair
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.dx.mockito.inline.extended.ExtendedMockito
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.applications.AppStoreUtil
import com.android.settingslib.applications.AppUtils
import com.android.settingslib.spa.testutils.waitUntilExists
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoSession
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.mockito.quality.Strictness

@RunWith(AndroidJUnit4::class)
class AppInstallerInfoCategoryTest {
    @get:Rule val composeTestRule = createComposeRule()

    private lateinit var mockSession: MockitoSession

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val packageManager: PackageManager = mock()
    private val packageInstaller: PackageInstaller = mock()

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            on { packageManager } doReturn packageManager
            doNothing().whenever(mock).startActivity(any())
            doNothing().whenever(mock).startActivityAsUser(any(), any())
        }

    @Before
    fun setUp() {
        mockSession =
            ExtendedMockito.mockitoSession()
                .mockStatic(AppStoreUtil::class.java)
                .mockStatic(Utils::class.java)
                .mockStatic(AppUtils::class.java)
                .strictness(Strictness.LENIENT)
                .startMocking()
        whenever(packageManager.packageInstaller).thenReturn(packageInstaller)
        val packageInfo = PackageInfo().apply { packageName = PACKAGE_NAME }
        whenever(
                packageManager.getPackageInfo(
                    eq(PACKAGE_NAME),
                    any<PackageManager.PackageInfoFlags>(),
                )
            )
            .thenReturn(packageInfo)
        whenever(AppStoreUtil.getInstallerPackageName(any(), eq(PACKAGE_NAME)))
            .thenReturn(INSTALLER_PACKAGE_NAME)
        whenever(AppStoreUtil.getInstallerPackageNameAndInstallSourceInfo(any(), eq(PACKAGE_NAME)))
            .thenReturn(Pair(INSTALLER_PACKAGE_NAME, INSTALL_SOURCE_INFO))
        whenever(AppStoreUtil.getAppStoreLink(any(), eq(INSTALLER_PACKAGE_NAME), eq(PACKAGE_NAME)))
            .thenReturn(Intent("action"))
        whenever(AppUtils.isLimitedAppInfoPackage(any(), eq(PACKAGE_NAME))).thenReturn(false)
        whenever(Utils.getApplicationLabel(any(), eq(INSTALLER_PACKAGE_NAME)))
            .thenReturn(INSTALLER_PACKAGE_LABEL)
        AppInstallerInfoPreferenceDispatcher.installerIoDispatcher = Dispatchers.Main
    }

    @After
    fun tearDown() {
        AppInstallerInfoPreferenceDispatcher.installerIoDispatcher = Dispatchers.IO
        mockSession.finishMocking()
    }

    @Test
    fun whenIsRegisteredAppStoreTrue_rendersRegisteredAppStoreInfoPreference() {
        setContent(isRegisteredAppStore = true)

        // Verify "Store details" is displayed
        composeTestRule.waitUntilExists(
            hasText(context.getString(R.string.ras_store_details_title))
        )

        // Verify "App details" (installer preference) is not displayed
        composeTestRule
            .onNodeWithText(context.getString(R.string.app_install_details_title))
            .assertIsNotDisplayed()
    }

    @Test
    fun whenIsRegisteredAppStoreFalse_rendersAppInstallerPreference() {
        setContent(isRegisteredAppStore = false)

        // Verify "App details" is displayed
        composeTestRule.waitUntilExists(
            hasText(context.getString(R.string.app_install_details_title))
        )

        // Verify "Store details" is not displayed
        composeTestRule
            .onNodeWithText(context.getString(R.string.ras_store_details_title))
            .assertIsNotDisplayed()
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isRegisteredAppStore_flagEnabled_isRas_shouldReturnTrue() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true)

        val result = context.isRegisteredAppStore(PACKAGE_NAME)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isRegisteredAppStore_flagEnabled_isNotRas_shouldReturnFalse() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(false)

        val result = context.isRegisteredAppStore(PACKAGE_NAME)

        assertThat(result).isFalse()
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isRegisteredAppStore_flagDisabled_isRas_shouldReturnFalse() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true)

        val result = context.isRegisteredAppStore(PACKAGE_NAME)

        assertThat(result).isFalse()
    }

    private fun setContent(isRegisteredAppStore: Boolean) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                AppInstallerInfoCategory(app = APP, isRegisteredAppStore = isRegisteredAppStore)
            }
        }
    }

    private companion object {
        const val PACKAGE_NAME = "package.name"
        const val INSTALLER_PACKAGE_NAME = "installer"
        const val INSTALLER_PACKAGE_LABEL = "installer label"
        val INSTALL_SOURCE_INFO =
            InstallSourceInfo(
                /* initiatingPackageName = */ null,
                /* initiatingPackageSigningInfo = */ null,
                /* originatingPackageName = */ null,
                INSTALLER_PACKAGE_NAME,
            )
        const val UID = 123
        val APP =
            ApplicationInfo().apply {
                packageName = PACKAGE_NAME
                uid = UID
            }
    }
}
