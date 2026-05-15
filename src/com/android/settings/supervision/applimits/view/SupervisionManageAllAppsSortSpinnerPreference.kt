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
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel.SortOption
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.PreferenceBinding
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference

class SupervisionManageAllAppsSortSpinnerPreference(
    private val viewModelProvider: () -> ManageAllAppsViewModel
) : PreferenceBinding, PreferenceMetadata, PreferenceLifecycleProvider {

    override val key: String = KEY

    override val purpose: Int
        get() = R.string.supervision_manage_all_apps_sort_spinner_purpose

    override fun createWidget(context: Context): Preference {
        return SettingsSpinnerPreference(context).apply {
            setAdapter(
                SettingsSpinnerAdapter<String>(context).apply {
                    addAll(SortOption.entries.map { context.getString(it.labelResId) })
                }
            )
            setOnItemSelectedListener(
                object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(
                        parent: AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long,
                    ) {
                        val option = SortOption.entries.getOrNull(position)
                        if (option != null) {
                            viewModelProvider().setSortOption(option)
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
            val initialSortPosition = viewModelProvider().sortOption.value.position
            // Set selection in onCreate instead of createWidget to ensure that the
            // view model is initialized before accessing it.
            preference.setSelection(initialSortPosition)
        }
    }

    companion object {
        const val KEY = "supervision_manage_all_apps_sort_preference"
    }
}
