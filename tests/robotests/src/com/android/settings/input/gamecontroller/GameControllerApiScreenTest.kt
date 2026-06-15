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

package com.android.settings.input.gamecontroller

import android.app.Application
import android.hardware.input.InputManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.InputDevice
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowInputManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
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
@Config(shadows = [ShadowInputManager::class])
class GameControllerApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val tester = ApiTester(GameControllerApiScreen())
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val inputManager: InputManager = context.getSystemService(InputManager::class.java)
    private val shadowInputManager: ShadowInputManager =
        shadowOf(inputManager) as ShadowInputManager

    companion object {
        private const val DEVICE_ID = 1
    }

    @Before
    fun setUp() {
        val device = createFakeController(DEVICE_ID, "Test Controller")
        shadowInputManager.addInputDevice(device)
        tester.initializeScreenParameters(
            Parameters(
                GameControllerApiScreen.PARAM_GAME_CONTROLLER_DESCRIPTOR to device.descriptor
            )
        )
    }

    @After
    fun tearDown() {
        shadowInputManager.removeInputDevice(DEVICE_ID)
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
    fun getLaunchIntent_noHardware_throwsFailedPreconditionException() {
        shadowInputManager.removeInputDevice(DEVICE_ID)
        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_hasHardware_returnsIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchScreenExtras_hasHardware_returnsCorrectExtras() {
        val extras = tester.getLaunchScreenExtras()
        val device = inputManager.getInputDevice(DEVICE_ID)
        assertThat(
                extras.getParcelable<android.hardware.input.InputDeviceIdentifier>(
                    GameControllerUtils.EXTRA_INPUT_DEVICE_IDENTIFIER
                )
            )
            .isEqualTo(device?.identifier)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getParameterOptions_returnsDescriptor() {
        val options =
            tester.getParameterOptions(GameControllerApiScreen.PARAM_GAME_CONTROLLER_DESCRIPTOR)
        val device = inputManager.getInputDevice(DEVICE_ID)
        assertThat(options).containsExactly(device?.descriptor)
    }

    private fun createFakeController(deviceId: Int, name: String): InputDevice {
        return InputDevice.Builder()
            .setSources(InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK)
            .setId(deviceId)
            .setName(name)
            .setDescriptor("device $deviceId")
            .addMotionRange(
                android.view.MotionEvent.AXIS_LTRIGGER,
                InputDevice.SOURCE_JOYSTICK,
                0f,
                1f,
                0f,
                0f,
                0f,
            )
            .addMotionRange(
                android.view.MotionEvent.AXIS_RTRIGGER,
                InputDevice.SOURCE_JOYSTICK,
                0f,
                1f,
                0f,
                0f,
                0f,
            )
            .build()
    }
}
