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
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** ViewModel for managing the state of the app limit editor screen. */
class AppLimitEditorViewModel(
    private val packageName: String,
    private val policy: PackageUsagePolicy?,
    private val repository: SupervisionAppLimitsRepository,
) : ViewModel() {
    private val _appItem = MutableStateFlow<AppItemData?>(null)
    val appItem: StateFlow<AppItemData?> = _appItem.asStateFlow()

    private val _isAppAllowed =
        MutableStateFlow(policy == null || policy.getType() != PackageUsagePolicy.TYPE_BLOCKED)
    val isAppAllowed: StateFlow<Boolean> = _isAppAllowed.asStateFlow()

    private val _isTimeLimitEnabled =
        MutableStateFlow(policy?.getType() == PackageUsagePolicy.TYPE_TIME_LIMIT)
    val isTimeLimitEnabled: StateFlow<Boolean> = _isTimeLimitEnabled.asStateFlow()

    private val _timeLimit = MutableStateFlow(policy?.getTimeLimit() ?: Duration.ofMinutes(15))
    val timeLimit: StateFlow<Duration> = _timeLimit.asStateFlow()

    private val _isTimePickerVisible = MutableStateFlow(false)
    val isTimePickerVisible: StateFlow<Boolean> = _isTimePickerVisible.asStateFlow()

    // Derived State Flow representing the pending policy (null if no change from original)
    val updatedPolicyFlow: StateFlow<PackageUsagePolicy?> =
        combine(_isAppAllowed, _isTimeLimitEnabled, _timeLimit, appItem) {
                allowed,
                limitEnabled,
                limit,
                item ->
                if (item == null) {
                    null // No changes possible if data is still loading
                } else {
                    val currentPolicy = constructPolicy(allowed, limitEnabled, limit, item.policy)
                    val originalPolicy = item.policy
                    if (isPolicyIdentical(currentPolicy, originalPolicy)) null else currentPolicy
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val updatedPolicy: PackageUsagePolicy?
        get() = updatedPolicyFlow.value

    var canBeDisabled: Boolean = true

    init {
        viewModelScope.launch {
            canBeDisabled = repository.canBeDisabled(packageName)
            _appItem.value = repository.getAppData(packageName, policy)
        }
    }

    fun updateBlockingPolicy(isBlocked: Boolean) {
        _isAppAllowed.value = !isBlocked
    }

    fun updateLimitPolicy(limitType: Int, timeLimit: Duration? = null) {
        if (limitType == PackageUsagePolicy.TYPE_TIME_LIMIT) {
            _isTimeLimitEnabled.value = true
            _isTimePickerVisible.value = true
            if (timeLimit != null) {
                _timeLimit.value = timeLimit
            }
        } else if (limitType == PackageUsagePolicy.TYPE_ALLOWED) {
            _isTimeLimitEnabled.value = false
            _isTimePickerVisible.value = false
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

    private fun constructPolicy(
        allowed: Boolean,
        limitEnabled: Boolean,
        limit: Duration,
        originalPolicy: PackageUsagePolicy?,
    ): PackageUsagePolicy {
        val type =
            if (!allowed) {
                PackageUsagePolicy.TYPE_BLOCKED
            } else if (limitEnabled) {
                PackageUsagePolicy.TYPE_TIME_LIMIT
            } else {
                PackageUsagePolicy.TYPE_ALLOWED
            }
        val builder = PackageUsagePolicy.Builder(packageName, type)
        if (originalPolicy != null) {
            builder.setVersion(originalPolicy.version)
        }
        if (type == PackageUsagePolicy.TYPE_TIME_LIMIT) {
            builder.setTimeLimit(limit)
        }
        return builder.build()
    }

    private fun isPolicyIdentical(
        currentPolicy: PackageUsagePolicy,
        originalPolicy: PackageUsagePolicy?,
    ): Boolean {
        if (originalPolicy == null) {
            // If original was null (default Allowed), then currentPolicy is identical if it is TYPE_ALLOWED
            return currentPolicy.getType() == PackageUsagePolicy.TYPE_ALLOWED
        }
        if (currentPolicy.getType() != originalPolicy.getType()) return false
        if (currentPolicy.getType() == PackageUsagePolicy.TYPE_TIME_LIMIT) {
            return currentPolicy.getTimeLimit() == originalPolicy.getTimeLimit()
        }
        return true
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
