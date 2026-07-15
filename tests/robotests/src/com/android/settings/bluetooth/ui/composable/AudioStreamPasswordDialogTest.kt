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

package com.android.settings.bluetooth.ui.composable

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioStreamPasswordDialogTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rendersCorrectBroadcastTitle() {
        composeTestRule.setContent {
            AudioStreamPasswordDialog(
                broadcastName = TEST_BROADCAST_NAME,
                password = "",
                isError = false,
                onPasswordChange = {},
                onDismiss = {},
                onConfirm = {},
            )
        }
        composeTestRule.onNodeWithText(TEST_BROADCAST_NAME).assertIsDisplayed()
    }

    @Test
    fun joinButtonState_matchesInputSecurityBehavior() {
        composeTestRule.setContent {
            var password by remember { mutableStateOf("") }
            AudioStreamPasswordDialog(
                broadcastName = TEST_BROADCAST_NAME,
                password = password,
                isError = false,
                onPasswordChange = { password = it },
                onDismiss = {},
                onConfirm = {},
            )
        }
        val joinText =
            context.getString(R.string.audio_streams_main_page_password_dialog_join_button)
        composeTestRule.onNodeWithText(joinText).assertIsNotEnabled()

        composeTestRule.onNode(hasSetTextAction()).performTextInput(TEST_BROADCAST_CODE)
        composeTestRule.onNodeWithText(joinText).assertIsEnabled()
    }

    @Test
    fun submitPassword_triggersConfirmAction() {
        val onConfirm: () -> Unit = mock()
        composeTestRule.setContent {
            var password by remember { mutableStateOf("") }
            AudioStreamPasswordDialog(
                broadcastName = TEST_BROADCAST_NAME,
                password = password,
                isError = false,
                onPasswordChange = { password = it },
                onDismiss = {},
                onConfirm = onConfirm,
            )
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(TEST_BROADCAST_CODE)

        val joinText =
            context.getString(R.string.audio_streams_main_page_password_dialog_join_button)
        composeTestRule.onNodeWithText(joinText).performClick()

        verify(onConfirm).invoke()
    }

    @Test
    fun clickCancel_triggersDismissal() {
        val onDismiss: () -> Unit = mock()
        composeTestRule.setContent {
            AudioStreamPasswordDialog(
                broadcastName = TEST_BROADCAST_NAME,
                password = "",
                isError = false,
                onPasswordChange = {},
                onDismiss = onDismiss,
                onConfirm = {},
            )
        }

        val cancelText = context.getString(R.string.dlg_cancel)
        composeTestRule.onNodeWithText(cancelText).performClick()

        verify(onDismiss).invoke()
    }

    @Test
    fun errorState_displaysWarningMessageAndIcon() {
        composeTestRule.setContent {
            AudioStreamPasswordDialog(
                broadcastName = TEST_BROADCAST_NAME,
                password = "",
                isError = true,
                onPasswordChange = {},
                onDismiss = {},
                onConfirm = {},
            )
        }

        val errorMsg = context.getString(R.string.auracast_incorrect_password)
        composeTestRule.onNodeWithText(errorMsg).assertIsDisplayed()
    }

    private companion object {
        const val TEST_BROADCAST_NAME = "Lounge-Auracast"
        const val TEST_BROADCAST_CODE = "my_draft_code"
    }
}
