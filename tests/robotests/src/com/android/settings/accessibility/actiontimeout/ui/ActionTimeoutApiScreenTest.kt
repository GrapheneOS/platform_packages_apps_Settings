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

package com.android.settings.accessibility.actiontimeout.ui

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityControlTimeoutPreferenceFragment
import com.android.settings.accessibility.actiontimeout.data.ActionTimeoutOptionDataStore
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.MissingPermissionException
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.isExposable
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ActionTimeoutApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)
    private val tester = ApiTester(ActionTimeoutApiScreen())

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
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
    fun screenMetadata_matchesExpectedValues() {
        val screen = ActionTimeoutApiScreen()
        assertThat(screen.key).isEqualTo(ActionTimeoutApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.ACCESSIBILITY)
        assertThat(screen.fragment).isEqualTo(AccessibilityControlTimeoutPreferenceFragment::class)
        assertThat(screen.purpose).isEqualTo(R.string.a11y_action_timeout_setting_screen_purpose)
        assertThat(screen.alreadyPartiallyMigrated).isEqualTo(ActionTimeoutSettingsScreen::class)
    }

    @Test
    fun getPreference_returnsCurrentTimeoutOption() {
        val testCases =
            mapOf(
                0 to ActionTimeoutOption.DEFAULT.asApiValue,
                10000 to ActionTimeoutOption.SECONDS_10.asApiValue,
                30000 to ActionTimeoutOption.SECONDS_30.asApiValue,
                60000 to ActionTimeoutOption.MINUTE_1.asApiValue,
                120000 to ActionTimeoutOption.MINUTES_2.asApiValue,
            )

        for ((timeoutValue, expectedApiValue) in testCases) {
            SettingsSecureStore.get(context)
                .setInt(
                    ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY,
                    timeoutValue,
                )

            assertThat(tester.get<Int>(ActionTimeoutApiScreen.PREFERENCE_KEY))
                .isEqualTo(expectedApiValue)
        }
    }

    @Test
    fun getPreference_unknownTimeout_returnsDefaultOption() {
        SettingsSecureStore.get(context)
            .setInt(ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY, -100)

        assertThat(tester.get<Int>(ActionTimeoutApiScreen.PREFERENCE_KEY))
            .isEqualTo(ActionTimeoutOption.DEFAULT.asApiValue)
    }

    @Test
    fun setPreference_updatesSettings() {
        val testCases =
            mapOf(
                0 to ActionTimeoutOption.DEFAULT.asApiValue,
                10000 to ActionTimeoutOption.SECONDS_10.asApiValue,
                30000 to ActionTimeoutOption.SECONDS_30.asApiValue,
                60000 to ActionTimeoutOption.MINUTE_1.asApiValue,
                120000 to ActionTimeoutOption.MINUTES_2.asApiValue,
            )

        for ((timeoutValue, apiValueToSet) in testCases) {
            // Clear first
            SettingsSecureStore.get(context)
                .setInt(ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY, -1)
            SettingsSecureStore.get(context)
                .setInt(ActionTimeoutOptionDataStore.NON_INTERACTIVE_UI_TIMEOUT_SETTING_KEY, -1)

            tester.set<Int>(ActionTimeoutApiScreen.PREFERENCE_KEY, apiValueToSet)

            val savedInteractiveValue =
                SettingsSecureStore.get(context)
                    .getInt(ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY)
            val savedNonInteractiveValue =
                SettingsSecureStore.get(context)
                    .getInt(ActionTimeoutOptionDataStore.NON_INTERACTIVE_UI_TIMEOUT_SETTING_KEY)

            assertThat(savedInteractiveValue).isEqualTo(timeoutValue)
            assertThat(savedNonInteractiveValue).isEqualTo(timeoutValue)
        }
    }

    @Test
    fun setPreference_noPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)

        assertFailsWith<MissingPermissionException> {
            tester.set(
                ActionTimeoutApiScreen.PREFERENCE_KEY,
                ActionTimeoutOption.MINUTE_1.asApiValue,
            )
        }
    }

    @Test
    fun preference_isExposable() {
        val screen = ActionTimeoutApiScreen()
        val preference = screen.preferences.find { it.key == ActionTimeoutApiScreen.PREFERENCE_KEY }
        assertThat(preference).isNotNull()
        assertThat(preference!!.isExposable(context)).isTrue()
    }
}
