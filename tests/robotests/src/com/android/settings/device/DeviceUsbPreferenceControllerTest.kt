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

package com.android.settings.device

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbPortStatus
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.connecteddevice.usb.UsbConnectionBroadcastReceiver
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class, ShadowApplicationPackageManager::class])
class DeviceUsbPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val preferenceKey = "usb_device_settings"
    private val usbReceiver = mock<UsbConnectionBroadcastReceiver>()
    private val preferenceScreen = mock<PreferenceScreen>()
    private val preference = mock<Preference>()
    private val lifecycleOwner = mock<LifecycleOwner>()

    private lateinit var context: Context
    private lateinit var packageManager: ShadowApplicationPackageManager
    private lateinit var controller: DeviceUsbPreferenceController

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        packageManager = shadowOf(context.packageManager) as ShadowApplicationPackageManager
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_HOST, true)

        preferenceScreen.stub {
            on { findPreference<Preference>(preferenceKey) } doReturn preference
        }

        controller = DeviceUsbPreferenceController(context, preferenceKey)
        controller.usbReceiver = usbReceiver
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_flagDisabled_returnsUnsupported() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_noUsbFeature_returnsUnsupported() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_HOST, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_ACCESSORY, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_DEVICE, false)

        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_flagAndFeatureEnabled_returnsAvailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_usbAccessoryFeature_returnsAvailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_HOST, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_ACCESSORY, true)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_DEVICE, false)

        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @EnableFlags(
        Flags.FLAG_DESKTOP_SETTINGS_REORG,
        android.hardware.usb.flags.Flags.FLAG_ENABLE_FEATURE_USB_DEVICE,
    )
    fun getAvailabilityStatus_usbDeviceFeature_flagEnabled_returnsAvailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_HOST, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_ACCESSORY, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_DEVICE, true)

        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    @DisableFlags(android.hardware.usb.flags.Flags.FLAG_ENABLE_FEATURE_USB_DEVICE)
    fun getAvailabilityStatus_usbDeviceFeature_flagDisabled_returnsUnsupported() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_HOST, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_ACCESSORY, false)
        packageManager.setSystemFeature(PackageManager.FEATURE_USB_DEVICE, true)

        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun displayPreference_findsPreference() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.displayPreference(preferenceScreen)

        assertThat(controller.preference).isEqualTo(preference)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStart_registersUsbReceiver() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStart(lifecycleOwner)

        verify(usbReceiver).register()
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStart_notAvailable_doesNotRegisterUsbReceiver() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStart(lifecycleOwner)

        verify(usbReceiver, never()).register()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStart_calledTwice_registersUsbReceiverOnce() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStart(lifecycleOwner)
        controller.onStart(lifecycleOwner)

        verify(usbReceiver).register()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStop_unregistersUsbReceiver() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStart(lifecycleOwner)
        controller.onStop(lifecycleOwner)

        verify(usbReceiver).unregister()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStop_calledTwice_unregistersUsbReceiverOnce() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStart(lifecycleOwner)
        controller.onStop(lifecycleOwner)
        controller.onStop(lifecycleOwner)

        verify(usbReceiver).unregister()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStop_withoutStart_doesNotUnregister() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.onStop(lifecycleOwner)

        verify(usbReceiver, never()).unregister()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun refreshSummary_connected_setsUsbFunctionSummary() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.displayPreference(preferenceScreen)

        controller.refreshSummary(
            connected = true,
            functions = UsbManager.FUNCTION_MTP,
            powerRole = UsbPortStatus.POWER_ROLE_SINK,
            dataRole = UsbPortStatus.DATA_ROLE_DEVICE,
        )

        verify(preference).setSummary(R.string.usb_summary_file_transfers)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun refreshSummary_connected_notDataRoleDevice_setsFunctionNoneSummary() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.displayPreference(preferenceScreen)

        controller.refreshSummary(
            connected = true,
            functions = UsbManager.FUNCTION_MTP,
            powerRole = UsbPortStatus.POWER_ROLE_SINK,
            dataRole = UsbPortStatus.DATA_ROLE_HOST,
        )

        verify(preference).setSummary(R.string.usb_summary_charging_only)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun refreshSummary_disconnected_setsDisconnectedSummary() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.displayPreference(preferenceScreen)

        controller.refreshSummary(
            connected = false,
            functions = UsbManager.FUNCTION_NONE,
            powerRole = UsbPortStatus.POWER_ROLE_NONE,
            dataRole = UsbPortStatus.DATA_ROLE_NONE,
        )

        verify(preference).setSummary(R.string.disconnected)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun refreshSummary_preferenceNull_doesNotCrash() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        controller.preference = null

        controller.refreshSummary(
            connected = true,
            functions = UsbManager.FUNCTION_MTP,
            powerRole = UsbPortStatus.POWER_ROLE_SINK,
            dataRole = UsbPortStatus.DATA_ROLE_DEVICE,
        )

        assertThat(controller.preference).isNull()
    }
}
