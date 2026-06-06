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
package com.android.settings.applications.intentpicker

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ApplicationInfoFlags
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.applications.AppInfoBase.ARG_PACKAGE_NAME
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
import com.google.common.truth.Truth.assertThat
import org.junit.After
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
import org.mockito.kotlin.verify
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(AndroidJUnit4::class)
class AppLaunchApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var tester: ApiTester
    private val packageManager = mock<PackageManager>()
    private val domainVerificationManager = mock<DomainVerificationManager>()
    private val domainVerificationUserState = mock<DomainVerificationUserState>()
    private lateinit var context: Context

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
                on { getSystemService(DomainVerificationManager::class.java) } doReturn
                    domainVerificationManager
                on { checkPermission(any(), any(), any()) } doReturn
                    PackageManager.PERMISSION_GRANTED
            }

        tester = ApiTester(AppLaunchApiScreen(), context)
    }

    @After
    fun cleanUp() {
        ShadowPackageManager.reset()
        ShadowSystemProperties.reset()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_installedApp_hasIntent() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))

        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    fun getLaunchIntent_nullApp_shouldThrowFailedPreconditionException() {
        val packageInfoWithNullApp =
            PackageInfo().apply {
                packageName = PACKAGE_NAME
                applicationInfo = null
            }
        installApp(null, packageInfoWithNullApp)
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))

        assertThrows(FailedPreconditionException::class.java) { tester.getLaunchIntent() }
    }

    @Test
    fun getLaunchIntent_disabledApp_shouldThrowFailedPreconditionException() {
        installApp(FakeAppInfo(enabled = false))
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))

        assertThrows(FailedPreconditionException::class.java) { tester.getLaunchIntent() }
    }

    @Test
    fun getLaunchIntent_instantApp_shouldThrowFailedPreconditionException() {
        ShadowSystemProperties.override("settingsdebug.instant.packages", PACKAGE_NAME)
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))

        assertThrows(FailedPreconditionException::class.java) { tester.getLaunchIntent() }
    }

    @Test
    fun get_appLaunchModeSelector_userStateNull_shouldThrowFailedPreconditionException() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))
        domainVerificationManager.stub {
            on { getDomainVerificationUserState(PACKAGE_NAME) } doReturn null
        }

        assertThrows(FailedPreconditionException::class.java) {
            tester.get<Int>(AppLaunchApiScreen.RADIO_PREFERENCE_KEY)
        }
    }

    @Test
    fun get_appLaunchModeSelector_linkHandlingAllowed_returnsOpenInApp() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))
        domainVerificationUserState.stub { on { isLinkHandlingAllowed } doReturn true }
        domainVerificationManager.stub {
            on { getDomainVerificationUserState(PACKAGE_NAME) } doReturn domainVerificationUserState
        }

        val mode = tester.get<Int>(AppLaunchApiScreen.RADIO_PREFERENCE_KEY)

        assertThat(mode).isEqualTo(AppLaunchApiScreen.OPEN_IN_APP_VALUE)
    }

    @Test
    fun get_appLaunchModeSelector_linkHandlingNotAllowed_returnsOpenInBrowser() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))
        domainVerificationUserState.stub { on { isLinkHandlingAllowed } doReturn false }
        domainVerificationManager.stub {
            on { getDomainVerificationUserState(PACKAGE_NAME) } doReturn domainVerificationUserState
        }

        val mode = tester.get<Int>(AppLaunchApiScreen.RADIO_PREFERENCE_KEY)

        assertThat(mode).isEqualTo(AppLaunchApiScreen.OPEN_IN_BROWSER_VALUE)
    }

    @Test
    fun set_appLaunchModeSelector_openInApp_setsAllowedTrue() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))
        domainVerificationUserState.stub { on { isLinkHandlingAllowed } doReturn false }
        domainVerificationManager.stub {
            on { getDomainVerificationUserState(PACKAGE_NAME) } doReturn domainVerificationUserState
        }

        tester.set(AppLaunchApiScreen.RADIO_PREFERENCE_KEY, AppLaunchApiScreen.OPEN_IN_APP_VALUE)

        verify(domainVerificationManager)
            .setDomainVerificationLinkHandlingAllowed(PACKAGE_NAME, true)
    }

    @Test
    fun set_appLaunchModeSelector_openInBrowser_setsAllowedFalse() {
        installApp(FakeAppInfo())
        tester.initializeScreenParameters(Parameters(ARG_PACKAGE_NAME to PACKAGE_NAME))
        domainVerificationUserState.stub { on { isLinkHandlingAllowed } doReturn true }
        domainVerificationManager.stub {
            on { getDomainVerificationUserState(PACKAGE_NAME) } doReturn domainVerificationUserState
        }

        tester.set(
            AppLaunchApiScreen.RADIO_PREFERENCE_KEY,
            AppLaunchApiScreen.OPEN_IN_BROWSER_VALUE,
        )

        verify(domainVerificationManager)
            .setDomainVerificationLinkHandlingAllowed(PACKAGE_NAME, false)
    }

    private fun installApp(appInfo: ApplicationInfo?, packageInfo: PackageInfo? = null) {
        val appInfoToInstall = appInfo ?: FakeAppInfo()
        val packageInfoToInstall =
            packageInfo
                ?: PackageInfo().apply {
                    this.packageName = PACKAGE_NAME
                    this.applicationInfo = appInfo
                }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(appInfoToInstall)
            on { getPackageInfo(anyString(), any<PackageManager.PackageInfoFlags>()) } doReturn
                packageInfoToInstall
            on { getPackageInfo(anyString(), anyInt()) } doReturn packageInfoToInstall
        }
    }

    class FakeAppInfo(enabled: Boolean = true) : ApplicationInfo() {
        init {
            this.packageName = PACKAGE_NAME
            this.enabled = enabled
            this.flags = FLAG_INSTALLED
            if (!enabled) {
                // AppListRepository filters out disabled apps unless this state is set
                this.enabledSetting = PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            }
        }
    }

    companion object {
        const val PACKAGE_NAME = "com.abc"
    }
}
