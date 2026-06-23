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

import android.app.supervision.PackageUsagePolicy
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.spa.preference.ComposePreference
import com.android.settings.supervision.applimits.viewmodel.AppLimitEditorViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.PreferenceBinding
import java.time.Duration
import kotlinx.coroutines.launch

class SupervisionAppLimitEditorTimePickerPreference :
    PreferenceMetadata, PreferenceBinding, PreferenceLifecycleProvider {

    override val key: String = KEY
    override val purpose: Int = R.string.supervision_app_limit_editor_time_picker_purpose

    override fun createWidget(context: Context) = ComposePreference(context)

    override fun onCreate(context: PreferenceLifecycleContext) {
        val fragment = context.lifecycleOwner as CatalystFragment
        val viewModel = ViewModelProvider(fragment).get(AppLimitEditorViewModel::class.java)
        val timePickerPreference = context.requirePreference<ComposePreference>(KEY)

        context.lifecycleScope.launch {
            fragment.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.appItem.collect { appItem ->
                    if (appItem != null) {
                        timePickerPreference.setContent {
                            val duration by viewModel.timeLimit.collectAsState()

                            SupervisionTimePicker(
                                initialDuration = duration,
                                onDurationChanged = { newDuration ->
                                    viewModel.updateLimitPolicy(
                                        PackageUsagePolicy.TYPE_TIME_LIMIT,
                                        newDuration,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val KEY = "supervision_app_limit_editor_time_picker_key"
    }
}
