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

package com.android.settings.notification

import android.app.Application
import android.app.Flags
import android.app.StatusBarManager
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.app.admin.DpcAuthority
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.FailedFlagCheckException
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowDevicePolicyManager::class])
class StatusBarSettingsSystemApiScreenTest {
    private lateinit var context: Context
    private lateinit var statusBarManager: StatusBarManager
    private lateinit var tester: ApiTester
    private lateinit var screen: StatusBarSettingsSystemApiScreen
    private lateinit var dpm: DevicePolicyManager
    private lateinit var shadowDpm: ShadowDevicePolicyManager

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()

        // Agent Icon setup
        statusBarManager = mock(StatusBarManager::class.java)
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(true)
        shadowOf(appContext as Application)
            .setSystemService(Context.STATUS_BAR_SERVICE, statusBarManager)

        context =
            object : ContextWrapper(appContext) {
                override fun createContextAsUser(user: UserHandle, flags: Int): Context {
                    return object : ContextWrapper(appContext) {
                        override fun getUserId(): Int = user.identifier
                    }
                }
            }

        // Battery Percentage (DPM) setup
        dpm = context.getSystemService(DevicePolicyManager::class.java)!!
        shadowDpm = ShadowDevicePolicyManager.getShadow()

        screen = StatusBarSettingsSystemApiScreen()
        tester = ApiTester(screen, context)
    }

    @Test
    fun metadata_isValid() {
        assertThat(screen.key).isEqualTo(StatusBarSettingsSystemApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.SYSTEM)
        assertThat(screen.fragmentClass()).isEqualTo(StatusBarSettings::class.java)
        assertThat(screen.purpose).isEqualTo(R.string.status_bar_settings_screen_purpose)
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS, Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getScreen_bothFlagsDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    @DisableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getScreen_settingsFlagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getScreen_agentIconFlagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    @DisableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_flagDisabled_throwsFailedFlagCheckException() {
        assertThrows(FailedFlagCheckException::class.java) {
            tester.get<Boolean>("prf_status_bar_agent_icon_enabled")
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_featureUnsupported_throwsDisabledByDeviceConfigurationException() {
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(false)
        assertThrows(DisabledByDeviceConfigurationException::class.java) {
            tester.get<Boolean>("prf_status_bar_agent_icon_enabled")
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_default_returnsTrue() {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
            null,
        )
        assertThat(tester.get<Boolean>("prf_status_bar_agent_icon_enabled")).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_enabled_returnsTrue() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
            1,
        )
        assertThat(tester.get<Boolean>("prf_status_bar_agent_icon_enabled")).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_disabled_returnsFalse() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
            0,
        )
        assertThat(tester.get<Boolean>("prf_status_bar_agent_icon_enabled")).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun setAgentIconPreference_true_secureSettingSetToTrue() {
        tester.set("prf_status_bar_agent_icon_enabled", true)
        val value =
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
                -1,
            )
        assertThat(value).isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun setAgentIconPreference_false_secureSettingSetToFalse() {
        tester.set("prf_status_bar_agent_icon_enabled", false)
        val value =
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
                -1,
            )
        assertThat(value).isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_batteryPercentage_returnsDefault() {
        val value = tester.get("prf_battery_percentage_enabled") as Boolean
        assertThat(value).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_batteryPercentage_updatesSetting() {
        tester.set("prf_battery_percentage_enabled", true)
        val setting =
            Settings.System.getInt(context.contentResolver, Settings.System.SHOW_BATTERY_PERCENT, 0)
        assertThat(setting).isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_batteryPercentage_restricted_throwsException() {
        val admin = ComponentName("com.android.settings", "FakeAdmin")
        val enforcingAdmin =
            EnforcingAdmin(
                admin.packageName,
                DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                admin,
            )
        val info = PolicyEnforcementInfo(listOf(enforcingAdmin))
        shadowDpm.setPolicyEnforcementInfoForPolicy(DevicePolicyIdentifiers.LOCK_TASK_POLICY, info)
        dpm.setLockTaskFeatures(admin, 0) // Disable system info

        assertFailsWith<EnterpriseRestrictionException> { tester.get("prf_battery_percentage_enabled") }
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_muteIcon_returnsDefault() {
        val value = tester.get("prf_mute_icon_enabled") as Boolean
        assertThat(value).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_muteIcon_updatesSetting() {
        tester.set("prf_mute_icon_enabled", false)
        val setting =
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.STATUS_BAR_SHOW_MUTE_ICON,
                -1,
            )
        assertThat(setting).isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAgentIconPreference_statusBarManagerNull_throwsDisabledByDeviceConfigurationException() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).setSystemService(Context.STATUS_BAR_SERVICE, null)
        assertThrows(DisabledByDeviceConfigurationException::class.java) {
            tester.get<Boolean>("prf_status_bar_agent_icon_enabled")
        }
    }
}
