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

package com.android.settings.notification

import android.app.Flags
import com.android.settings.R
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category

/** Screen API for the second entry point of Status Bar Settings from System settings. */
@ProvidePreferenceScreen(StatusBarSettingsSystemApiScreen.KEY)
class StatusBarSettingsSystemApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = StatusBarSettings::class,
        purpose = R.string.status_bar_settings_screen_purpose,
    ) {
    init {
        // Feature flag check
        flag { Flags.statusBarSettings() }
    }

    companion object {
        const val KEY = "status_bar_settings_system_screen"
    }
}
