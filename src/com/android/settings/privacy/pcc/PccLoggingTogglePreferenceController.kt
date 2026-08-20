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
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

class PccLoggingTogglePreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key), DefaultLifecycleObserver {
    private var preference: Preference? = null
    private var viewModel: PccDashboardViewModel? = null
    private var fragment: Fragment? = null

    private val statusObserver = Observer<Int> { preference?.let { updateState(it) } }

    /** Initializes the controller with the shared ViewModel and fragment. */
    fun init(viewModel: PccDashboardViewModel?, fragment: Fragment?) {
        this.viewModel = viewModel
        this.fragment = fragment
    }

    override fun onStart(owner: LifecycleOwner) {
        viewModel?.auditModeStatusLiveData?.observeForever(statusObserver)
    }

    override fun onStop(owner: LifecycleOwner) {
        viewModel?.auditModeStatusLiveData?.removeObserver(statusObserver)
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun isChecked(): Boolean = viewModel?.isLoggingEnabled ?: false

    override fun setChecked(isChecked: Boolean): Boolean {
        if (!isChecked) {
            // Keep visually checked until user confirms.
            preference?.let { updateState(it) }
            val fm =
                fragment?.childFragmentManager
                    ?: (mContext as? FragmentActivity)?.supportFragmentManager
            fm?.let { fragmentManager ->
                fragmentManager.executePendingTransactions()
                if (fragmentManager.findFragmentByTag(PccConfirmDialogFragment.TAG) == null) {
                    val dialog =
                        PccConfirmDialogFragment.newInstance(
                            titleId = R.string.pcc_audit_log_disable_confirm_title,
                            messageId = R.string.pcc_audit_log_disable_confirm_message,
                            positiveButtonId = R.string.pcc_audit_log_disable_confirm_positive,
                            requestKey = CONFIRM_DISABLE_LOGGING_REQUEST_KEY,
                        )
                    dialog.show(fragmentManager, PccConfirmDialogFragment.TAG)
                }
            }
            return false
        }
        viewModel?.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
        return true
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
    }

    override fun getSliceHighlightMenuRes(): Int = 0

    companion object {
        private const val TAG = "PccLoggingTogglePrefCtrl"
        const val CONFIRM_DISABLE_LOGGING_REQUEST_KEY = "pcc_confirm_disable_logging_request"
    }
}
