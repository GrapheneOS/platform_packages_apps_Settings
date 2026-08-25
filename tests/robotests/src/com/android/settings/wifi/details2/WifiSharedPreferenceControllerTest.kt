/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.wifi.details2

import android.app.Activity
import android.content.Context
import android.net.wifi.WifiConfiguration
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.appcompat.app.AlertDialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat
import com.android.settings.wifi.helper.SavedWifiHelper
import com.android.wifitrackerlib.SavedNetworkTracker
import com.android.wifitrackerlib.WifiEntry
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowAlertDialogCompat::class])
class WifiSharedPreferenceControllerTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private var mockWifiEntry = mock<WifiEntry>()
    private var mockWifiConfig =
        WifiConfiguration().apply {
            SSID = "\"testSSID\""
            allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
        }

    private var conflictingWifiEntry = mock<WifiEntry>()
    private var conflictingWifiConfig =
        WifiConfiguration().apply {
            SSID = "\"testSSID\""
            allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
        }

    private val context: Context = spy(RuntimeEnvironment.application)

    private val mockSavedNetworkTracker: SavedNetworkTracker = mock<SavedNetworkTracker>()

    private val mockSavedWifiHelper: SavedWifiHelper = mock<SavedWifiHelper>()

    private var controller =
        WifiSharedPreferenceController(
            context,
            "share_configuration",
            mockSavedWifiHelper,
            mockWifiEntry,
        )

    @Before
    fun setUp() {
        mockWifiEntry.stub { on { getWifiConfiguration() } doReturn mockWifiConfig }
        mockWifiEntry.stub { on { getSsid() } doReturn "testSSID" }
        mockWifiEntry.stub { on { getKey() } doReturn "testKey" }
        mockWifiEntry.stub {
            on { getConnectedState() } doReturn WifiEntry.CONNECTED_STATE_CONNECTED
        }

        conflictingWifiEntry.stub { on { getWifiConfiguration() } doReturn conflictingWifiConfig }
        conflictingWifiEntry.stub { on { getSsid() } doReturn "testSSID" }
        conflictingWifiEntry.stub { on { getKey() } doReturn "conflictingKey" }

        mockSavedWifiHelper.stub { on { savedNetworkTracker } doReturn mockSavedNetworkTracker }
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(emptyList())
        whenever(mockSavedNetworkTracker.subscriptionWifiEntries).thenReturn(emptyList())

        context.setTheme(R.style.Theme_Settings_Home)
    }

    @Test
    fun isChecked_returnsWifiEntry_allowEditConfig_Value() {
        mockWifiEntry.stub { on { isSharedWithOtherUsers() } doReturn false }

        assertThat(controller.isChecked()).isFalse()
    }

    @Test
    fun setChecked_conflictingSharedEntry_showsAlertDialog_validateMessages() {
        mockWifiConfig.shared = false
        conflictingWifiConfig.shared = true
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        val shadowDialog = ShadowAlertDialogCompat.shadowOf(dialog)
        assertThat(shadowDialog).isNotNull()
        assertThat(shadowDialog.getTitle().toString())
            .isEqualTo(context.getString(R.string.wifi_share_conflict_dialog_title))
        assertThat(shadowDialog.getMessage().toString())
            .isEqualTo(context.getString(R.string.wifi_share_conflict_dialog_message, "testSSID"))
    }

    @Test
    fun setChecked_conflictingPrivateEntry_showsAlertDialog_validateMessages() {
        mockWifiConfig.shared = true
        conflictingWifiConfig.shared = false
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controller.setChecked(false)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        val shadowDialog = ShadowAlertDialogCompat.shadowOf(dialog)
        assertThat(shadowDialog).isNotNull()
        assertThat(shadowDialog.getTitle().toString())
            .isEqualTo(context.getString(R.string.wifi_private_conflict_dialog_title))
        assertThat(shadowDialog.getMessage().toString())
            .isEqualTo(context.getString(R.string.wifi_private_conflict_dialog_message, "testSSID"))
    }

    @Test
    fun setChecked_conflictingSubscriptionEntry_showsAlertDialog() {
        mockWifiConfig.shared = false
        conflictingWifiConfig.shared = true
        whenever(mockSavedNetworkTracker.subscriptionWifiEntries)
            .thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()
    }

    @Test
    fun setChecked_conflictingEntry_showsAlertDialog_clickNegativeButton() {
        mockWifiConfig.shared = false
        conflictingWifiConfig.shared = true
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        var dialog: AlertDialog? = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()
        dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        assertThat(dialog?.isShowing()).isFalse()
        verify(mockWifiEntry, never()).connect(any())
    }

    @Test
    fun setChecked_conflictingEntry_clickPositiveButton_whenConnected_connects() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.Theme_Settings_Home)
        val controllerWithActivity =
            WifiSharedPreferenceController(
                activity,
                "share_configuration",
                mockSavedWifiHelper,
                mockWifiEntry,
            )

        mockWifiConfig.shared = false
        conflictingWifiConfig.shared = true
        mockWifiEntry.stub {
            on { getConnectedState() } doReturn WifiEntry.CONNECTED_STATE_CONNECTED
        }
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controllerWithActivity.setChecked(true)

        val dialog: AlertDialog? = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        verify(conflictingWifiEntry).connect(any())
        assertThat(activity.isFinishing).isTrue()
    }

    @Test
    fun setChecked_conflictingEntry_clickPositiveButton_whenNotConnected_doesNotConnect() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.Theme_Settings_Home)
        val controllerWithActivity =
            WifiSharedPreferenceController(
                activity,
                "share_configuration",
                mockSavedWifiHelper,
                mockWifiEntry,
            )

        mockWifiConfig.shared = false
        conflictingWifiConfig.shared = true
        mockWifiEntry.stub {
            on { getConnectedState() } doReturn WifiEntry.CONNECTED_STATE_DISCONNECTED
        }
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf(conflictingWifiEntry))
        ShadowAlertDialogCompat.reset()

        controllerWithActivity.setChecked(true)

        val dialog: AlertDialog? = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        verify(conflictingWifiEntry, never()).connect(any())
        assertThat(activity.isFinishing).isTrue()
    }

    @Test
    fun setChecked_differentSecurityType_doesNotShowAlertDialog() {
        mockWifiConfig.shared = false
        val otherSecurityWifiEntry = mock<WifiEntry>()
        val otherSecurityWifiConfig =
            WifiConfiguration().apply {
                SSID = "\"testSSID\""
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                shared = true
            }
        otherSecurityWifiEntry.stub {
            on { getWifiConfiguration() } doReturn otherSecurityWifiConfig
        }
        otherSecurityWifiEntry.stub { on { getSsid() } doReturn "testSSID" }
        whenever(mockSavedNetworkTracker.savedWifiEntries)
            .thenReturn(listOf(otherSecurityWifiEntry))
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNull()
    }

    @Test
    fun setChecked_noConflict_doesNotShowAlertDialog() {
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf())
        whenever(mockSavedNetworkTracker.subscriptionWifiEntries).thenReturn(listOf())
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNull()
    }

    @Test
    fun setChecked_noConflict_savesWifiEntry() {
        whenever(mockSavedNetworkTracker.savedWifiEntries).thenReturn(listOf())
        whenever(mockSavedNetworkTracker.subscriptionWifiEntries).thenReturn(listOf())

        controller.setChecked(false)

        val wifiConfigCaptor = ArgumentCaptor.forClass(WifiConfiguration::class.java)
        verify(mockWifiEntry).setSharedWithOtherUsers(false)
    }

    @Test
    fun setChecked_savedNetworkTrackerNull_doesNotShowAlertDialog() {
        mockSavedWifiHelper.stub { on { savedNetworkTracker } doReturn null }
        ShadowAlertDialogCompat.reset()

        controller.setChecked(true)

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNull()
    }

    @Test
    @DisableFlags(
        com.android.settings.flags.Flags.FLAG_ENABLE_WIFI_MULTIUSER,
        com.android.settings.connectivity.Flags.FLAG_WIFI_MULTIUSER,
    )
    fun getAvailabilityStatus_flagDisabled() {
        assertThat(controller.getAvailabilityStatus())
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_MULTIUSER)
    fun getAvailabilityStatus_flagEnabled() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(BasePreferenceController.AVAILABLE)
    }
}
