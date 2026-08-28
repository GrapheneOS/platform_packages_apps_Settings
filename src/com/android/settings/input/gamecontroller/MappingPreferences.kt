/*
 * Copyright 2026 The Android Open Source Project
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

import android.view.KeyEvent
import android.view.MotionEvent
import com.android.settings.R

/** Contains declarative mapping preferences for game controllers. */
object MappingPreferences {
    val BUTTONS: List<ButtonMappingPreference> =
        listOf(
            ButtonMappingPreference(
                key = "controller_button_a",
                nameResId = R.string.game_controller_button_a,
                iconResId = R.drawable.ic_controller_button_a,
                button = KeyEvent.KEYCODE_BUTTON_A,
            ),
            ButtonMappingPreference(
                key = "controller_button_b",
                nameResId = R.string.game_controller_button_b,
                iconResId = R.drawable.ic_controller_button_b,
                button = KeyEvent.KEYCODE_BUTTON_B,
            ),
            ButtonMappingPreference(
                key = "controller_button_x",
                nameResId = R.string.game_controller_button_x,
                iconResId = R.drawable.ic_controller_button_x,
                button = KeyEvent.KEYCODE_BUTTON_X,
            ),
            ButtonMappingPreference(
                key = "controller_button_y",
                nameResId = R.string.game_controller_button_y,
                iconResId = R.drawable.ic_controller_button_y,
                button = KeyEvent.KEYCODE_BUTTON_Y,
            ),
            ButtonMappingPreference(
                key = "controller_button_l1",
                nameResId = R.string.game_controller_button_l1,
                iconResId = R.drawable.ic_controller_button_l1,
                button = KeyEvent.KEYCODE_BUTTON_L1,
            ),
            ButtonMappingPreference(
                key = "controller_button_r1",
                nameResId = R.string.game_controller_button_r1,
                iconResId = R.drawable.ic_controller_button_r1,
                button = KeyEvent.KEYCODE_BUTTON_R1,
            ),
            ButtonMappingPreference(
                key = "controller_button_l2",
                nameResId = R.string.game_controller_button_l2,
                iconResId = R.drawable.ic_controller_button_l2,
                button = KeyEvent.KEYCODE_BUTTON_L2,
            ),
            ButtonMappingPreference(
                key = "controller_button_r2",
                nameResId = R.string.game_controller_button_r2,
                iconResId = R.drawable.ic_controller_button_r2,
                button = KeyEvent.KEYCODE_BUTTON_R2,
            ),
            ButtonMappingPreference(
                key = "controller_button_thumbl",
                nameResId = R.string.game_controller_button_thumbl,
                iconResId = R.drawable.ic_controller_button_thumbl,
                button = KeyEvent.KEYCODE_BUTTON_THUMBL,
            ),
            ButtonMappingPreference(
                key = "controller_button_thumbr",
                nameResId = R.string.game_controller_button_thumbr,
                iconResId = R.drawable.ic_controller_button_thumbr,
                button = KeyEvent.KEYCODE_BUTTON_THUMBR,
            ),
        )

    val AXES: List<AxisMappingPreference> =
        listOf(
            AxisMappingPreference(
                key = "controller_dpad",
                nameResId = R.string.game_controller_dpad,
                iconResId = R.drawable.ic_controller_dpad,
                axes = arrayOf(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y),
            ),
            AxisMappingPreference(
                key = "controller_stick_left",
                nameResId = R.string.game_controller_stick_left,
                iconResId = R.drawable.ic_controller_left_stick,
                axes = arrayOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y),
            ),
            AxisMappingPreference(
                key = "controller_stick_right",
                nameResId = R.string.game_controller_stick_right,
                iconResId = R.drawable.ic_controller_right_stick,
                axes = arrayOf(MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ),
            ),
        )

    val ALL: List<MappingPreference> = BUTTONS + AXES

    val ALL_BY_KEY: Map<String, MappingPreference> = ALL.associateBy { it.key }
}

