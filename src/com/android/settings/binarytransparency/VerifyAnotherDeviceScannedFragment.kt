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
import androidx.fragment.app.Fragment
import com.android.settings.R
import com.android.settings.binarytransparency.VerifyAnotherDeviceActivity.Step
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.template.HeaderMixin

/** Fragment launched after scanning a QR code using camera. */
class VerifyAnotherDeviceScannedFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.verify_another_device_scanned_step, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val glifLayout = view.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        val headerMixin = glifLayout.getMixin(HeaderMixin::class.java)
        headerMixin?.textView?.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE

        val mixin = glifLayout.getMixin(FooterBarMixin::class.java)

        mixin.secondaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.cancel)
                .setListener { activity?.finish() }
                .setButtonType(FooterButton.ButtonType.CANCEL)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Secondary)
                .build()

        mixin.primaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.abt_verify_scanned_fragment_primary_button_text)
                .setListener {
                    (activity as? VerifyAnotherDeviceActivity)?.showStep(Step.PROCESSING)
                }
                .setButtonType(FooterButton.ButtonType.NEXT)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Primary)
                .build()
    }
}
