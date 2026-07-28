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
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE_UNSEARCHABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplicationPackageManager

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowApplicationPackageManager::class, ShadowBluetoothAdapter::class])
class PreviouslyConnectedDeviceFooterPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: PreviouslyConnectedDeviceFooterPreferenceController
    private lateinit var preference: Preference
    private val preferenceScreen = mock<PreferenceScreen>()

    @Before
    fun setUp() {
        context = spy(ContextWrapper(ApplicationProvider.getApplicationContext()))
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        preference = Preference(context)
        controller = PreviouslyConnectedDeviceFooterPreferenceController(context, KEY_FOOTER)
        controller.preference = preference
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preference }
    }

    @Test
    fun getAvailabilityStatus_noBluetoothFeature_returnUnsupported() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_hasBluetoothFeature_returnAvailable() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE_UNSEARCHABLE)
    }

    @Test
    fun displayPreference_findsPreferenceAndUpdatesVisibility() {
        val shadowAdapter = shadowOf(BluetoothAdapter.getDefaultAdapter())
        shadowAdapter.setEnabled(false)

        controller.displayPreference(preferenceScreen)

        assertThat(controller.preference).isEqualTo(preference)
        assertThat(preference.isVisible).isTrue()
    }

    @Test
    fun updateFooterVisibility_bluetoothEnabled_becomesInvisible() {
        val shadowAdapter = shadowOf(BluetoothAdapter.getDefaultAdapter())
        shadowAdapter.setEnabled(true)

        controller.updateFooterVisibility()

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun updateFooterVisibility_bluetoothDisabled_becomesVisible() {
        val shadowAdapter = shadowOf(BluetoothAdapter.getDefaultAdapter())
        shadowAdapter.setEnabled(false)

        controller.updateFooterVisibility()

        assertThat(preference.isVisible).isTrue()
    }

    @Test
    fun updateFooterVisibility_notAvailable_becomesInvisible() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        val shadowAdapter = shadowOf(BluetoothAdapter.getDefaultAdapter())
        shadowAdapter.setEnabled(false)

        controller.updateFooterVisibility()

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun onStartAndStop_registersAndUnregistersReceiver() {
        val owner = mock<LifecycleOwner>()

        controller.onStart(owner)
        verify(context)
            .registerReceiver(
                controller.receiver,
                controller.bluetoothStateIntentFilter,
                Context.RECEIVER_EXPORTED,
            )

        controller.onStop(owner)
        verify(context).unregisterReceiver(controller.receiver)
    }

    @Test
    fun receiver_onReceive_updatesFooterVisibility() {
        val shadowAdapter = shadowOf(BluetoothAdapter.getDefaultAdapter())
        shadowAdapter.setEnabled(true)
        controller.updateFooterVisibility()
        assertThat(preference.isVisible).isFalse()

        shadowAdapter.setEnabled(false)
        controller.receiver.onReceive(context, Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
        assertThat(preference.isVisible).isTrue()
    }

    companion object {
        private const val KEY_FOOTER = "bluetooth_previously_connected_devices_off_footer"
    }
}
