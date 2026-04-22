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

package com.android.settings.connecteddevice.display

import android.hardware.display.DisplayManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

// LINT.IfChange
@ProvidePreferenceScreen(TabbedDisplayApiScreen.KEY, parameterized = true)
class TabbedDisplayApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.CONNECTED_DEVICES,
        fragment = TabbedDisplayPreferenceFragment::class,
        purpose = R.string.external_display_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q2() }

        parameters {
            parameter(
                name = "display_id",
                purpose = R.string.external_display_id_parameter_purpose,
                required = true,
                type = DisplayId(allowInternal = true, allowExternal = true),
            )

            prepareScreenExtras { extras ->
                val paramIdString = parameters["display_id"]
                val paramId =
                    requireNotNull(paramIdString?.toIntOrNull()) {
                        R.string.external_display_invalid_id
                    }

                extras.putInt(ExternalDisplaySettingsConfiguration.DISPLAY_ID_ARG, paramId)
            }
        }

        preconditions(R.string.external_display_connected_preconditions) {
            val displayManager = context.getSystemService(DisplayManager::class.java)
            val displayInjector = ConnectedDisplayInjector(context)

            val hasExternalDisplay =
                displayManager?.displays?.any { display ->
                    displayInjector.isConnectedDisplay(display)
                } ?: false

            if (hasExternalDisplay) {
                Allowed
            } else {
                Custom(
                    R.string.external_display_connected_unavailable,
                    stability = PreconditionStability.UNSTABLE,
                )
            }
        }
    }

    companion object {
        const val KEY = "external_display_screen"
    }
}
// LINT.ThenChange(TabbedDisplayPreferenceFragment.kt)
