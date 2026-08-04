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

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.android.settings.R
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.template.HeaderMixin
import com.google.android.setupdesign.view.BulletPointView

/** Fragment for step 5 of verifying the device with another device. */
class VerifyAnotherDeviceStep5Fragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.verify_another_device_step5, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val glifLayout = view.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        val headerMixin = glifLayout.getMixin(HeaderMixin::class.java)
        headerMixin?.textView?.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE

        val mixin = glifLayout.getMixin(FooterBarMixin::class.java)

        mixin.primaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.done)
                .setListener {
                    activity?.setResult(Activity.RESULT_OK)
                    activity?.finish()
                }
                .setButtonType(FooterButton.ButtonType.DONE)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Primary)
                .build()

        // Populate fields with real values if needed
        val buildInfo = (activity as? VerifyAnotherDeviceActivity)?.buildInformation
        if (buildInfo != null && buildInfo.isNotEmpty()) {
            view.findViewById<BulletPointView>(R.id.device_model_value)?.summary =
                buildInfo[AttestationUtils.AttestedBuildInformation.MODEL_KEY]
            view.findViewById<BulletPointView>(R.id.boot_hash_value)?.summary =
                buildInfo[AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY]
            view.findViewById<BulletPointView>(R.id.imei_value)?.summary =
                AccessibilityUtils.getAccessibleImeiSummary(
                    requireContext(),
                    buildInfo[AttestationUtils.AttestedBuildInformation.IMEI_KEY] +
                        "\n" +
                        buildInfo[AttestationUtils.AttestedBuildInformation.IMEI_2_KEY],
                )
        } else {
            view.findViewById<BulletPointView>(R.id.device_model_value)?.summary = Build.MODEL
        }
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceStep5Fragment"
    }
}
