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
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.android.settings.R
import com.android.settings.binarytransparency.VerifyAnotherDeviceActivity.FailureReason
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout

/** Fragment for failure of verifying the device with another device. */
class VerifyAnotherDeviceFailureFragment : Fragment() {

    private val failureReason: FailureReason by lazy {
        arguments?.getSerializable(KEY_FAILURE_REASON, FailureReason::class.java)
            ?: FailureReason.NETWORK_ERROR
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.verify_another_device_failure, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val glifLayout = view.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        glifLayout.setHeaderText(failureReason.title)
        glifLayout.setDescriptionText(failureReason.description)
        val icon = activity?.getDrawable(R.drawable.ic_error_red)
        if (icon != null) {
            icon.setTint(
                requireContext().getColor(com.android.internal.R.color.materialColorPrimary)
            )
            glifLayout.setIcon(icon)
        }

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
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceFailureFragment"
        private const val KEY_FAILURE_REASON = "failure_reason"

        fun newInstance(failureReason: FailureReason): VerifyAnotherDeviceFailureFragment {
            return VerifyAnotherDeviceFailureFragment().apply {
                arguments = Bundle().apply { putSerializable(KEY_FAILURE_REASON, failureReason) }
            }
        }
    }
}
