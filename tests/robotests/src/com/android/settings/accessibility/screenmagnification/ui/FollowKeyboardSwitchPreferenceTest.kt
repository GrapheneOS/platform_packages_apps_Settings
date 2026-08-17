/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.accessibility.screenmagnification.ui

import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.testutils.SettingsStoreRule
import com.android.settings.testutils.inflateViewHolder
import com.android.settings.testutils.shadow.ShadowInputDevice
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.preference.createAndBindWidget
import com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_SETUP_FLOW
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameters
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.reset
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@Config(shadows = [ShadowInputDevice::class])
@RunWith(RobolectricTestParameterInjector::class)
class FollowKeyboardSwitchPreferenceTest {
    @get:Rule(order = 0) val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preference = FollowKeyboardSwitchPreference()
    private val mockInputManager: InputManager = mock()

    @Test
    fun key() {
        assertThat(preference.key)
            .isEqualTo(Settings.Secure.ACCESSIBILITY_MAGNIFICATION_FOLLOW_KEYBOARD_ENABLED)
    }

    @Test
    fun getTitle() {
        assertThat(preference.title)
            .isEqualTo(R.string.accessibility_screen_magnification_follow_keyboard_title)
    }

    @Test
    fun getSummary() {
        assertThat(preference.summary)
            .isEqualTo(R.string.accessibility_screen_magnification_follow_keyboard_summary)
    }

    @Test
    fun getReadPermissions_returnsSettingsSecureStoreReadPermissions() {
        assertThat(preference.getReadPermissions(context))
            .isEqualTo(SettingsSecureStore.getReadPermissions())
    }

    @Test
    fun getWritePermissions_returnsSettingsSecureStoreWritePermissions() {
        assertThat(preference.getWritePermissions(context))
            .isEqualTo(SettingsSecureStore.getWritePermissions())
    }

    @Test
    fun getReadPermit_returnsAllow() {
        assertThat(preference.getReadPermit(context, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getWritePermit_returnsAllow() {
        assertThat(preference.getWritePermit(context, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun defaultValue_isTrue() {
        val preferenceWidget = createFollowKeyboardWidget()
        assertThat(preferenceWidget.isChecked).isTrue()
    }

    @Test
    @TestParameters(
        value =
            [
                "{settingsEnabled: false, expectedChecked: true}",
                "{settingsEnabled: true, expectedChecked: false}",
            ]
    )
    fun performClick(settingsEnabled: Boolean, expectedChecked: Boolean) {
        getStorage()
            .setBoolean(
                Settings.Secure.ACCESSIBILITY_MAGNIFICATION_FOLLOW_KEYBOARD_ENABLED,
                settingsEnabled,
            )
        val preferenceWidget = createFollowKeyboardWidget()
        assertThat(preferenceWidget.isChecked).isEqualTo(settingsEnabled)

        preferenceWidget.performClick()

        assertThat(preferenceWidget.isChecked).isEqualTo(expectedChecked)
        assertThat(
                getStorage()
                    .getBoolean(Settings.Secure.ACCESSIBILITY_MAGNIFICATION_FOLLOW_KEYBOARD_ENABLED)
            )
            .isEqualTo(expectedChecked)
    }

    @Test
    @TestParameters(
        value =
            [
                "{inSetupWizard: false, hasHardwareKeyboard: false, expectedAvailable: false}",
                "{inSetupWizard: false, hasHardwareKeyboard: true, expectedAvailable: true}",
                "{inSetupWizard: true, hasHardwareKeyboard: false, expectedAvailable: false}",
                "{inSetupWizard: true, hasHardwareKeyboard: true, expectedAvailable: false}",
            ]
    )
    fun isAvailable(
        inSetupWizard: Boolean,
        hasHardwareKeyboard: Boolean,
        expectedAvailable: Boolean,
    ) {
        assertIsAvailable(inSetupWizard, hasHardwareKeyboard, expectedAvailable)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_MAGNIFICATION_PREFERENCE_DYNAMIC_UPDATE_VIA_INPUT_LISTENER)
    fun onStart_inputDeviceAdded_notifiesPreferenceChangeAfterDelay() {
        val mockLifecycleContext = createMockLifecycleContext()
        preference.onCreate(mockLifecycleContext)
        val captor = argumentCaptor<InputManager.InputDeviceListener>()
        preference.onStart(mockLifecycleContext)
        verify(mockInputManager).registerInputDeviceListener(captor.capture(), any())
        val listener = captor.firstValue
        reset(mockLifecycleContext)

        listener.onInputDeviceAdded(1)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

        verify(mockLifecycleContext).notifyPreferenceChange(preference.key)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_MAGNIFICATION_PREFERENCE_DYNAMIC_UPDATE_VIA_INPUT_LISTENER)
    fun onStart_multipleInputDeviceChanges_notifiesPreferenceChangeAfterDelay() {
        val mockLifecycleContext = createMockLifecycleContext()
        preference.onCreate(mockLifecycleContext)
        val captor = argumentCaptor<InputManager.InputDeviceListener>()
        preference.onStart(mockLifecycleContext)
        verify(mockInputManager).registerInputDeviceListener(captor.capture(), any())
        val listener = captor.firstValue
        reset(mockLifecycleContext)

        listener.onInputDeviceAdded(1)
        listener.onInputDeviceChanged(1)
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
        listener.onInputDeviceRemoved(1)
        ShadowLooper.idleMainLooper(1000, TimeUnit.MILLISECONDS)

        verify(mockLifecycleContext).notifyPreferenceChange(preference.key)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_MAGNIFICATION_PREFERENCE_DYNAMIC_UPDATE_VIA_INPUT_LISTENER)
    fun onStart_flagOff_neverRegisterInputDeviceListener() {
        val mockLifecycleContext = createMockLifecycleContext()
        preference.onCreate(mockLifecycleContext)

        preference.onStart(mockLifecycleContext)

        verify(mockInputManager, never()).registerInputDeviceListener(any(), any())
    }

    private fun assertIsAvailable(
        inSetupWizard: Boolean,
        hasHardwareKeyboard: Boolean,
        expectedAvailability: Boolean,
    ) {
        var activityController: ActivityController<ComponentActivity>? = null
        try {
            activityController =
                ActivityController.of(
                        ComponentActivity(),
                        Intent().apply { putExtra(EXTRA_IS_SETUP_FLOW, inSetupWizard) },
                    )
                    .create()
                    .start()
                    .postCreate(null)
                    .resume()
            setHardwareKeyboard(hasHardwareKeyboard)
            assertThat(preference.isAvailable(activityController.get()))
                .isEqualTo(expectedAvailability)
        } finally {
            activityController?.destroy()
        }
    }

    private fun setHardwareKeyboard(hasConnectedMouse: Boolean) {
        if (hasConnectedMouse) {
            val device = ShadowInputDevice.makeFullKeyboardInputDevicebyId(/* id= */ 1)
            ShadowInputDevice.addDevice(device.id, device)
        } else {
            ShadowInputDevice.reset()
        }
    }

    private fun createMockLifecycleContext(): PreferenceLifecycleContext = mock {
        on { getSystemService(InputManager::class.java) } doReturn mockInputManager
    }

    private fun createFollowKeyboardWidget(): SwitchPreferenceCompat =
        preference.createAndBindWidget<SwitchPreferenceCompat>(context).apply {
            inflateViewHolder()
        }

    private fun getStorage(): KeyValueStore = preference.storage(context)
}
