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

package com.android.settings.binarytransparency

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.SetupWizardUtils
import com.google.android.setupdesign.util.ThemeHelper

/** Activity for verifying the device with another device. */
class VerifyAnotherDeviceActivity : FragmentActivity() {

    enum class FailureReason(val title: Int, val description: Int) {
        NETWORK_ERROR(
            R.string.abt_error_dialog_network_error_title,
            R.string.abt_error_dialog_network_error,
        ),
        DEVICE_ERROR(
            R.string.abt_error_dialog_device_failure_title,
            R.string.abt_error_dialog_device_failure,
        ),
    }

    enum class Step {
        PRE_REQS,
        SHOW_WEB_ADDRESS,
        SCAN_QR_CODE,
        PROCESSING,
        RESULT,
        NETWORK_FAILURE,
        DEVICE_FAILURE,
    }

    var scannedInformation: String = ""
    var buildInformation: Map<AttestationUtils.AttestedBuildInformation, String?> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (ThemeHelper.shouldApplyGlifExpressiveStyle(applicationContext)) {
            ThemeHelper.trySetSuwTheme(this)
        } else {
            setTheme(SetupWizardUtils.getTheme(this, getIntent()))
        }
        ThemeHelper.trySetDynamicColor(this)
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            val fragment = createFragment(Step.PRE_REQS)
            supportFragmentManager
                .beginTransaction()
                .replace(android.R.id.content, fragment)
                .commit()
        }
    }

    fun showStep(step: Step) {
        supportFragmentManager
            .beginTransaction()
            .replace(android.R.id.content, createFragment(step))
            .addToBackStack(null)
            .commit()
    }

    fun createFragment(step: Step): Fragment {
        return when (step) {
            Step.PRE_REQS -> VerifyAnotherDeviceStep1Fragment()
            Step.SHOW_WEB_ADDRESS -> VerifyAnotherDeviceStep2Fragment()
            Step.SCAN_QR_CODE -> VerifyAnotherDeviceStep3Fragment()
            Step.PROCESSING -> VerifyAnotherDeviceStep4Fragment()
            Step.RESULT -> VerifyAnotherDeviceStep5Fragment()
            Step.NETWORK_FAILURE -> VerifyAnotherDeviceFailureFragment(FailureReason.NETWORK_ERROR)
            Step.DEVICE_FAILURE -> VerifyAnotherDeviceFailureFragment(FailureReason.DEVICE_ERROR)
        }
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceActivity"

        // TODO(b/480983004) - Update the URL to the prod URL once it is available.
        const val WEB_APP_URL = "https://abt-webapp-186767687372.us-west1.run.app"
    }
}
