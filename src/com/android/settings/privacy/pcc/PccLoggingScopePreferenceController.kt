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

import android.app.privatecompute.PccSandboxManager
import android.content.Context
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.SelectorWithWidgetPreference

class PccLoggingScopePreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key), androidx.lifecycle.DefaultLifecycleObserver {
    private var preference: Preference? = null
    private var limitedPref: SelectorWithWidgetPreference? = null
    private var detailedPref: SelectorWithWidgetPreference? = null
    private var viewModel: PccDashboardViewModel? = null

    private val statusObserver = Observer<Int> { preference?.let { updateState(it) } }

    /** Initializes the controller with the shared ViewModel. */
    fun init(viewModel: PccDashboardViewModel?) {
        this.viewModel = viewModel
    }

    override fun onStart(owner: LifecycleOwner) {
        viewModel?.auditModeStatusLiveData?.observe(owner, statusObserver)
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
        limitedPref = screen.findPreference(PREF_KEY_SCOPE_LIMITED)
        detailedPref = screen.findPreference(PREF_KEY_SCOPE_DETAILED)
    }

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key == PREF_KEY_SCOPE_LIMITED) {
            if (limitedPref?.isChecked == true) {
                return true
            }
            viewModel?.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
            return true
        }
        if (preference.key == PREF_KEY_SCOPE_DETAILED) {
            if (detailedPref?.isChecked == true) {
                return true
            }
            viewModel?.setAuditModeStatus(PccSandboxManager.STATUS_ALL)
            return true
        }
        return false
    }

    companion object {
        private const val TAG = "PccLoggingScopePrefCtrl"
        const val PREF_KEY_SCOPE_LIMITED = "pcc_audit_log_scope_limited"
        const val PREF_KEY_SCOPE_DETAILED = "pcc_audit_log_scope_detailed"
    }

    override fun updateState(preference: Preference) {
        val vm = viewModel ?: return
        val enabled = vm.isLoggingEnabled
        val scope = vm.auditModeStatus
        preference.isVisible = enabled
        if (enabled && preference is PreferenceCategory) {
            val limited = limitedPref
            val detailed = detailedPref
            if (limited != null && detailed != null) {
                limited.isEnabled = true
                detailed.isEnabled = true
                limited.isChecked = scope == PccSandboxManager.STATUS_LIMITED
                detailed.isChecked = scope == PccSandboxManager.STATUS_ALL
            }
        }
    }
}
