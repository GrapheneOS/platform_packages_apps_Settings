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
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.extensions.isInSetupWizard
import com.android.settings.inputmethod.InputPeripheralsSettingsUtils
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.preferencesapi.Stability

class FollowKeyboardSwitchPreference :
    SwitchPreference(
        KEY,
        R.string.accessibility_magnification_follow_keyboard_enabled_purpose,
        R.string.accessibility_screen_magnification_follow_keyboard_title,
        R.string.accessibility_screen_magnification_follow_keyboard_summary,
    ),
    PreferenceAvailabilityProvider,
    PreferenceLifecycleProvider {
    private var mInputDeviceListener: InputDeviceListener? = null

    override fun onStart(context: PreferenceLifecycleContext) {
        super.onStart(context)
        if (Flags.enableMagnificationPreferenceDynamicUpdateViaInputListener()) {
            val inputDeviceListener = InputDeviceListener(context, KEY)
            mInputDeviceListener = inputDeviceListener
            context
                .getSystemService(InputManager::class.java)
                ?.registerInputDeviceListener(inputDeviceListener, Handler(Looper.getMainLooper()))
        }
    }

    override fun onStop(context: PreferenceLifecycleContext) {
        super.onStop(context)
        if (Flags.enableMagnificationPreferenceDynamicUpdateViaInputListener()) {
            mInputDeviceListener?.let {
                context
                    .getSystemService(InputManager::class.java)
                    ?.unregisterInputDeviceListener(it)
                it.cancelPendingUpdates()
                mInputDeviceListener = null
            }
        }
    }

    override fun storage(context: Context): KeyValueStore = context.dataStore

    override fun getReadPermissions(context: Context) = SettingsSecureStore.getReadPermissions()

    override fun getWritePermissions(context: Context) = SettingsSecureStore.getWritePermissions()

    override fun getReadPermit(
        context: Context,
        callingPid: Int,
        callingUid: Int,
    ): @ReadWritePermit Int = ReadWritePermit.ALLOW

    override fun getWritePermit(
        context: Context,
        callingPid: Int,
        callingUid: Int,
    ): @ReadWritePermit Int? = ReadWritePermit.ALLOW

    override val availabilityDescription =
        "The device must not be during setup and must have a keyboard connected."

    override fun getAvailabilityStability() = Stability.UNSTABLE

    override fun isAvailable(context: Context): Boolean {
        return !context.isInSetupWizard() && InputPeripheralsSettingsUtils.isHardKeyboard()
    }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = Settings.Secure.ACCESSIBILITY_MAGNIFICATION_FOLLOW_KEYBOARD_ENABLED
        private val Context.dataStore: KeyValueStore
            get() = SettingsSecureStore.get(this).apply { setDefaultValue(KEY, true) }
    }
}
