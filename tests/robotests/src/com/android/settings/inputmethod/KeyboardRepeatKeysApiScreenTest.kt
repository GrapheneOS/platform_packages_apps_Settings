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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowInputDevice
import com.android.settings.testutils2.ApiTester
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
class KeyboardRepeatKeysApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(KeyboardRepeatKeysApiScreen())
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
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun get_noKeyboard_throwsCustomException() {
        ShadowInputDevice.reset()
        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_MAIN_SWITCH)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_mainSwitch_updatesValue() {
        InputSettings.setRepeatKeysEnabled(context, false)
        assertThat(tester.get<Boolean>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_MAIN_SWITCH))
            .isFalse()

        tester.set(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_MAIN_SWITCH, true)

        assertThat(InputSettings.isRepeatKeysEnabled(context)).isTrue()
        assertThat(tester.get<Boolean>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_MAIN_SWITCH))
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun set_mainSwitch_missingPermission_fails() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)
        assertFailsWith<MissingPermissionException> {
            tester.set(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_MAIN_SWITCH, true)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_timeout_updatesValue() {
        val testValue =
            KeyboardRepeatKeysTimeOutPreferenceController.REPEAT_KEY_TIMEOUT_VALUE_LIST[1]
        InputSettings.setRepeatKeysTimeout(context, testValue)
        assertThat(tester.get<Int>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_TIMEOUT_PREFERENCE))
            .isEqualTo(1)

        tester.set(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_TIMEOUT_PREFERENCE, 2)

        val updatedValue = InputSettings.getRepeatKeysTimeout(context)
        assertThat(updatedValue)
            .isEqualTo(
                KeyboardRepeatKeysTimeOutPreferenceController.REPEAT_KEY_TIMEOUT_VALUE_LIST[2]
            )
        assertThat(tester.get<Int>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_TIMEOUT_PREFERENCE))
            .isEqualTo(2)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getAndSet_delay_updatesValue() {
        val testValue = KeyboardRepeatKeysDelayPreferenceController.REPEAT_KEY_DELAY_VALUE_LIST[1]
        InputSettings.setRepeatKeysDelay(context, testValue)
        assertThat(tester.get<Int>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_DELAY_PREFERENCE))
            .isEqualTo(1)

        tester.set(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_DELAY_PREFERENCE, 2)

        val updatedValue = InputSettings.getRepeatKeysDelay(context)
        assertThat(updatedValue)
            .isEqualTo(KeyboardRepeatKeysDelayPreferenceController.REPEAT_KEY_DELAY_VALUE_LIST[2])
        assertThat(tester.get<Int>(KeyboardRepeatKeysApiScreen.KEY_REPEAT_KEYS_DELAY_PREFERENCE))
            .isEqualTo(2)
    }
}
