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

package com.android.settings.bluetooth.quicksettings.auracast_mic

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowSecureSettings
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@SmallTest
@RunWith(RobolectricTestRunner::class)
@EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
@Config(shadows = [ShadowThrowingSecureSettings::class, SettingsShadowResources::class])
class QsSetupActivityTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()
    @get:Rule val composeTestRule = createComposeRule()

    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        AuracastMicService.isServiceRunning = false
        SettingsShadowResources.reset()
        setTalkBackServiceEnabled(false)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_name", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", null)
        } catch (e: SecurityException) {}
    }

    @After
    fun tearDown() {
        ShadowThrowingSecureSettings.throwSecurityException = false
        AuracastMicService.isServiceRunning = false
        SettingsShadowResources.reset()
        setTalkBackServiceEnabled(false)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_name", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", null)
        } catch (e: SecurityException) {}
    }

    private fun setTalkBackServiceEnabled(enabled: Boolean) {
        val talkBackComponent =
            ComponentName("com.google.android.marvin.talkback", "TalkBackService")
        SettingsShadowResources.overrideResource(
            R.array.config_preinstalled_screen_reader_services,
            arrayOf(talkBackComponent.flattenToString()),
        )
        val a11yManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(AccessibilityManager::class.java)
        val shadowA11y = shadowOf(a11yManager)
        if (enabled) {
            val serviceInfo =
                mock<AccessibilityServiceInfo> { on { componentName } doReturn talkBackComponent }
            shadowA11y.setEnabledAccessibilityServiceList(listOf(serviceInfo))
        } else {
            shadowA11y.setEnabledAccessibilityServiceList(emptyList())
        }
    }

    @Test
    fun testInitialState_whenServiceNotRunning() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            val startBtnText =
                ApplicationProvider.getApplicationContext<Context>()
                    .getString(R.string.auracast_mic_start_btn)
            composeTestRule.onNodeWithTag("chipPreview").assertExists().assertIsDisplayed()
            composeTestRule.onNodeWithTag("layoutName").assertExists()
            composeTestRule.onNodeWithTag("btnStart").assertExists().assertTextEquals(startBtnText)
        }
    }

    @Test
    fun testInitialState_blankSecureName_usesDefaultBroadcastName() {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Secure.putString(resolver, "bluetooth_le_broadcast_name", "   ")
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            composeTestRule.onNodeWithTag("btnStart").assertIsEnabled()
        }
    }

    @Test
    fun testFormValidation_invalidName() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            val startBtn = composeTestRule.onNodeWithTag("btnStart")
            val errorText =
                ApplicationProvider.getApplicationContext<Context>()
                    .getString(R.string.audio_streams_main_page_name_dialog_format_alert)

            nameNode.performTextClearance()
            nameNode.performTextInput("123") // Length 3, invalid
            composeTestRule
                .onNodeWithTag("tvNameError", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()

            // Trigger Compose Skip Recomposition Branch for Jacoco
            nameNode.performTextClearance()
            nameNode.performTextInput("12") // Still invalid
            composeTestRule.onNodeWithTag("tvNameError", useUnmergedTree = true).assertIsDisplayed()

            nameNode.performTextClearance()
            nameNode.performTextInput("1234") // Length 4, valid
            composeTestRule
                .onNodeWithTag("tvNameError", useUnmergedTree = true)
                .assertDoesNotExist()
            startBtn.assertIsEnabled()

            nameNode.performTextClearance()
            nameNode.performTextInput("a".repeat(33)) // Length 33, invalid
            composeTestRule
                .onNodeWithTag("tvNameError", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()
        }
    }

    @Test
    fun testFormValidation_privateSwitchAndCode() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")
            val startBtn = composeTestRule.onNodeWithTag("btnStart")
            val errorText =
                ApplicationProvider.getApplicationContext<Context>()
                    .getString(R.string.auracast_mic_password_error)

            nameNode.performTextClearance()
            nameNode.performTextInput("ValidName")

            composeTestRule.onNodeWithTag("switchPrivate").assertIsOn()

            codeNode.performTextClearance()
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()

            codeNode.performTextInput("invalid pass")
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()

            // Trigger Compose Skip Recomposition Branch for Jacoco
            codeNode.performTextClearance()
            codeNode.performTextInput("ab") // Still invalid (length < 4)
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()

            codeNode.performTextClearance()
            codeNode.performTextInput("123")
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()

            codeNode.performTextClearance()
            codeNode.performTextInput("a".repeat(17))
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(errorText)
            startBtn.assertIsNotEnabled()

            codeNode.performTextClearance()
            codeNode.performTextInput("ValidPass123")
            composeTestRule
                .onNodeWithTag("tvPasswordError", useUnmergedTree = true)
                .assertDoesNotExist()
            startBtn.assertIsEnabled()
        }
    }

    @Test
    fun testFormValidation_allCombinationsForCoverage() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")
            val startBtn = composeTestRule.onNodeWithTag("btnStart")
            val switchNode = composeTestRule.onNodeWithTag("switchPrivate")

            // Case 1: isPrivate = true, valid name, valid password -> start enabled
            nameNode.performTextClearance()
            nameNode.performTextInput("ValidName")
            codeNode.performTextClearance()
            codeNode.performTextInput("ValidPass123")
            startBtn.assertIsEnabled()

            // Case 2: isPrivate = true, invalid name, valid password -> start disabled
            nameNode.performTextClearance()
            nameNode.performTextInput("123")
            startBtn.assertIsNotEnabled()

            // Case 3: isPrivate = false, invalid name -> start disabled
            switchNode.performClick()
            startBtn.assertIsNotEnabled()

            // Case 4: isPrivate = false, valid name -> start enabled
            nameNode.performTextClearance()
            nameNode.performTextInput("ValidName")
            startBtn.assertIsEnabled()

            // Case 5: isPrivate = true, valid name, invalid password -> start disabled
            switchNode.performClick()
            codeNode.performTextClearance()
            codeNode.performTextInput("123") // invalid pass
            startBtn.assertIsNotEnabled()

            // Case 6: isPrivate = true, invalid name, invalid password -> start disabled
            nameNode.performTextClearance()
            nameNode.performTextInput("123")
            startBtn.assertIsNotEnabled()
        }
    }

    @Test
    fun testStartButton_clicks_startsService() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )

        val intent =
            Intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            composeTestRule.onNodeWithTag("layoutName").performTextClearance()
            composeTestRule.onNodeWithTag("layoutName").performTextInput("LiveAuracast")

            composeTestRule.onNodeWithTag("btnStart").performScrollTo().performClick()

            composeTestRule.waitForIdle()

            scenario.onActivity { activity ->
                val savedName =
                    Settings.Secure.getString(
                        activity.contentResolver,
                        "bluetooth_le_broadcast_name",
                    )
                assertThat(savedName).isEqualTo("LiveAuracast")
            }
        }
    }

    @Test
    fun testStartButton_whenServiceRunning_stopsService() {
        AuracastMicService.isServiceRunning = true
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            val endBtnText =
                ApplicationProvider.getApplicationContext<Context>()
                    .getString(R.string.auracast_mic_end_btn)
            composeTestRule.onNodeWithTag("btnStart").assertTextEquals(endBtnText)
            composeTestRule.onNodeWithTag("btnStart").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun testStateReceiver_serviceStateAndBluetoothState() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
                val wrapper =
                    shadowApp.registeredReceivers.find {
                        it.broadcastReceiver.javaClass.name.contains("QsSetupActivity")
                    }
                val receiver = wrapper!!.broadcastReceiver

                AuracastMicService.isServiceRunning = true
                receiver.onReceive(
                    activity,
                    Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED),
                )
            }

            val endBtnText =
                ApplicationProvider.getApplicationContext<Context>()
                    .getString(R.string.auracast_mic_end_btn)
            composeTestRule.onNodeWithTag("btnStart").assertTextEquals(endBtnText)
            composeTestRule.onNodeWithTag("layoutName").assertIsNotEnabled()

            scenario.onActivity { activity ->
                val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
                val wrapper =
                    shadowApp.registeredReceivers.find {
                        it.broadcastReceiver.javaClass.name.contains("QsSetupActivity")
                    }
                val receiver = wrapper!!.broadcastReceiver

                val btIntent =
                    Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                        putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF)
                    }
                receiver.onReceive(activity, btIntent)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun testSwitchPrivate_preservesPasswordWhenToggledOffAndOn() {
        // Verifies that disabling private channel does not clear the password code,
        // and re-enabling it retains the existing password.
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", "SavedCode123")

        val intent =
            Intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")
            val switchNode = composeTestRule.onNodeWithTag("switchPrivate")

            switchNode.assertIsOn()
            codeNode.assertExists()

            // Turn off private channel - password field is hidden but code is preserved
            switchNode.performClick()
            codeNode.assertDoesNotExist()

            // Turn on private channel again - password field reappears with preserved password
            switchNode.performClick()
            codeNode.assertExists()

            // Start button should remain enabled because the saved password was kept
            composeTestRule.onNodeWithTag("btnStart").assertIsEnabled()
        }
    }

    @Test
    fun testMuteButton_togglesMute() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                AuracastMicService.isServiceRunning = true
                val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
                val wrapper =
                    shadowApp.registeredReceivers.find {
                        it.broadcastReceiver.javaClass.name.contains("QsSetupActivity")
                    }
                val receiver = wrapper?.broadcastReceiver

                receiver?.onReceive(
                    activity,
                    Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED),
                )
            }

            composeTestRule.onNodeWithTag("btnMute").assertExists()
            composeTestRule.onNodeWithTag("btnMute").performScrollTo().performClick()

            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent = shadowActivity.nextStartedService
                assertThat(startedIntent).isNotNull()
                assertThat(startedIntent.action).isEqualTo(AuracastMicService.ACTION_TOGGLE_MUTE)
            }
        }
    }

    @Test
    fun testStartButton_withFullValidInputs() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")

            nameNode.performTextClearance()
            nameNode.performTextInput("LiveAuracast")

            codeNode.performTextClearance()
            codeNode.performTextInput("P@ssW0rd123!")

            composeTestRule.onNodeWithTag("btnStart").performScrollTo().performClick()

            composeTestRule.waitForIdle()

            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent =
                    shadowActivity.nextStartedService
                        ?: shadowOf(ApplicationProvider.getApplicationContext<Application>())
                            .nextStartedService

                assertThat(startedIntent!!.action)
                    .isEqualTo(AuracastMicService.ACTION_START_BROADCAST)
                assertThat(startedIntent.getStringExtra(AuracastMicService.EXTRA_BROADCAST_NAME))
                    .isEqualTo("LiveAuracast")
                assertThat(startedIntent.getStringExtra(AuracastMicService.EXTRA_BROADCAST_CODE))
                    .isEqualTo("P@ssW0rd123!")

                verify(featureFactory.metricsFeatureProvider)
                    .action(
                        any(),
                        eq(SettingsEnums.ACTION_AURACAST_LIVE_MIC_START_CLICK),
                        any<Int>(),
                    )
            }
        }
    }

    @Test
    fun testWatchdogTimeout_resetsState() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            composeTestRule.onNodeWithTag("layoutName").performTextClearance()
            composeTestRule.onNodeWithTag("layoutName").performTextInput("TimeoutTest")

            // Simulate clicking start
            composeTestRule.onNodeWithTag("btnStart").performScrollTo().performClick()

            // Advance time past the watchdog timeout WITHOUT changing isServiceRunning
            composeTestRule.mainClock.advanceTimeBy(MOCK_DELAY_MS)

            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)

                // The first intent sent was the START broadcast
                val firstIntent =
                    shadowActivity.nextStartedService
                        ?: shadowOf(ApplicationProvider.getApplicationContext<Application>())
                            .nextStartedService
                assertThat(firstIntent!!.action)
                    .isEqualTo(AuracastMicService.ACTION_START_BROADCAST)

                // The second intent sent MUST be the failsafe STOP broadcast
                // triggered by the timeout watchdog
                val secondIntent =
                    shadowActivity.nextStartedService
                        ?: shadowOf(ApplicationProvider.getApplicationContext<Application>())
                            .nextStartedService
                assertThat(secondIntent!!.action)
                    .isEqualTo(AuracastMicService.ACTION_STOP_BROADCAST)
            }

            // Verify the UI is fully reset
            composeTestRule.onNodeWithTag("btnStart").assertIsEnabled()
            composeTestRule.onNodeWithTag("btnMute").assertDoesNotExist()
        }
    }

    @Test
    fun testInitialState_whenCodeNeverSaved_defaultsToPrivateOn() {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", null)

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            composeTestRule.onNodeWithTag("switchPrivate").assertIsOn()
            composeTestRule.onNodeWithTag("layoutCode").assertExists()
        }
    }

    @Test
    fun testInitialState_whenCodeSavedAsEmpty_defaultsToPrivateOffAndSetsDefaultPasswordOnEnable() {
        // Verifies that when code is initially empty (private off), toggling private on
        // sets the default password and enables the start button.
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", "")

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val switchNode = composeTestRule.onNodeWithTag("switchPrivate")
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")

            switchNode.assertIsOff()
            codeNode.assertDoesNotExist()

            // Enable private channel when code is empty -> populates default password
            switchNode.performClick()
            switchNode.assertIsOn()
            codeNode.assertExists()

            // Default password is valid, so tvPasswordError should not exist
            // and start button should be enabled
            composeTestRule.onNodeWithTag("tvPasswordError").assertDoesNotExist()
            composeTestRule.onNodeWithTag("btnStart").assertIsEnabled()
        }
    }

    @Test
    fun testInitialState_whenSecureSettingsThrowsSecurityException_defaultsToPrivateOn() {
        ShadowThrowingSecureSettings.throwSecurityException = true
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", "")

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            composeTestRule.onNodeWithTag("switchPrivate").assertIsOn()
            composeTestRule.onNodeWithTag("layoutCode").assertExists()
        }
    }

    @Test
    fun testClearButtons_haveDistinctAccessibilityLabels() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val clearNameDesc = context.getString(R.string.auracast_mic_clear_broadcast_name)
            val clearPassDesc = context.getString(R.string.auracast_mic_clear_password)

            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            val codeNode = composeTestRule.onNodeWithTag("layoutCode")

            nameNode.performTextClearance()
            nameNode.performTextInput("TestName")
            codeNode.performTextClearance()
            codeNode.performTextInput("TestPass123")

            // Verify both clear buttons exist with their distinct accessibility descriptions
            val clearNameBtn = composeTestRule.onNodeWithContentDescription(clearNameDesc)
            val clearPassBtn = composeTestRule.onNodeWithContentDescription(clearPassDesc)

            clearNameBtn.assertIsDisplayed()
            clearPassBtn.assertIsDisplayed()

            // Verify clicking clear button clears the corresponding text field
            clearNameBtn.performClick()
            composeTestRule.onNodeWithContentDescription(clearNameDesc).assertDoesNotExist()

            clearPassBtn.performClick()
            composeTestRule.onNodeWithContentDescription(clearPassDesc).assertDoesNotExist()
        }
    }

    @Test
    fun testInitialState_whenTalkBackOff_dialogNotDisplayed() {
        setTalkBackServiceEnabled(false)
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertDoesNotExist()
            composeTestRule.onNodeWithTag("layoutName").assertExists()
            composeTestRule.onNodeWithTag("btnStart").assertExists()
        }
    }

    @Test
    fun testInitialState_whenTalkBackOn_showsTalkBackDialogOnLaunch() {
        setTalkBackServiceEnabled(true)
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use {
            val context = ApplicationProvider.getApplicationContext<Context>()

            // Verify TalkBack dialog is displayed immediately on launch with all its elements
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertIsDisplayed()
            composeTestRule.onNodeWithTag("dialogIcon", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule
                .onNodeWithTag("dialogTitle", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextEquals(
                    context.getString(R.string.auracast_mic_dialog_turn_off_talkback_title)
                )
            composeTestRule
                .onNodeWithTag("dialogSubtitle", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextEquals(
                    context.getString(R.string.auracast_mic_dialog_turn_off_talkback_subtitle)
                )
            composeTestRule
                .onNodeWithTag("dialogCancelButton")
                .assertIsDisplayed()
                .assertTextEquals(context.getString(R.string.cancel))
            composeTestRule
                .onNodeWithTag("dialogTurnOffButton")
                .assertIsDisplayed()
                .assertTextEquals(
                    context.getString(R.string.auracast_mic_dialog_turn_off_talkback_button)
                )
        }
    }

    @Test
    fun testTalkBackDialog_cancelClicked_dismissesDialogAndFinishesActivity() {
        setTalkBackServiceEnabled(true)
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertIsDisplayed()

            // Click Cancel
            composeTestRule.onNodeWithTag("dialogCancelButton").performClick()
            composeTestRule.waitForIdle()

            // Verify dialog is dismissed
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertDoesNotExist()

            // Verify activity is finished
            scenario.onActivity { activity -> assertThat(activity.isFinishing).isTrue() }
        }
    }

    @Test
    fun testTalkBackDialog_turnOffClicked_turnsOffTalkBackAndShowsSetupCard() {
        setTalkBackServiceEnabled(true)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertIsDisplayed()

            // Click Turn off
            composeTestRule.onNodeWithTag("dialogTurnOffButton").performClick()
            composeTestRule.waitForIdle()

            // Verify dialog is dismissed
            composeTestRule.onNodeWithTag("dialogTurnOffTalkBack").assertDoesNotExist()

            // Verify activity is NOT finished and setup card is shown
            scenario.onActivity { activity -> assertThat(activity.isFinishing).isFalse() }

            // Verify start button can now directly start broadcast
            val nameNode = composeTestRule.onNodeWithTag("layoutName")
            nameNode.performTextClearance()
            nameNode.performTextInput("TurnOffLaunchTest")

            composeTestRule.onNodeWithTag("btnStart").performScrollTo().performClick()
            composeTestRule.waitForIdle()

            // Verify service IS started
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent =
                    shadowActivity.nextStartedService
                        ?: shadowOf(ApplicationProvider.getApplicationContext<Application>())
                            .nextStartedService
                assertThat(startedIntent).isNotNull()
                assertThat(startedIntent!!.action)
                    .isEqualTo(AuracastMicService.ACTION_START_BROADCAST)
                assertThat(startedIntent.getStringExtra(AuracastMicService.EXTRA_BROADCAST_NAME))
                    .isEqualTo("TurnOffLaunchTest")
            }
        }
    }

    @Test
    fun testGetEnabledScreenReaderServices() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        setTalkBackServiceEnabled(false)
        assertThat(getEnabledScreenReaderServices(context)).isEmpty()

        setTalkBackServiceEnabled(true)
        val services = getEnabledScreenReaderServices(context)
        assertThat(services).hasSize(1)
        assertThat(services.first().flattenToString())
            .isEqualTo("com.google.android.marvin.talkback/TalkBackService")
    }

    companion object {
        const val MOCK_DELAY_MS = 5100L
    }
}

@Implements(Settings.Secure::class)
class ShadowThrowingSecureSettings : ShadowSecureSettings() {
    companion object {
        var throwSecurityException = false

        @Implementation(methodName = "getString")
        @JvmStatic
        fun getStringThrowing(resolver: ContentResolver?, name: String?): String? {
            if (throwSecurityException && name == "bluetooth_le_broadcast_code") {
                throw SecurityException("Mocked SecurityException for secure code")
            }
            return ShadowSecureSettings.getStringForUser(resolver, name, resolver?.userId ?: 0)
        }
    }
}
