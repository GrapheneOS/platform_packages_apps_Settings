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

package com.android.settings.accessibility.shortcuts.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.preference.Preference
import com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType
import com.android.settings.R
import com.android.settings.accessibility.shortcuts.ShortcutOptionPreference as ShortcutOptionWidget
import com.android.settingslib.metadata.PreferenceMetadata

class VolumeKeysShortcutPreference(context: Context, targets: Set<String>) :
    ShortcutOptionPreference(context, UserShortcutType.HARDWARE, targets) {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.shortcut_volume_keys_pref_purpose

    override val title: Int
        get() = R.string.accessibility_shortcut_edit_dialog_title_hardware

    override val summary: Int
        get() = R.string.accessibility_shortcut_edit_dialog_summary_hardware

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        if (preference is ShortcutOptionWidget) {
            // If device is keyboard enabled, then show the keyboard-specific volume key image.
            if (isDesktopKeyboardShortcutEnabled()) {
                preference.setIntroImageResId(
                    R.drawable.accessibility_shortcut_type_keyboard_volume_keys
                )
            } else {
                preference.setIntroImageResId(R.drawable.accessibility_shortcut_type_volume_keys)
            }
        }
    }

    fun isDesktopKeyboardShortcutEnabled() =
        context.packageManager.run { hasSystemFeature(PackageManager.FEATURE_PC) }

    companion object {
        private const val KEY = "shortcut_volume_keys_pref"
    }
}
