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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** ViewModel for managing the state of the app limit editor screen. */
class AppLimitEditorViewModel(
    private val packageName: String,
    private val policy: PackageUsagePolicy?,
    private val repository: SupervisionAppLimitsRepository,
) : ViewModel() {
    private val _appItem = MutableStateFlow<AppItemData?>(null)
    val appItem: StateFlow<AppItemData?> = _appItem.asStateFlow()

    var updatedPolicy: PackageUsagePolicy? = null
    var canBeDisabled: Boolean = true

    init {
        viewModelScope.launch {
            canBeDisabled = repository.canBeDisabled(packageName)
            _appItem.value = repository.getAppData(packageName, policy)
        }
    }

    fun updateBlockingPolicy(isBlocked: Boolean) {
        val originalAppItem = appItem.value ?: return
        val originalPolicy = originalAppItem.policy
        val originalPolicyType = originalPolicy?.getType() ?: PackageUsagePolicy.TYPE_ALLOWED
        val updatedPolicyType =
            if (isBlocked) PackageUsagePolicy.TYPE_BLOCKED else PackageUsagePolicy.TYPE_ALLOWED

        if (originalPolicyType == updatedPolicyType) {
            updatedPolicy = null
        } else {
            val builder = PackageUsagePolicy.Builder(originalAppItem.packageName, updatedPolicyType)
            if (originalPolicy != null) {
                builder.setVersion(originalPolicy.version)
            }
            updatedPolicy = builder.build()
        }
    }

    /** Saves a policy to the repository and refreshes the policies in the list. */
    fun savePolicy(policy: PackageUsagePolicy) {
        viewModelScope.launch {
            repository.setPolicy(policy)
            // Refresh the policy with the latest version.
            val policies = repository.getPolicies()
            val policy = policies.firstOrNull { it.getPackageName() == packageName }
            _appItem.value = _appItem.value?.copy(policy = policy)
        }
    }

    class Factory(
        private val packageName: String,
        private val policy: PackageUsagePolicy?,
        private val repository: SupervisionAppLimitsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AppLimitEditorViewModel::class.java)) {
                return AppLimitEditorViewModel(packageName, policy, repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
