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

import android.app.Dialog
import android.app.settings.SettingsEnums
import android.content.DialogInterface
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import com.android.settings.core.instrumentation.InstrumentedDialogFragment

/** Reusable dialog fragment shown to confirm user actions in PCC dashboard. */
class PccConfirmDialogFragment : InstrumentedDialogFragment(), DialogInterface.OnClickListener {

    override fun getMetricsCategory(): Int = SettingsEnums.PCC_CONFIRM_DIALOG

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val titleId = arguments?.getInt(KEY_TITLE_ID, 0) ?: 0
        val messageId = arguments?.getInt(KEY_MESSAGE_ID, 0) ?: 0
        val positiveButtonId =
            arguments?.getInt(KEY_POSITIVE_BUTTON_ID, android.R.string.ok) ?: android.R.string.ok
        val negativeButtonId =
            arguments?.getInt(KEY_NEGATIVE_BUTTON_ID, android.R.string.cancel)
                ?: android.R.string.cancel

        val builder = AlertDialog.Builder(requireContext())
        if (titleId != 0) {
            builder.setTitle(titleId)
        }
        if (messageId != 0) {
            builder.setMessage(messageId)
        }
        if (positiveButtonId != 0) {
            builder.setPositiveButton(positiveButtonId, this)
        }
        builder.setNegativeButton(negativeButtonId, this)
        return builder.create()
    }

    override fun onClick(dialog: DialogInterface?, which: Int) {
        if (which == DialogInterface.BUTTON_POSITIVE) {
            getListener()?.onConfirm(requestKey)
        } else if (which == DialogInterface.BUTTON_NEGATIVE) {
            getListener()?.onCancel(requestKey)
        }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        getListener()?.onCancel(requestKey)
    }

    private val requestKey: String
        get() = arguments?.getString(KEY_REQUEST_KEY) ?: DEFAULT_REQUEST_KEY

    private fun getListener(): PccConfirmationListener? {
        return (parentFragment as? PccConfirmationListener)
            ?: (activity as? PccConfirmationListener)
    }

    /** Listener interface for receiving confirmation dialog results. */
    interface PccConfirmationListener {
        fun onConfirm(requestKey: String)

        fun onCancel(requestKey: String) {}
    }

    companion object {
        const val TAG = "PccConfirmDialog"
        const val DEFAULT_REQUEST_KEY = "pcc_confirm_dialog_request"
        const val RESULT_KEY = "pcc_confirm_dialog_result"

        internal const val KEY_TITLE_ID = "title_id"
        internal const val KEY_MESSAGE_ID = "message_id"
        internal const val KEY_POSITIVE_BUTTON_ID = "positive_button_id"
        internal const val KEY_NEGATIVE_BUTTON_ID = "negative_button_id"
        internal const val KEY_REQUEST_KEY = "request_key"

        /** Creates a new instance of [PccConfirmDialogFragment]. */
        fun newInstance(
            titleId: Int,
            messageId: Int,
            positiveButtonId: Int,
            negativeButtonId: Int = android.R.string.cancel,
            requestKey: String = DEFAULT_REQUEST_KEY,
        ): PccConfirmDialogFragment =
            PccConfirmDialogFragment().apply {
                arguments =
                    Bundle().apply {
                        putInt(KEY_TITLE_ID, titleId)
                        putInt(KEY_MESSAGE_ID, messageId)
                        putInt(KEY_POSITIVE_BUTTON_ID, positiveButtonId)
                        putInt(KEY_NEGATIVE_BUTTON_ID, negativeButtonId)
                        putString(KEY_REQUEST_KEY, requestKey)
                    }
            }
    }
}
