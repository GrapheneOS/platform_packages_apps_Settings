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

import android.app.Flags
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
import com.android.settings.R
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowDevicePolicyManager::class])
class StatusBarSettingsNotificationApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var screen: StatusBarSettingsNotificationApiScreen
    private lateinit var dpm: DevicePolicyManager
    private lateinit var shadowDpm: ShadowDevicePolicyManager

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        context =
            object : ContextWrapper(appContext) {
                override fun createContextAsUser(user: UserHandle, flags: Int): Context {
                    return object : ContextWrapper(appContext) {
                        override fun getUserId(): Int = user.identifier
                    }
                }
            }
        dpm = context.getSystemService(DevicePolicyManager::class.java)!!
        shadowDpm = ShadowDevicePolicyManager.getShadow()

        screen = StatusBarSettingsNotificationApiScreen()
        tester = ApiTester(screen, context)
    }

    @Test
    fun metadata_isValid() {
        assertThat(screen.key).isEqualTo(StatusBarSettingsNotificationApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.NOTIFICATIONS)
        assertThat(screen.fragmentClass()).isEqualTo(StatusBarSettings::class.java)
        assertThat(screen.purpose).isEqualTo(R.string.status_bar_settings_screen_purpose)
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun isFlagEnabled_flagOn_returnsTrue() {
        assertThat(screen.isFlagEnabled(context)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun isFlagEnabled_flagOff_returnsFalse() {
        assertThat(screen.isFlagEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun getScreen_flagOn_returnsNonNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun getScreen_flagOff_returnsNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_notificationIconsStatus_returnsDefault() {
        val value = tester.get("prf_notification_icons_status") as Int
        assertThat(value).isEqualTo(1) // Default hide silent
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_notificationIconsStatus_updatesSetting() {
        tester.set("prf_notification_icons_status", 2)
        val setting =
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.NOTIFICATION_ICONS_STATUS,
                -1,
            )
        assertThat(setting).isEqualTo(2)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_notificationIconsStatus_restricted_throwsException() {
        val adminComponent = ComponentName("com.android.test", "TestAdminReceiver")
        val enforcingAdmin =
            EnforcingAdmin(
                adminComponent.packageName,
                DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                adminComponent,
            )
        val info = PolicyEnforcementInfo(listOf(enforcingAdmin))
        shadowDpm.setPolicyEnforcementInfoForPolicy(DevicePolicyIdentifiers.LOCK_TASK_POLICY, info)
        dpm.setLockTaskFeatures(adminComponent, 0) // Disable notifications

        assertFailsWith<EnterpriseRestrictionException> {
            tester.get("prf_notification_icons_status")
        }
    }
}
