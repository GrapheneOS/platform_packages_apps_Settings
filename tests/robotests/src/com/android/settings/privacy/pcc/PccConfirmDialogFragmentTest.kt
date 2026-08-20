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

import android.content.DialogInterface
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAlertDialogCompat::class])
class PccConfirmDialogFragmentTest {

    class TestActivity : FragmentActivity(), PccConfirmDialogFragment.PccConfirmationListener {
        var confirmedKey: String? = null
        var cancelledKey: String? = null

        override fun onConfirm(requestKey: String) {
            confirmedKey = requestKey
        }

        override fun onCancel(requestKey: String) {
            cancelledKey = requestKey
        }
    }

    private lateinit var activity: TestActivity
    private lateinit var fragment: PccConfirmDialogFragment

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        activity = Robolectric.buildActivity(TestActivity::class.java).setup().get()
        ShadowAlertDialogCompat.reset()

        fragment =
            PccConfirmDialogFragment.newInstance(
                titleId = R.string.pcc_audit_log_detailed_confirm_title,
                messageId = R.string.pcc_audit_log_detailed_confirm_message,
                positiveButtonId = R.string.pcc_audit_log_detailed_confirm_positive,
                negativeButtonId = android.R.string.cancel,
                requestKey = TEST_REQUEST_KEY,
            )
    }

    @Test
    fun dialog_showsCorrectTitleAndMessage() {
        fragment.show(activity.supportFragmentManager, PccConfirmDialogFragment.TAG)
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()

        val shadowDialog = ShadowAlertDialogCompat.shadowOf(dialog)
        assertThat(shadowDialog.title)
            .isEqualTo(activity.getString(R.string.pcc_audit_log_detailed_confirm_title))
        assertThat(shadowDialog.message)
            .isEqualTo(activity.getString(R.string.pcc_audit_log_detailed_confirm_message))
    }

    @Test
    fun positiveButtonClick_sendsPositiveResult() {
        fragment.show(activity.supportFragmentManager, PccConfirmDialogFragment.TAG)
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        dialog?.getButton(DialogInterface.BUTTON_POSITIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        assertThat(activity.confirmedKey).isEqualTo(TEST_REQUEST_KEY)
    }

    @Test
    fun negativeButtonClick_sendsNegativeResult() {
        fragment.show(activity.supportFragmentManager, PccConfirmDialogFragment.TAG)
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        dialog?.getButton(DialogInterface.BUTTON_NEGATIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        assertThat(activity.cancelledKey).isEqualTo(TEST_REQUEST_KEY)
    }

    @Test
    fun dialogCancel_sendsNegativeResult() {
        fragment.show(activity.supportFragmentManager, PccConfirmDialogFragment.TAG)
        ShadowLooper.idleMainLooper()

        fragment.onCancel(fragment.dialog!!)
        ShadowLooper.idleMainLooper()

        assertThat(activity.cancelledKey).isEqualTo(TEST_REQUEST_KEY)
    }

    @Test
    fun dialogCancelViaDialogObject_sendsNegativeResult() {
        fragment.show(activity.supportFragmentManager, PccConfirmDialogFragment.TAG)
        ShadowLooper.idleMainLooper()

        fragment.dialog?.cancel()
        ShadowLooper.idleMainLooper()

        assertThat(activity.cancelledKey).isEqualTo(TEST_REQUEST_KEY)
    }

    @Test
    fun newInstance_setsArgumentsCorrectly() {
        val titleId = 123
        val messageId = 456
        val positiveButtonId = 789
        val negativeButtonId = 101
        val requestKey = "custom_request_key"

        val dialogFragment =
            PccConfirmDialogFragment.newInstance(
                titleId = titleId,
                messageId = messageId,
                positiveButtonId = positiveButtonId,
                negativeButtonId = negativeButtonId,
                requestKey = requestKey,
            )

        val args = dialogFragment.arguments
        assertThat(args).isNotNull()
        assertThat(args!!.getInt(PccConfirmDialogFragment.KEY_TITLE_ID)).isEqualTo(titleId)
        assertThat(args.getInt(PccConfirmDialogFragment.KEY_MESSAGE_ID)).isEqualTo(messageId)
        assertThat(args.getInt(PccConfirmDialogFragment.KEY_POSITIVE_BUTTON_ID))
            .isEqualTo(positiveButtonId)
        assertThat(args.getInt(PccConfirmDialogFragment.KEY_NEGATIVE_BUTTON_ID))
            .isEqualTo(negativeButtonId)
        assertThat(args.getString(PccConfirmDialogFragment.KEY_REQUEST_KEY)).isEqualTo(requestKey)
    }

    companion object {
        private const val TEST_REQUEST_KEY = "test_request_key"
    }
}
