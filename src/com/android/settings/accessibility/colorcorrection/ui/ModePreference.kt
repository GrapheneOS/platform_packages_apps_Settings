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

package com.android.settings.accessibility.colorcorrection.ui

import android.content.Context
import androidx.preference.Preference
import com.android.graphics.surfaceflinger.flags.Flags
import com.android.settings.R
import com.android.settings.accessibility.colorcorrection.data.ColorCorrectionModeDataStore
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.BooleanValuePreference
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.BooleanValuePreferenceBinding
import com.android.settingslib.widget.SelectorWithWidgetPreference

/**
 * Represents a preference for a specific color correction mode.
 *
 * This sealed class serves as a base for different color correction mode preferences (e.g.,
 * Deuteranomaly, Protanomaly). It handles the common logic for creating and managing the preference
 * widget, interacting with the data store, and managing permissions.
 *
 * @property storage The [ColorCorrectionModeDataStore] used to persist the selected mode.
 */
// LINT.IfChange
sealed class ModePreference(private val storage: KeyValueStore) :
    BooleanValuePreference,
    BooleanValuePreferenceBinding,
    SelectorWithWidgetPreference.OnClickListener,
    PreferenceLifecycleProvider {
    private var mainSettingObserver: KeyedObserver<String?>? = null

    override fun storage(context: Context): KeyValueStore = storage

    override fun getReadPermissions(context: Context): Permissions =
        SettingsSecureStore.getReadPermissions()

    override fun getReadPermit(
        context: Context,
        callingPid: Int,
        callingUid: Int,
    ): @ReadWritePermit Int = ReadWritePermit.ALLOW

    override fun getWritePermissions(context: Context): Permissions =
        SettingsSecureStore.getWritePermissions()

    override fun getWritePermit(
        context: Context,
        callingPid: Int,
        callingUid: Int,
    ): @ReadWritePermit Int = ReadWritePermit.ALLOW

    override val supportsWrite = true

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun createWidget(context: Context): Preference =
        SelectorWithWidgetPreference(context).apply {
            // We don't want to truncate the text on the detail page,
            // since that's the only place the user can see it.
            setTitleMaxLines(4)
            setOnClickListener(this@ModePreference)
        }

    override fun getEnabledDescription(): String = "Color correction must be enabled."

    override fun getEnabledStability() = PreconditionStability.UNSTABLE

    override fun isEnabled(context: Context): Boolean {
        if (Flags.improveColorCorrectionNonDesktop()) {
            return true
        }
        return SettingsSecureStore.get(context).getBoolean(ColorCorrectionMainSwitchPreference.STORAGE_KEY)
            ?: false
    }

    override fun onCreate(context: PreferenceLifecycleContext) {
        mainSettingObserver =
            KeyedObserver<String?> { _, _ -> context.notifyPreferenceChange(key) }
                .apply {
                    SettingsSecureStore.get(context)
                        .addObserver(
                            ColorCorrectionMainSwitchPreference.STORAGE_KEY,
                            this,
                            HandlerExecutor.main,
                        )
                }
    }

    override fun onDestroy(context: PreferenceLifecycleContext) {
        mainSettingObserver?.run {
            SettingsSecureStore.get(context)
                .removeObserver(ColorCorrectionMainSwitchPreference.STORAGE_KEY, this)
        }
    }

    override fun onRadioButtonClicked(emiter: SelectorWithWidgetPreference) {
        emiter.isChecked = true
        if (Flags.improveColorCorrectionNonDesktop()) {
            SettingsSecureStore.get(emiter.context)
                .setBoolean(ColorCorrectionMainSwitchPreference.STORAGE_KEY, true)
        }
    }
}

// LINT.ThenChange(ColorCorrectionApiFirstScreen.kt)

class DeuteranomalyModePreference(storage: KeyValueStore) : ModePreference(storage) {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_mode_deuteranomaly_purpose

    override val title: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_deuteranomaly_title
            } else {
                R.string.daltonizer_mode_deuteranomaly_title
            }

    override val summary: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_deuteranomaly_summary
            } else {
                R.string.daltonizer_mode_deuteranomaly_summary
            }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "daltonizer_mode_deuteranomaly"
    }
}

class ProtanomalyModePreference(storage: KeyValueStore) : ModePreference(storage) {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_mode_protanomaly_purpose

    override val title: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_protanomaly_title
            } else {
                R.string.daltonizer_mode_protanomaly_title
            }

    override val summary: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_protanomaly_summary
            } else {
                R.string.daltonizer_mode_protanomaly_summary
            }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "daltonizer_mode_protanomaly"
    }
}

class TritanomalyModePreference(storage: KeyValueStore) : ModePreference(storage) {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_mode_tritanomaly_purpose

    override val title: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_tritanomaly_title
            } else {
                R.string.daltonizer_mode_tritanomaly_title
            }

    override val summary: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_tritanomaly_summary
            } else {
                R.string.daltonizer_mode_tritanomaly_summary
            }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "daltonizer_mode_tritanomaly"
    }
}

class GrayscaleModePreference(storage: KeyValueStore) : ModePreference(storage) {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_mode_grayscale_purpose

    override val title: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_grayscale_title
            } else {
                R.string.daltonizer_mode_grayscale_title
            }

    override val summary: Int
        get() =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_grayscale_summary
            } else {
                0
            }

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "daltonizer_mode_grayscale"
    }
}
