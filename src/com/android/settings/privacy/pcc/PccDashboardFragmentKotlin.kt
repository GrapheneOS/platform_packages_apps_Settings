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

import android.app.KeyguardManager
import android.app.privatecompute.PccSandboxManager
import android.app.settings.SettingsEnums
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.text.TextUtils
import android.view.View
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModelProvider
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.flags.Flags
import com.android.settings.privacy.pcc.PccLoggingTogglePreferenceController.Companion.CONFIRM_DISABLE_LOGGING_REQUEST_KEY
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

/**
 * Fragment for displaying controls for PCC (Private Compute Core) audit logs backed by
 * PccDashboardViewModel using PreferenceControllers.
 */
@SearchIndexable
class PccDashboardFragmentKotlin :
    DashboardFragment(), PccConfirmDialogFragment.PccConfirmationListener {

    @VisibleForTesting @JvmField var viewModelFactory: ViewModelProvider.Factory? = null

    private var dashboardViewModel: PccDashboardViewModel? = null
    private var cancellationSignal: CancellationSignal? = null
    private var isAuthed = false

    override fun getMetricsCategory(): Int = SettingsEnums.PCC_AUDIT_LOG_VIEWER

    override fun getPreferenceScreenResId(): Int = R.xml.pcc_audit_log_dashboard_kotlin

    override fun getLogTag(): String = TAG

    override fun onAttach(context: Context) {
        super.onAttach(context)

        if (viewModelFactory == null) {
            val wrapper = PccSandboxManagerWrapper(context)
            viewModelFactory =
                PccDashboardViewModelKotlinImpl.Factory(requireActivity().application, wrapper)
        }
        dashboardViewModel =
            ViewModelProvider(this, viewModelFactory!!)
                .get(PccDashboardViewModelKotlinImpl::class.java)

        use(PccLoggingTogglePreferenceController::class.java).init(dashboardViewModel, this)
        use(PccLoggingScopePreferenceController::class.java).init(dashboardViewModel)
        use(PccAuditLogDownloadPreferenceController::class.java).init(dashboardViewModel)
        use(PccAuditLogSummaryPreferenceController::class.java).init(dashboardViewModel)
        use(PccNoLogsPreferenceController::class.java).init(dashboardViewModel)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (!isAuthed) {
            view.visibility = View.INVISIBLE
        }
    }

    override fun onStart() {
        super.onStart()
        requireActivity().setTitle(R.string.pcc_audit_log_dashboard_title)

        val context = requireContext()
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        val isDeviceSecure = keyguardManager?.isDeviceSecure(context.userId) ?: false

        if (!isDeviceSecure) {
            Toast.makeText(context, R.string.pcc_passcode_required_msg, Toast.LENGTH_LONG).show()
            activity?.finish()
            return
        }

        if (!isAuthed) {
            view?.visibility = View.INVISIBLE
            cancellationSignal?.cancel()
            cancellationSignal = CancellationSignal()
            val biometricPrompt =
                BiometricPrompt.Builder(context)
                    .setTitle(getString(R.string.pcc_audit_log_dashboard_title))
                    .setSubtitle(getString(R.string.pcc_passcode_verification_subtitle))
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()

            biometricPrompt.authenticate(
                cancellationSignal!!,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        super.onAuthenticationSucceeded(result)
                        isAuthed = true
                        view?.visibility = View.VISIBLE
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            activity?.finish()
                        }
                    }
                },
            )
        } else {
            view?.visibility = View.VISIBLE
        }
    }

    override fun onStop() {
        super.onStop()
        cancellationSignal?.cancel()
        cancellationSignal = null
        if (activity?.isChangingConfigurations != true) {
            isAuthed = false
            view?.visibility = View.INVISIBLE
        }
    }

    override fun onCreate(icicle: Bundle?) {
        super.onCreate(icicle)
        if (icicle != null) {
            isAuthed = icicle.getBoolean(KEY_IS_AUTHED, false)
        }
        observeStatusMessages()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_IS_AUTHED, isAuthed)
    }

    private fun observeStatusMessages() {
        dashboardViewModel?.statusMessageLiveData?.observe(this) { message ->
            if (!TextUtils.isEmpty(message)) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                dashboardViewModel?.clearStatusMessage()
            }
        }
    }

    override fun onConfirm(requestKey: String) {
        if (requestKey == CONFIRM_DISABLE_LOGGING_REQUEST_KEY) {
            dashboardViewModel?.setAuditModeStatus(PccSandboxManager.STATUS_OFF)
        }
    }

    companion object {
        private const val TAG = "PccDashboardFragment"
        private const val KEY_IS_AUTHED = "is_authed"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.pcc_audit_log_dashboard_kotlin) {
                override fun isPageSearchEnabled(context: Context): Boolean {
                    return Flags.pccKotlinMigrationEnabled() &&
                        Flags.privacyDashboardPccAuditLogsEnabled() &&
                        android.app.privatecompute.flags.Flags.enablePccAuditabilityUpdates()
                }
            }
    }
}
