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

package com.android.settings.inputmethod

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyboardSettingsApiScreenTest {
    private val tester = ApiTester(KeyboardSettingsApiScreen())
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule val setFlagsRule = SetFlagsRule()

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
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(
        FLAG_CATALYST_MIGRATION_26Q3,
        android.view.inputmethod.Flags.FLAG_IME_SWITCHER_BUTTON_IN_NAVBAR_SETTING,
    )
    fun getSetting_enabled() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
            1,
        )
        assertThat(tester.get<Boolean>("prf_ime_switcher_button_in_navbar_enabled")).isTrue()
    }

    @Test
    @EnableFlags(
        FLAG_CATALYST_MIGRATION_26Q3,
        android.view.inputmethod.Flags.FLAG_IME_SWITCHER_BUTTON_IN_NAVBAR_SETTING,
    )
    fun getSetting_disabled() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
            0,
        )
        assertThat(tester.get<Boolean>("prf_ime_switcher_button_in_navbar_enabled")).isFalse()
    }

    @Test
    @EnableFlags(
        FLAG_CATALYST_MIGRATION_26Q3,
        android.view.inputmethod.Flags.FLAG_IME_SWITCHER_BUTTON_IN_NAVBAR_SETTING,
    )
    fun setSetting_enabled() {
        tester.set<Boolean>("prf_ime_switcher_button_in_navbar_enabled", true)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
                    0,
                )
            )
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(
        FLAG_CATALYST_MIGRATION_26Q3,
        android.view.inputmethod.Flags.FLAG_IME_SWITCHER_BUTTON_IN_NAVBAR_SETTING,
    )
    fun setSetting_disabled() {
        tester.set<Boolean>("prf_ime_switcher_button_in_navbar_enabled", false)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
                    1,
                )
            )
            .isEqualTo(0)
    }
}
