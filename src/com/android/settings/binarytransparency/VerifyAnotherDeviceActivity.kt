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
import android.util.Log
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.SetupWizardUtils
import com.google.android.setupdesign.util.ThemeHelper

/** Activity for verifying the device with another device. */
class VerifyAnotherDeviceActivity : FragmentActivity() {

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
            val fragment = VerifyAnotherDeviceStep1Fragment()
            supportFragmentManager
                .beginTransaction()
                .replace(android.R.id.content, fragment)
                .commit()
        }
    }

    fun showStep(step: Int) {
        val fragment =
            when (step) {
                PRE_REQS -> VerifyAnotherDeviceStep1Fragment()
                SHOW_WEB_ADDRESS -> VerifyAnotherDeviceStep2Fragment()
                SCAN_QR_CODE -> VerifyAnotherDeviceStep3Fragment()
                PROCESSING -> VerifyAnotherDeviceStep4Fragment()
                RESULT -> VerifyAnotherDeviceStep5Fragment()
                else -> {
                    Log.e(TAG, "Unknown step: $step")
                    finish()
                    return
                }
            }
        supportFragmentManager
            .beginTransaction()
            .replace(android.R.id.content, fragment)
            .addToBackStack(null)
            .commit()
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceActivity"
        const val PRE_REQS = 1
        const val SHOW_WEB_ADDRESS = 2
        const val SCAN_QR_CODE = 3
        const val PROCESSING = 4
        const val RESULT = 5

        // TODO(b/480983004) - Update the URL to the prod URL once it is available.
        const val WEB_APP_URL = "https://abt-webapp-186767687372.us-west1.run.app"
    }
}
