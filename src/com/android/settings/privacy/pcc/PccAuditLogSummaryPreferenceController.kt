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

package com.android.settings.privacy.pcc

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController

class PccAuditLogSummaryPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key), DefaultLifecycleObserver {
    private var preference: Preference? = null
    private var viewModel: PccDashboardViewModel? = null

    private val viewObserver = Observer<Any?> { updatePreference() }

    /** Initializes the controller with the shared ViewModel. */
    fun init(viewModel: PccDashboardViewModel?) {
        this.viewModel = viewModel
    }

    override fun onStart(owner: LifecycleOwner) {
        viewModel?.auditModeStatusLiveData?.observe(owner, viewObserver)
        viewModel?.auditLogMetadataLiveData?.observe(owner, viewObserver)
    }

    private fun updatePreference() {
        preference?.let { updateState(it) }
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
    }

    override fun updateState(preference: Preference) {
        val vm = viewModel ?: return
        preference.isVisible = vm.isLoggingEnabled && vm.hasLogs()
    }

    companion object {
        private const val TAG = "PccAuditLogSummaryPrefCtrl"
    }
}
