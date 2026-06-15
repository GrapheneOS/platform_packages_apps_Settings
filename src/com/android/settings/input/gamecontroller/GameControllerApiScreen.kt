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

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.unsafe

// LINT.IfChange
@ProvidePreferenceScreen(GameControllerApiScreen.KEY, parameterized = true)
class GameControllerApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = GameControllerFragment::class,
        purpose = R.string.game_controller_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        parameters {
            parameter(
                name = PARAM_GAME_CONTROLLER_DESCRIPTOR,
                purpose = R.string.game_controller_device_descriptor_param_purpose,
                required = true,
                type =
                    GeneratedParameterType(
                        R.string.game_controller_device_descriptor_param_description,
                        key = TYPE_GAME_CONTROLLER_DESCRIPTOR,
                    ) {
                        // The Catalyst API is a schema that external clients and AI agents query to
                        // understand how to interact with Settings. Exposing valid options here
                        // allows them to know what descriptor strings are valid to pass in as the
                        // parameter.
                        GameControllerUtils.getGameControllers(context).map {
                            GeneratedValue(
                                value = it.inputDeviceIdentifier.descriptor.safe(),
                                description = it.name.unsafe(),
                            )
                        }
                    },
            )

            prepareScreenExtras { extras ->
                val descriptor = parameters[PARAM_GAME_CONTROLLER_DESCRIPTOR]
                val controllers = GameControllerUtils.getGameControllers(context)
                val targetController =
                    controllers.find { it.inputDeviceIdentifier.descriptor == descriptor }
                        ?: throw IllegalStateException(
                            "Controller not found for descriptor: $descriptor"
                        )
                extras.putParcelable(
                    GameControllerUtils.EXTRA_INPUT_DEVICE_IDENTIFIER,
                    targetController.inputDeviceIdentifier,
                )
            }
        }

        precondition(R.string.game_controller_precondition) {
            val descriptor = parameters[PARAM_GAME_CONTROLLER_DESCRIPTOR]
            val controllers = GameControllerUtils.getGameControllers(context)
            if (controllers.any { it.inputDeviceIdentifier.descriptor == descriptor }) {
                Allowed
            } else {
                Custom(R.string.game_controller_unsupported, PreconditionStability.UNSTABLE)
            }
        }
    }

    companion object {
        const val KEY = "game_controller_settings"
        const val TYPE_GAME_CONTROLLER_DESCRIPTOR = "GameControllerDescriptor"
        const val PARAM_GAME_CONTROLLER_DESCRIPTOR = "gameControllerDescriptor"
    }
}
// LINT.ThenChange(GameControllerFragment.kt)
