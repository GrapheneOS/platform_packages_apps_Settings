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

package com.android.settings.bluetooth

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE_UNSEARCHABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settingslib.widget.FooterPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class TopLevelBluetoothFooterPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: TopLevelBluetoothFooterPreferenceController
    private val preferenceKey = "bluetooth_screen_footer"
    private val mockAdapter = mock<BluetoothAdapter>()

    @Before
    fun setUp() {
        context = spy(ContextWrapper(ApplicationProvider.getApplicationContext()))
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        controller = TopLevelBluetoothFooterPreferenceController(context, preferenceKey)
        controller.bluetoothAdapter = mockAdapter
    }

    @Test
    fun getAvailabilityStatus_noBluetoothFeature_returnsUnsupported() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_hasBluetoothFeature_returnsAvailable() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE_UNSEARCHABLE)
    }

    @Test
    fun displayPreference_findsPreference() {
        val screen = mock<PreferenceScreen>()
        val footerPref = FooterPreference(context)
        screen.stub { on { findPreference<FooterPreference>(preferenceKey) } doReturn footerPref }

        controller.displayPreference(screen)

        assertThat(controller.preference).isEqualTo(footerPref)
    }

    @Test
    fun updateFooterPreference_bluetoothOn_showsDeviceName() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        mockAdapter.stub { on { name } doReturn "Pixel 8" }

        controller.updateFooterPreference(BluetoothAdapter.STATE_ON)

        assertThat(footerPref.title.toString()).contains("Pixel 8")
    }

    @Test
    fun updateFooterPreference_bluetoothOff_scanningOn_autoOnSupported() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        Settings.Global.putInt(
            context.contentResolver,
            Settings.Global.BLE_SCAN_ALWAYS_AVAILABLE,
            1,
        )
        mockAdapter.stub { on { isAutoOnSupported } doReturn true }

        controller.updateFooterPreference(BluetoothAdapter.STATE_OFF)

        assertThat(footerPref.title.toString())
            .isEqualTo(
                context.getString(R.string.bluetooth_scanning_on_info_message_auto_on_available)
            )
    }

    @Test
    fun updateFooterPreference_bluetoothOff_scanningOn_autoOnNotSupported() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        Settings.Global.putInt(
            context.contentResolver,
            Settings.Global.BLE_SCAN_ALWAYS_AVAILABLE,
            1,
        )
        mockAdapter.stub { on { isAutoOnSupported } doReturn false }

        controller.updateFooterPreference(BluetoothAdapter.STATE_OFF)

        assertThat(footerPref.title.toString())
            .isEqualTo(context.getString(R.string.bluetooth_scanning_on_info_message))
    }

    @Test
    fun updateFooterPreference_bluetoothOff_scanningOff_autoOnSupported() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        Settings.Global.putInt(
            context.contentResolver,
            Settings.Global.BLE_SCAN_ALWAYS_AVAILABLE,
            0,
        )
        mockAdapter.stub { on { isAutoOnSupported } doReturn true }

        controller.updateFooterPreference(BluetoothAdapter.STATE_OFF)

        assertThat(footerPref.title.toString())
            .isEqualTo(
                context.getString(R.string.bluetooth_empty_list_bluetooth_off_auto_on_available)
            )
    }

    @Test
    fun updateFooterPreference_bluetoothOff_scanningOff_autoOnNotSupported() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        Settings.Global.putInt(
            context.contentResolver,
            Settings.Global.BLE_SCAN_ALWAYS_AVAILABLE,
            0,
        )
        mockAdapter.stub { on { isAutoOnSupported } doReturn false }

        controller.updateFooterPreference(BluetoothAdapter.STATE_OFF)

        assertThat(footerPref.title.toString())
            .isEqualTo(context.getString(R.string.bluetooth_empty_list_bluetooth_off))
    }

    @Test
    fun onStartAndStop_registersAndUnregistersReceiver() {
        val lifecycleOwner = mock<LifecycleOwner>()

        controller.onStart(lifecycleOwner)
        verify(context)
            .registerReceiver(
                controller.receiver,
                controller.bluetoothStateIntentFilter,
                Context.RECEIVER_EXPORTED,
            )

        controller.onStop(lifecycleOwner)
        verify(context).unregisterReceiver(controller.receiver)
    }

    @Test
    fun receiver_onReceive_updatesPreference() {
        val footerPref = FooterPreference(context)
        controller.preference = footerPref
        mockAdapter.stub { on { name } doReturn "Pixel 8" }

        val intent = Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
        intent.putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
        controller.receiver.onReceive(context, intent)

        assertThat(footerPref.title.toString()).contains("Pixel 8")
    }
}
