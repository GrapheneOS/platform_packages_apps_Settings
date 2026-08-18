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

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.hardware.input.InputSettings
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.server.accessibility.Flags as A11yFlags
import com.android.settings.flags.Flags
import com.android.settingslib.catalyst.flags.Flags as CatalystFlags
import com.android.settings.testutils.shadow.ShadowInputDevice
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.CannotSetException
import com.android.settings.testutils2.FailedFlagCheckException
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.MissingPermissionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowInputDevice::class])
class MouseKeysApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(MouseKeysApiScreen(), MouseKeysApi())
    private val mouseKeysApiTester = ApiTester(MouseKeysApi())
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        val device = ShadowInputDevice.makeFullKeyboardInputDevicebyId(1)
        ShadowInputDevice.addDevice(device.id, device)
    }

    @After
    fun tearDown() {
        ShadowInputDevice.reset()
    }

    @Test
    @EnableFlags(
        A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT,
        Flags.FLAG_CATALYST_MIGRATION_26Q3,
    )
    @DisableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun get_noKeyboard_pre27q2_throwsCustomException() {
        ShadowInputDevice.reset()
        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)
        }
    }

    @Test
    @EnableFlags(
        A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT,
        Flags.FLAG_CATALYST_MIGRATION_26Q3,
        CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2,
    )
    fun get_noKeyboard_throwsPreconditionException() {
        ShadowInputDevice.reset()
        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)
        }
    }

    @Test
    @EnableFlags(
        A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT,
        Flags.FLAG_CATALYST_MIGRATION_26Q3,
        CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2,
    )
    fun get_keyboardAttached_succeeds() {
        InputSettings.setAccessibilityMouseKeysEnabled(context, false)
        assertThat(tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)).isFalse()
    }

    @Test
    @DisableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT)
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun get_a11yFlagDisabled_throwsFailedFlagCheckException() {
        assertFailsWith<FailedFlagCheckException> {
            tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_ACCELERATION_SLIDER)
        }
        assertFailsWith<FailedFlagCheckException> {
            tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAX_SPEED_SLIDER)
        }
        assertFailsWith<FailedFlagCheckException> {
            tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_USE_PRIMARY_KEY_PREFERENCE)
        }

        // The main switch and shortcut are available as long as physical keyboard is attached
        tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)
        tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_SHORTCUT_PREFERENCE)
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT)
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_mainSwitch_updatesValue() {
        InputSettings.setAccessibilityMouseKeysEnabled(context, false)
        assertThat(tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)).isFalse()

        tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH, true)

        assertThat(InputSettings.isAccessibilityMouseKeysEnabled(context)).isTrue()
        assertThat(tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH)).isTrue()
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun set_mainSwitch_missingPermission_fails() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)
        assertFailsWith<MissingPermissionException> {
            tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAIN_SWITCH, true)
        }
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_shortcut_updatesValue() {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_SERVICE,
            "",
        )
        assertThat(tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_SHORTCUT_PREFERENCE))
            .isFalse()

        tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_SHORTCUT_PREFERENCE, true)

        val current =
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_SERVICE,
            ) ?: ""
        assertThat(current.split(":")).contains(MOUSE_KEYS_COMPONENT)
        assertThat(tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_SHORTCUT_PREFERENCE))
            .isTrue()
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_acceleration_updatesValue() {
        Settings.Secure.putFloat(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_MOUSE_KEYS_ACCELERATION,
            0.5f,
        )
        // 0.5f / 0.1f = 5
        assertThat(tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_ACCELERATION_SLIDER))
            .isEqualTo(5)

        tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_ACCELERATION_SLIDER, 6)

        val acceleration =
            Settings.Secure.getFloat(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_MOUSE_KEYS_ACCELERATION,
                InputSettings.DEFAULT_MOUSE_KEYS_ACCELERATION,
            )
        assertThat(acceleration).isWithin(0.01f).of(0.6f)
        assertThat(tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_ACCELERATION_SLIDER))
            .isEqualTo(6)
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_maxSpeed_updatesValue() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_MOUSE_KEYS_MAX_SPEED,
            7,
        )
        assertThat(tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAX_SPEED_SLIDER)).isEqualTo(7)

        tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAX_SPEED_SLIDER, 8)

        val speed =
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_MOUSE_KEYS_MAX_SPEED,
                InputSettings.DEFAULT_MOUSE_KEYS_MAX_SPEED,
            )
        assertThat(speed).isEqualTo(8)
        assertThat(tester.get<Int>(MouseKeysApiScreen.KEY_MOUSE_KEYS_MAX_SPEED_SLIDER)).isEqualTo(8)
    }

    @Test
    @EnableFlags(A11yFlags.FLAG_ENABLE_MOUSE_KEY_ENHANCEMENT, Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_usePrimaryKey_updatesValue() {
        InputSettings.setPrimaryKeysForMouseKeysEnabled(context, false)
        assertThat(
                tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_USE_PRIMARY_KEY_PREFERENCE)
            )
            .isFalse()

        tester.set(MouseKeysApiScreen.KEY_MOUSE_KEYS_USE_PRIMARY_KEY_PREFERENCE, true)

        assertThat(InputSettings.isPrimaryKeysForMouseKeysEnabled(context)).isTrue()
        assertThat(
                tester.get<Boolean>(MouseKeysApiScreen.KEY_MOUSE_KEYS_USE_PRIMARY_KEY_PREFERENCE)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun mouseKeysApi_getScreen_flagEnabled_isNotNull() {
        assertThat(mouseKeysApiTester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun mouseKeysApi_getScreen_flagDisabled_isNull() {
        assertThat(mouseKeysApiTester.getScreen()).isNull()
    }

    @Test
    @DisableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun physicalKeyboardAttached_get_flagDisabled_throwsFailedFlagCheckException() {
        assertFailsWith<FailedFlagCheckException> {
            mouseKeysApiTester.get<Boolean>(MouseKeysApi.KEY_PHYSICAL_KEYBOARD_ATTACHED)
        }
    }

    @Test
    @EnableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun physicalKeyboardAttached_get_keyboardAttached_returnsTrue() {
        assertThat(
                mouseKeysApiTester.get<Boolean>(MouseKeysApi.KEY_PHYSICAL_KEYBOARD_ATTACHED)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun physicalKeyboardAttached_get_noKeyboardAttached_returnsFalse() {
        ShadowInputDevice.reset()
        assertThat(
                mouseKeysApiTester.get<Boolean>(MouseKeysApi.KEY_PHYSICAL_KEYBOARD_ATTACHED)
            )
            .isFalse()
    }

    @Test
    @EnableFlags(CatalystFlags.FLAG_SETTINGS_CATALYST_API_27Q2)
    fun physicalKeyboardAttached_set_throwsCannotSetException() {
        assertFailsWith<CannotSetException> {
            mouseKeysApiTester.set(MouseKeysApi.KEY_PHYSICAL_KEYBOARD_ATTACHED, true)
        }
    }

    companion object {
        private const val MOUSE_KEYS_COMPONENT = "com.android.server.accessibility/MouseKeys"
    }
}
