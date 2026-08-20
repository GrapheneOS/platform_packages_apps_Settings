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

import android.content.ComponentName
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Secure
import android.testing.TestableContext
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.testutils2.DisabledForUserException
import com.android.settings.testutils2.FailedFlagCheckException
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class ConfigureNotificationSettingsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context = TestableContext(ApplicationProvider.getApplicationContext())

    @Mock private lateinit var notificationBackend: NotificationBackend

    private lateinit var tester: ApiTester
    private lateinit var screen: ConfigureNotificationSettingsApiScreen

    private val testNAS = ComponentName("com.android.test", "com.android.test.NAS")

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        screen = ConfigureNotificationSettingsApiScreen()
        screen.notificationBackend = notificationBackend
        tester = ApiTester(screen, context)

        // Default setups
        whenever(notificationBackend.defaultNotificationAssistant).thenReturn(testNAS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_silentIcons_returnsValueFromBackend() {
        whenever(notificationBackend.shouldHideSilentStatusBarIcons(context)).thenReturn(true)
        assertThat(tester.get<Boolean>("prf_silent_icons_enabled")).isTrue()

        whenever(notificationBackend.shouldHideSilentStatusBarIcons(context)).thenReturn(false)
        assertThat(tester.get<Boolean>("prf_silent_icons_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_silentIcons_updatesBackend() {
        tester.set("prf_silent_icons_enabled", true)
        verify(notificationBackend).setHideSilentStatusIcons(true)

        tester.set("prf_silent_icons_enabled", false)
        verify(notificationBackend).setHideSilentStatusIcons(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_silentIcons_guestUser_throwsException() {
        val userManager = mock<UserManager>()
        context.addMockSystemService(UserManager::class.java, userManager)
        whenever(userManager.isGuestUser).thenReturn(true)

        assertFailsWith<DisabledForUserException> {
            tester.get<Boolean>("prf_silent_icons_enabled")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_silentIcons_guestUser_throwsException() {
        val userManager = mock<UserManager>()
        context.addMockSystemService(UserManager::class.java, userManager)
        whenever(userManager.isGuestUser).thenReturn(true)

        assertFailsWith<DisabledForUserException> { tester.set("prf_silent_icons_enabled", true) }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun get_silentIcons_statusBarSettingsFlagOn_throwsException() {
        assertFailsWith<FailedFlagCheckException> {
            tester.get<Boolean>("prf_silent_icons_enabled")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    fun set_silentIcons_statusBarSettingsFlagOn_throwsException() {
        assertFailsWith<FailedFlagCheckException> { tester.set("prf_silent_icons_enabled", true) }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun get_showSnoozeOptions_returnsValueFromSettings() {
        Secure.putInt(context.contentResolver, Secure.SHOW_NOTIFICATION_SNOOZE, 1)
        assertThat(tester.get<Boolean>("prf_show_snooze_options_enabled")).isTrue()

        Secure.putInt(context.contentResolver, Secure.SHOW_NOTIFICATION_SNOOZE, 0)
        assertThat(tester.get<Boolean>("prf_show_snooze_options_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun set_showSnoozeOptions_updatesSettings() {
        tester.set("prf_show_snooze_options_enabled", true)
        assertThat(Secure.getInt(context.contentResolver, Secure.SHOW_NOTIFICATION_SNOOZE))
            .isEqualTo(1)

        tester.set("prf_show_snooze_options_enabled", false)
        assertThat(Secure.getInt(context.contentResolver, Secure.SHOW_NOTIFICATION_SNOOZE))
            .isEqualTo(0)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun get_notificationBadging_returnsValueFromSettings() {
        Secure.putInt(context.contentResolver, Secure.NOTIFICATION_BADGING, 1)
        assertThat(tester.get<Boolean>("prf_notification_badging_enabled")).isTrue()

        Secure.putInt(context.contentResolver, Secure.NOTIFICATION_BADGING, 0)
        assertThat(tester.get<Boolean>("prf_notification_badging_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun set_notificationBadging_updatesSettings() {
        tester.set("prf_notification_badging_enabled", true)
        assertThat(Secure.getInt(context.contentResolver, Secure.NOTIFICATION_BADGING)).isEqualTo(1)

        tester.set("prf_notification_badging_enabled", false)
        assertThat(Secure.getInt(context.contentResolver, Secure.NOTIFICATION_BADGING)).isEqualTo(0)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun get_notificationBadging_whenUnsupported_throwsException() {
        context
            .getOrCreateTestableResources()
            .addOverride(com.android.internal.R.bool.config_notificationBadging, false)

        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_notification_badging_enabled")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun get_notificationAssistant_returnsTrueWhenMatchesDefault() {
        whenever(notificationBackend.allowedNotificationAssistant).thenReturn(testNAS)
        assertThat(tester.get<Boolean>("prf_notification_assistant_enabled")).isTrue()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun get_notificationAssistant_returnsFalseWhenNotMatchesDefault() {
        whenever(notificationBackend.allowedNotificationAssistant).thenReturn(null)
        assertThat(tester.get<Boolean>("prf_notification_assistant_enabled")).isFalse()

        whenever(notificationBackend.allowedNotificationAssistant)
            .thenReturn(ComponentName("other", "other"))
        assertThat(tester.get<Boolean>("prf_notification_assistant_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun get_notificationAssistant_whenUnsupported_throwsException() {
        whenever(notificationBackend.defaultNotificationAssistant).thenReturn(null)

        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_notification_assistant_enabled")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun set_notificationAssistant_true_grantsDefault() {
        tester.set("prf_notification_assistant_enabled", true)
        verify(notificationBackend).setNotificationAssistantGranted(testNAS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun set_notificationAssistant_false_grantsNull() {
        tester.set("prf_notification_assistant_enabled", false)
        verify(notificationBackend).setNotificationAssistantGranted(null)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @EnableFlags(android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun get_notificationAssistant_doesNotExist() {
        assertFailsWith<FailedFlagCheckException> {
            tester.get<Boolean>("prf_notification_assistant_enabled")
        }
    }
}
