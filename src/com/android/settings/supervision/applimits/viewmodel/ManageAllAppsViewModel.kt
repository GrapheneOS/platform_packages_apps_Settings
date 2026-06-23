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

package com.android.settings.supervision.applimits.viewmodel

import android.app.supervision.PackageUsagePolicy
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import kotlin.comparisons.compareBy
import kotlin.comparisons.compareByDescending
import kotlin.comparisons.thenByDescending
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** ViewModel for managing the state of supervision app limits. */
class ManageAllAppsViewModel(private val repository: SupervisionAppLimitsRepository) : ViewModel() {

    enum class SortOption(
        val position: Int,
        val labelResId: Int,
        val comparator: Comparator<AppItemData>,
    ) {
        TIME_SPENT_TODAY(
            0,
            R.string.supervision_manage_all_apps_sort_by_time_spent_today,
            compareBy<AppItemData> { it.policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED }
                .thenByDescending { it.usageDuration }
                .thenBy { it.appName },
        ),
        NAME(1, R.string.supervision_manage_all_apps_sort_by_name, compareBy { it.appName }),
        RECENTLY_INSTALLED(
            2,
            R.string.supervision_manage_all_apps_sort_by_recently_installed,
            compareByDescending { it.installationTime },
        ),
    }

    enum class FilterOption(
        val position: Int,
        val filterFunction: (List<AppItemData>) -> List<AppItemData>,
    ) {
        WITH_LIMITS(
            0,
            { apps -> apps.filter { it.policy?.getType() == PackageUsagePolicy.TYPE_TIME_LIMIT } },
        ) {
            override fun getLabel(context: Context, count: Int): String {
                return context.getString(
                    R.string.supervision_manage_all_apps_filter_by_limits,
                    count,
                )
            }
        },
        BLOCKED(
            1,
            { apps -> apps.filter { it.policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED } },
        ) {
            override fun getLabel(context: Context, count: Int): String {
                return context.getString(
                    R.string.supervision_manage_all_apps_filter_by_blocked,
                    count,
                )
            }
        },
        ALL(2, { apps -> apps }) {
            override fun getLabel(context: Context, count: Int): String {
                return context.getString(R.string.supervision_manage_all_apps_filter_all_apps)
            }
        };

        abstract fun getLabel(context: Context, count: Int): String
    }

    /** List of installed apps on the device. */
    private val _installedApps = MutableStateFlow<List<AppItemData>>(emptyList())
    val installedApps: StateFlow<List<AppItemData>> = _installedApps.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.TIME_SPENT_TODAY)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _filterOption = MutableStateFlow(FilterOption.ALL)
    val filterOption: StateFlow<FilterOption> = _filterOption.asStateFlow()

    val sortedApps: StateFlow<List<AppItemData>> =
        combine(_installedApps, _sortOption, _filterOption) { apps, sortOption, filterOption ->
                filterOption.filterFunction(apps).sortedWith(sortOption.comparator)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())


    var selectedPackageName: String? = null

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun setFilterOption(option: FilterOption) {
        _filterOption.value = option
    }

    init {
        viewModelScope.launch { _installedApps.value = repository.loadInstalledApps() }
    }

    /** Updates the installed apps with the new policy. */
    fun updateInstalledApps(policy: PackageUsagePolicy) {
        val packageName = policy.getPackageName()
        _installedApps.update { list ->
            list.map { app ->
                // Only update if the new policy has a higher version number than the current
                // one to avoid stale policy overrides.
                if (
                    app.packageName == packageName &&
                        (app.policy == null || policy.version > app.policy.version)
                ) {

                    app.copy(policy = policy)
                } else {
                    app
                }
            }
        }
    }

    /**
     * Factory for creating a [ManageAllAppsViewModel] with a constructor that takes a
     * [SupervisionAppLimitsRepository].
     */
    class Factory(private val repository: SupervisionAppLimitsRepository) :
        ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ManageAllAppsViewModel::class.java)) {
                return ManageAllAppsViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: $modelClass")
        }
    }
}
