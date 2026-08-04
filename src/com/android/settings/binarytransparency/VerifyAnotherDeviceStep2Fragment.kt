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
import android.text.Layout
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.android.settings.R
import com.android.settings.binarytransparency.VerifyAnotherDeviceActivity.Step
import com.android.settingslib.qrcode.QrCodeGenerator
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.template.HeaderMixin

/** Fragment for step 2 of verifying the device with another device. */
class VerifyAnotherDeviceStep2Fragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.verify_another_device_step2, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val abtQrCode = view.findViewById<ImageView>(R.id.abt_qr_code)
        abtQrCode.setImageBitmap(
            QrCodeGenerator.encodeQrCode(VerifyAnotherDeviceActivity.WEB_APP_URL, QR_SIZE, false)
        )

        val abtQrCodeUrl = view.findViewById<TextView>(R.id.abt_qr_code_url)
        abtQrCodeUrl.text = VerifyAnotherDeviceActivity.WEB_APP_URL

        val glifLayout = view.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        val headerMixin = glifLayout.getMixin(HeaderMixin::class.java)
        headerMixin?.textView?.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE

        val mixin = glifLayout.getMixin(FooterBarMixin::class.java)

        mixin.secondaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.wizard_back)
                .setListener { parentFragmentManager.popBackStack() }
                .setButtonType(FooterButton.ButtonType.CANCEL)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Secondary)
                .build()

        mixin.primaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.storage_wizard_slow_v2_continue)
                .setListener {
                    (activity as? VerifyAnotherDeviceActivity)?.showStep(Step.SCAN_QR_CODE)
                }
                .setButtonType(FooterButton.ButtonType.NEXT)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Primary)
                .build()
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceStep2Fragment"
        private const val QR_SIZE = 512
    }
}
