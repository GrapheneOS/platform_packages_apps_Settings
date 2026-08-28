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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/** Tests for [GameControllerUtils]. */
@RunWith(AndroidJUnit4::class)
class GameControllerUtilsTest {

    @Test
    fun generatedMaps_containExpectedMappings() {
        assertThat(GameControllerUtils.preferenceKeyToNameMap["controller_button_a"])
            .isEqualTo(R.string.game_controller_button_a)
        assertThat(GameControllerUtils.preferenceKeyToIconMap["controller_button_a"])
            .isEqualTo(R.drawable.ic_controller_button_a)
        assertThat(GameControllerUtils.preferenceKeyToButtonMap["controller_button_a"])
            .isEqualTo(KeyEvent.KEYCODE_BUTTON_A)
        assertThat(GameControllerUtils.buttonToPreferenceKeyMap[KeyEvent.KEYCODE_BUTTON_A])
            .isEqualTo("controller_button_a")

        assertThat(GameControllerUtils.preferenceKeyToNameMap["controller_stick_left"])
            .isEqualTo(R.string.game_controller_stick_left)
        assertThat(GameControllerUtils.preferenceKeyToIconMap["controller_stick_left"])
            .isEqualTo(R.drawable.ic_controller_left_stick)
        assertThat(GameControllerUtils.preferenceKeyToAxesMap["controller_stick_left"])
            .asList()
            .containsExactly(MotionEvent.AXIS_X, MotionEvent.AXIS_Y)
            .inOrder()
        assertThat(GameControllerUtils.preferenceKeyToAxesMap["controller_dpad"])
            .asList()
            .containsExactly(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
            .inOrder()
    }
}
