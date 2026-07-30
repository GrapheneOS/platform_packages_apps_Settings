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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.settings.R
import com.android.settingslib.utils.StringUtil
import java.time.Duration
import java.util.concurrent.TimeUnit

private val HOURS_IN_DAY = TimeUnit.DAYS.toHours(1).toInt()
private val MINUTES_IN_HOUR = TimeUnit.HOURS.toMinutes(1).toInt()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SupervisionTimePicker(
    initialDuration: Duration,
    onDurationChanged: (Duration) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val initialHours = initialDuration.toHours().toInt() % HOURS_IN_DAY
    val initialMinutes = initialDuration.toMinutes().toInt() % MINUTES_IN_HOUR

    val hourState = rememberScrollFieldState(itemCount = HOURS_IN_DAY, index = initialHours)
    val minuteState = rememberScrollFieldState(itemCount = MINUTES_IN_HOUR, index = initialMinutes)

    // Sync state of the picker back to caller when scrolled
    val currentHour = hourState.selectedOption
    val currentMinute = minuteState.selectedOption

    LaunchedEffect(currentHour, currentMinute) {
        val newDuration = Duration.ofHours(currentHour.toLong()).plusMinutes(currentMinute.toLong())
        if (newDuration != initialDuration) {
            onDurationChanged(newDuration)
        }
    }

    // Set the picker to show the initial duration
    LaunchedEffect(initialDuration) {
        if (initialHours != hourState.selectedOption) {
            hourState.scrollToOption(initialHours)
        }
        if (initialMinutes != minuteState.selectedOption) {
            minuteState.scrollToOption(initialMinutes)
        }
    }

    Row(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceBright).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        ScrollField(
            state = hourState,
            contentDescription =
                StringUtil.getIcuPluralsString(
                    context,
                    currentHour,
                    R.string.supervision_time_picker_hours_content_description,
                ),
            modifier = Modifier.size(width = 80.dp, height = 160.dp).disallowParentIntercept(),
            colors =
                ScrollFieldDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        )

        Text(
            text = stringResource(R.string.supervision_time_picker_separator),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        ScrollField(
            state = minuteState,
            contentDescription =
                StringUtil.getIcuPluralsString(
                    context,
                    currentMinute,
                    R.string.supervision_time_picker_minutes_content_description,
                ),
            modifier = Modifier.size(width = 80.dp, height = 160.dp).disallowParentIntercept(),
            colors =
                ScrollFieldDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        )
    }
}

/**
 * Modifier that prevents the parent view from intercepting touch events when the user is scrolling
 * the scroll field.
 */
@Composable
private fun Modifier.disallowParentIntercept(): Modifier {
    val view = LocalView.current
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.any { it.pressed }) {
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
        }
    }
}
