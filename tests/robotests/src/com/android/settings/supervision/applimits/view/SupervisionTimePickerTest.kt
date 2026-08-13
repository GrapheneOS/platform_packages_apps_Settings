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

package com.android.settings.supervision.applimits.view

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settingslib.utils.StringUtil
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SupervisionTimePickerTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rendersHoursAndMinutesLabels() {
        val initialDuration = Duration.ofHours(2).plusMinutes(45)

        composeTestRule.setContent {
            SupervisionTimePicker(initialDuration = initialDuration, onDurationChanged = {})
        }

        val hoursLabel = context.getString(R.string.supervision_time_picker_hours_label)
        val minutesLabel = context.getString(R.string.supervision_time_picker_minutes_label)

        composeTestRule.onNodeWithText(hoursLabel).assertIsDisplayed()
        composeTestRule.onNodeWithText(minutesLabel).assertIsDisplayed()
    }

    @Test
    fun rendersAccessibilityContentDescriptions() {
        val hours = 1
        val minutes = 30
        val initialDuration = Duration.ofHours(hours.toLong()).plusMinutes(minutes.toLong())

        composeTestRule.setContent {
            SupervisionTimePicker(initialDuration = initialDuration, onDurationChanged = {})
        }

        val hoursDescription =
            StringUtil.getIcuPluralsString(
                context,
                hours,
                R.string.supervision_time_picker_hours_content_description,
            )
        val minutesDescription =
            StringUtil.getIcuPluralsString(
                context,
                minutes,
                R.string.supervision_time_picker_minutes_content_description,
            )

        composeTestRule.onNodeWithContentDescription(hoursDescription).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(minutesDescription).assertIsDisplayed()
    }

    @Test
    fun rendersInitialZeroDuration() {
        composeTestRule.setContent {
            SupervisionTimePicker(initialDuration = Duration.ZERO, onDurationChanged = {})
        }

        val hoursDescription =
            StringUtil.getIcuPluralsString(
                context,
                0,
                R.string.supervision_time_picker_hours_content_description,
            )
        val minutesDescription =
            StringUtil.getIcuPluralsString(
                context,
                0,
                R.string.supervision_time_picker_minutes_content_description,
            )

        composeTestRule.onNodeWithContentDescription(hoursDescription).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(minutesDescription).assertIsDisplayed()
    }
}
