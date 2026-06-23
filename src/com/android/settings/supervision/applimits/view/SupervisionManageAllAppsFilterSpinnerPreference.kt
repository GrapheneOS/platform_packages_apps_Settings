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
import android.view.View
import android.widget.AdapterView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel.FilterOption
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.PreferenceBinding
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference
import kotlinx.coroutines.launch

class SupervisionManageAllAppsFilterSpinnerPreference(
    private val viewModelProvider: () -> ManageAllAppsViewModel
) : PreferenceBinding, PreferenceMetadata, PreferenceLifecycleProvider {

    override val key: String = KEY

    override val purpose: Int
        get() = R.string.supervision_manage_all_apps_filter_spinner_purpose

    override fun createWidget(context: Context): Preference {
        return SettingsSpinnerPreference(context).apply {
            setOnItemSelectedListener(
                object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(
                        parent: AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long,
                    ) {
                        val option = FilterOption.entries.getOrNull(position)
                        if (option != null) {
                            viewModelProvider().setFilterOption(option)
                        }
                    }

                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            )
        }
    }

    override fun onCreate(context: PreferenceLifecycleContext) {
        super.onCreate(context)
        val preference = context.findPreference<SettingsSpinnerPreference>(key)
        if (preference != null) {
            val initialFilterPosition = viewModelProvider().filterOption.value.position
            preference.setSelection(initialFilterPosition)

            val viewModel = viewModelProvider()
            val prefContext = preference.context

            context.lifecycleScope.launch {
                context.lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.installedApps.collect { apps ->
                        val adapter = SettingsSpinnerAdapter<String>(prefContext)
                        adapter.addAll(
                            FilterOption.entries.map { option ->
                                val count = option.filterFunction(apps).size
                                option.getLabel(prefContext, count)
                            }
                        )
                        preference.setAdapter(adapter)
                    }
                }
            }
        }
    }

    companion object {
        const val KEY = "supervision_manage_all_apps_filter_preference"
    }
}
