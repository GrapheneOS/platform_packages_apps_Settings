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
package com.android.settings.gestures

import android.content.Context
import android.os.SystemProperties
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.gestures.OneHandedApiScreen.SwipeDownState
import com.android.settings.gestures.OneHandedSettingsUtils.SUPPORT_ONE_HANDED_MODE
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.InvalidPreferenceException
import com.android.settingslib.metadata.SensitivityLevel
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OneHandedApiScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(OneHandedApiScreen())
    private val utils = OneHandedSettingsUtils(context)

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        SystemProperties.set(SUPPORT_ONE_HANDED_MODE, "true")
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getMainSwitch_disabled() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, false)
        assertThat(tester.get<Boolean>("prf_one_handed_mode_enabled")).isEqualTo(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setMainSwitch_disabled() {
        tester.set("prf_one_handed_mode_enabled", false)
        assertThat(OneHandedSettingsUtils.isOneHandedModeEnabled(context)).isEqualTo(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getMainSwitch_enabled() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        assertThat(tester.get<Boolean>("prf_one_handed_mode_enabled")).isEqualTo(true)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setMainSwitch_enabled() {
        tester.set("prf_one_handed_mode_enabled", true)
        assertThat(OneHandedSettingsUtils.isOneHandedModeEnabled(context)).isEqualTo(true)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getShortcut_enabled() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)
        assertThat(tester.get<Boolean>("prf_one_handed_mode_shortcuts_enabled")).isEqualTo(true)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setShortcut_enabled() {
        // Given: One-Handed Mode is enabled and shortcut is initially disabled
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, false)

        // When: Enabling shortcut via Catalyst Preferences API
        tester.set("prf_one_handed_mode_shortcuts_enabled", true)

        // Then: Verify shortcut is now enabled
        assertThat(OneHandedSettingsUtils.getShortcutEnabled(context)).isEqualTo(true)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getShortcut_disabled() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, false)
        assertThat(tester.get<Boolean>("prf_one_handed_mode_shortcuts_enabled")).isEqualTo(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setShortcut_disabled() {
        // Given: One-Handed Mode is enabled and shortcut is initially enabled
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)

        // When: Disabling shortcut via Catalyst Preferences API
        tester.set("prf_one_handed_mode_shortcuts_enabled", false)

        // Then: Verify shortcut transitioned to disabled
        assertThat(OneHandedSettingsUtils.getShortcutEnabled(context)).isEqualTo(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getShortcut_ohmDisabled_failsPrecondition() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, false)

        assertFailsWith<InvalidPreferenceException> {
            tester.get<Boolean>("prf_one_handed_mode_shortcuts_enabled")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getSwipeDown_ohmDisabled_failsPrecondition() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, false)

        assertFailsWith<InvalidPreferenceException> {
            tester.get<SwipeDownState>("prf_one_handed_mode_swipe_down")
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getSwipeDown_pullScreenDown() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)
        OneHandedSettingsUtils.setSwipeDownNotificationEnabled(context, false)
        assertThat(tester.get<SwipeDownState>("prf_one_handed_mode_swipe_down"))
            .isEqualTo(SwipeDownState.PULL_SCREEN_DOWN.asApiValue)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setSwipeDown_pullScreenDown() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)
        tester.set("prf_one_handed_mode_swipe_down", SwipeDownState.PULL_SCREEN_DOWN.asApiValue)
        assertThat(OneHandedSettingsUtils.isSwipeDownNotificationEnabled(context)).isEqualTo(false)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getSwipeDown_showNotifications() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)
        OneHandedSettingsUtils.setSwipeDownNotificationEnabled(context, true)
        assertThat(tester.get<SwipeDownState>("prf_one_handed_mode_swipe_down"))
            .isEqualTo(SwipeDownState.SHOW_NOTIFICATIONS.asApiValue)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setSwipeDown_showNotifications() {
        OneHandedSettingsUtils.setOneHandedModeEnabled(context, true)
        utils.setShortcutEnabled(context, true)
        tester.set("prf_one_handed_mode_swipe_down", SwipeDownState.SHOW_NOTIFICATIONS.asApiValue)
        assertThat(OneHandedSettingsUtils.isSwipeDownNotificationEnabled(context)).isEqualTo(true)
    }

    @Test
    fun mainSwitch_hasCorrectSensitivityLevel() {
        val screen = OneHandedApiScreen()
        val preference = screen.preferences.first { it.key == "prf_one_handed_mode_enabled" }
        assertThat(preference.sensitivityLevel).isEqualTo(SensitivityLevel.NO_SENSITIVITY)
    }
}
