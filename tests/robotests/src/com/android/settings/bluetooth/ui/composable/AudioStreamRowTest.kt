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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioStreamRowTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rendersStreamHeaderAndSubtitles() {
        val broadcastNameText = TEST_BROADCAST_NAME
        val announcementText = context.getString(R.string.auracast_metadata_announcement)

        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = broadcastNameText,
                audioContextType = announcementText,
                isEncrypted = false,
                isStreamSynced = false,
                onRowClick = {},
                onGearClick = {},
            )
        }
        // Verify broadcast name is shown
        composeTestRule.onNodeWithText(broadcastNameText).assertIsDisplayed()
        // Verify announcement text is shown
        composeTestRule.onNodeWithText(announcementText).assertIsDisplayed()
    }

    @Test
    fun encryptedUnsyncState_displaysLockIcon() {
        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = TEST_BROADCAST_NAME,
                audioContextType = "",
                isEncrypted = true,
                isStreamSynced = false,
                onRowClick = {},
                onGearClick = {},
            )
        }
        // displays lock icon
        val lockDesc = context.getString(R.string.encrypted_summary)
        composeTestRule.onNodeWithContentDescription(lockDesc).assertIsDisplayed()

        // hides gear icon
        val gearDesc = context.getString(R.string.go_to_settings)
        composeTestRule.onNodeWithContentDescription(gearDesc).assertDoesNotExist()
    }

    @Test
    fun encryptedSyncedState_displaysSettingsGearAndHidesLockIcon() {
        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = TEST_BROADCAST_NAME,
                audioContextType = "",
                isEncrypted = true,
                isStreamSynced = true,
                onRowClick = {},
                onGearClick = {},
            )
        }
        // hides lock icon
        val lockDesc = context.getString(R.string.encrypted_summary)
        composeTestRule.onNodeWithContentDescription(lockDesc).assertDoesNotExist()

        // displays settings gear icon
        val gearDesc = context.getString(R.string.go_to_settings)
        composeTestRule.onNodeWithContentDescription(gearDesc).assertIsDisplayed()
    }

    @Test
    fun unencryptedState_displaysSettingsGear() {
        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = TEST_BROADCAST_NAME,
                audioContextType = "",
                isEncrypted = false,
                isStreamSynced = false,
                onRowClick = {},
                onGearClick = {},
            )
        }
        // displays settings gear icon
        val gearDesc = context.getString(R.string.go_to_settings)
        composeTestRule.onNodeWithContentDescription(gearDesc).assertIsDisplayed()
    }

    @Test
    fun clickGear_triggersDetailSettingsPage() {
        val onGearClick: () -> Unit = mock()
        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = TEST_BROADCAST_NAME,
                audioContextType = "",
                isEncrypted = false,
                isStreamSynced = false,
                onRowClick = {},
                onGearClick = onGearClick,
            )
        }
        val gearDesc = context.getString(R.string.go_to_settings)
        composeTestRule.onNodeWithContentDescription(gearDesc).performClick()

        verify(onGearClick).invoke()
    }

    @Test
    fun clickRow_triggersSelectionAction() {
        val onRowClick: () -> Unit = mock()
        composeTestRule.setContent {
            AudioStreamRow(
                broadcastName = TEST_BROADCAST_NAME,
                audioContextType = "",
                isEncrypted = false,
                isStreamSynced = false,
                onRowClick = onRowClick,
                onGearClick = {},
            )
        }
        // Click the row itself
        composeTestRule.onNodeWithText(TEST_BROADCAST_NAME).performClick()

        verify(onRowClick).invoke()
    }

    private companion object {
        const val TEST_BROADCAST_NAME = "Lounge-Auracast"
    }
}
