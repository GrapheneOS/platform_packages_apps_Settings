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
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.MagnificationCapabilities
import com.android.settings.accessibility.MagnificationCapabilities.MagnificationMode.ALL
import com.android.settings.accessibility.MagnificationCapabilities.MagnificationMode.FULLSCREEN
import com.android.settings.accessibility.extensions.isInSetupWizard
import com.android.settings.accessibility.screenmagnification.dialogs.CursorFollowingModeChooser
import com.android.settings.inputmethod.InputPeripheralsSettingsUtils
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.DiscreteIntValue
import com.android.settingslib.metadata.PersistentPreference
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.PreferenceBinding

class CursorFollowingPreference :
    PreferenceBinding,
    DiscreteIntValue,
    PersistentPreference<Int>,
    PreferenceSummaryProvider,
    PreferenceLifecycleProvider,
    PreferenceAvailabilityProvider,
    Preference.OnPreferenceClickListener,
    KeyedObserver<String?> {

    private lateinit var lifecycleContext: PreferenceLifecycleContext
    private var mInputDeviceListener: InputDeviceListener? = null

    override val valueType: Class<Int>
        get() = Int::class.javaObjectType

    override val key: String
        get() = KEY

    override val storageKey: String
        get() = STORAGE_KEY

    override val purpose: Int
        get() = R.string.accessibility_magnification_cursor_following_mode_purpose

    override val title: Int
        get() = R.string.accessibility_magnification_cursor_following_title

    override val values: Int
        get() = R.array.magnification_cursor_following_mode_values

    override val valuesDescription: Int
        get() = R.array.magnification_cursor_following_mode_summaries

    override fun getSummary(context: Context): CharSequence? {
        if (isEnabled(context)) {
            val mode = storage(context).getInt(KEY)

            val stringId: Int =
                when (mode) {
                    Settings.Secure.ACCESSIBILITY_MAGNIFICATION_CURSOR_FOLLOWING_MODE_CENTER ->
                        R.string.accessibility_magnification_cursor_following_center_full_screen

                    Settings.Secure.ACCESSIBILITY_MAGNIFICATION_CURSOR_FOLLOWING_MODE_EDGE ->
                        R.string.accessibility_magnification_cursor_following_edge_full_screen

                    else ->
                        R.string.accessibility_magnification_cursor_following_continuous_full_screen
                }
            return context.getText(stringId)
        }

        return context.getText(
            R.string.accessibility_magnification_cursor_following_unavailable_summary
        )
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

    override val supportsWrite = true

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        preference.onPreferenceClickListener = this
    }

    override fun onCreate(context: PreferenceLifecycleContext) {
        super.onCreate(context)
        lifecycleContext = context
    }

    override fun onStart(context: PreferenceLifecycleContext) {
        super.onStart(context)
        storage(context)
            .addObserver(MagnificationCapabilities.KEY_CAPABILITY, this, HandlerExecutor.main)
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
        storage(context).removeObserver(MagnificationCapabilities.KEY_CAPABILITY, this)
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

    override fun onKeyChanged(key: String?, reason: Int) {
        lifecycleContext.notifyPreferenceChange(KEY)
    }

    override val availabilityDescription =
        "The device must not be during setup and must have a mouse connected."

    override fun getAvailabilityStability() = PreconditionStability.UNSTABLE

    override fun isAvailable(context: Context): Boolean {
        return !context.isInSetupWizard() && isMagnificationCursorFollowingModeDialogSupported()
    }

    override fun getEnabledDescription(): String =
        "Screen magnification must be set to 'full screen' or 'switch between full and partial screen'"

    override fun getEnabledStability() = PreconditionStability.UNSTABLE

    override fun isEnabled(context: Context): Boolean {
        @MagnificationCapabilities.MagnificationMode
        val mode = MagnificationCapabilities.getCapabilities(context)
        return mode == FULLSCREEN || mode == ALL
    }

    override fun onPreferenceClick(preference: Preference): Boolean {
        CursorFollowingModeChooser.showDialog(
            lifecycleContext.childFragmentManager,
            CURSOR_FOLLOWING_MODE_CHOOSER_REQUEST_KEY,
        )
        return true
    }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    private fun isMagnificationCursorFollowingModeDialogSupported(): Boolean {
        return InputPeripheralsSettingsUtils.isMouse() || InputPeripheralsSettingsUtils.isTouchpad()
    }

    companion object {
        const val KEY = "prf_magnification_cursor_mode"
        const val STORAGE_KEY = Settings.Secure.ACCESSIBILITY_MAGNIFICATION_CURSOR_FOLLOWING_MODE
        private const val CURSOR_FOLLOWING_MODE_CHOOSER_REQUEST_KEY = "cursorFollowingModeChooser"

        private val Context.dataStore: KeyValueStore
            get() =
                SettingsSecureStore.get(this).apply {
                    setDefaultValue(
                        STORAGE_KEY,
                        Settings.Secure.ACCESSIBILITY_MAGNIFICATION_CURSOR_FOLLOWING_MODE_CONTINUOUS,
                    )
                }.withKeyMapping(KEY, STORAGE_KEY)
    }
}
