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

import android.app.Application
import android.content.Context
import android.hardware.input.InputManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.InputDevice
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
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
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow.extract
import org.robolectric.shadows.ShadowContextImpl

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowInputManager::class])
class NewKeyboardLayoutPickerApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val tester = ApiTester(NewKeyboardLayoutPickerApiScreen())
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val inputManager: InputManager = context.getSystemService(InputManager::class.java)
    private val shadowInputManager: ShadowInputManager =
        shadowOf(inputManager) as ShadowInputManager

    private val mockInputMethodManager = mock<InputMethodManager>()
    private val mockInputMethodInfo = mock<InputMethodInfo>()
    private val mockInputMethodSubtype = mock<InputMethodSubtype>()

    companion object {
        private const val DEVICE_ID = 1
        private const val DESCRIPTOR = "test_keyboard_descriptor"
    }

    @Before
    fun setUp() {
        val shadowContext = extract<ShadowContextImpl>((context as Application).baseContext)
        shadowContext.setSystemService(Context.INPUT_METHOD_SERVICE, mockInputMethodManager)
        `when`(mockInputMethodManager.getCurrentInputMethodInfoAsUser(any()))
            .thenReturn(mockInputMethodInfo)
        `when`(mockInputMethodManager.getCurrentInputMethodSubtype())
            .thenReturn(mockInputMethodSubtype)

        val device =
            InputDevice.Builder()
                .setId(DEVICE_ID)
                .setName("Test Keyboard")
                .setDescriptor(DESCRIPTOR)
                .setSources(InputDevice.SOURCE_KEYBOARD)
                .setKeyboardType(InputDevice.KEYBOARD_TYPE_ALPHABETIC)
                .build()
        shadowInputManager.addInputDevice(device)
        tester.initializeScreenParameters(
            Parameters(
                NewKeyboardLayoutPickerApiScreen.PARAM_KEYBOARD_DESCRIPTOR to device.descriptor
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
                    InputPeripheralsSettingsUtils.EXTRA_INPUT_DEVICE_IDENTIFIER
                )
            )
            .isEqualTo(device?.identifier)
        assertThat(extras.getCharSequence(InputPeripheralsSettingsUtils.EXTRA_TITLE))
            .isEqualTo(device?.name)
        assertThat(
                extras.getParcelable<InputMethodInfo>(
                    InputPeripheralsSettingsUtils.EXTRA_INPUT_METHOD_INFO
                )
            )
            .isEqualTo(mockInputMethodInfo)
        assertThat(
                extras.getParcelable<InputMethodSubtype>(
                    InputPeripheralsSettingsUtils.EXTRA_INPUT_METHOD_SUBTYPE
                )
            )
            .isEqualTo(mockInputMethodSubtype)
        assertThat(extras.getInt(InputPeripheralsSettingsUtils.EXTRA_USER_ID))
            .isEqualTo(android.os.Process.myUserHandle().identifier)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getParameterOptions_returnsDescriptor() {
        val options =
            tester.getParameterOptions(NewKeyboardLayoutPickerApiScreen.PARAM_KEYBOARD_DESCRIPTOR)
        assertThat(options).containsExactly(DESCRIPTOR)
    }
}
