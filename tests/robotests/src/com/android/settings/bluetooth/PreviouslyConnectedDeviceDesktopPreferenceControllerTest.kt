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
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Looper
import android.util.Pair
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settings.testutils.shadow.ShadowThreadUtils
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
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
@Config(
    shadows =
        [
            ShadowApplicationPackageManager::class,
            ShadowThreadUtils::class,
            ShadowBluetoothUtils::class,
            ShadowBluetoothAdapter::class,
        ]
)
class PreviouslyConnectedDeviceDesktopPreferenceControllerTest {

    private val FAKE_ADDRESS_1 = "AA:AA:AA:AA:AA:01"
    private val FAKE_ADDRESS_2 = "AA:AA:AA:AA:AA:02"
    private val FAKE_ADDRESS_3 = "AA:AA:AA:AA:AA:03"
    private val FAKE_ADDRESS_4 = "AA:AA:AA:AA:AA:04"

    private val bluetoothDeviceUpdater = mock<BluetoothDeviceUpdater>()
    private val preferenceScreen = mock<PreferenceScreen>()
    private val preferenceManager =
        mock<PreferenceManager>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)

    private val cachedDevice1 = mock<CachedBluetoothDevice>()
    private val cachedDevice2 = mock<CachedBluetoothDevice>()
    private val cachedDevice3 = mock<CachedBluetoothDevice>()
    private val cachedDevice4 = mock<CachedBluetoothDevice>()
    private val bluetoothDevice1 = mock<BluetoothDevice>()
    private val bluetoothDevice2 = mock<BluetoothDevice>()
    private val bluetoothDevice3 = mock<BluetoothDevice>()
    private val bluetoothDevice4 = mock<BluetoothDevice>()

    private lateinit var packageManager: ShadowApplicationPackageManager
    private lateinit var context: Context
    private lateinit var preferenceGroup: PreferenceGroup
    private lateinit var seeAllPreference: Preference
    private lateinit var controller: PreviouslyConnectedDeviceDesktopPreferenceController
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var shadowBluetoothAdapter: ShadowBluetoothAdapter

    @Before
    fun setUp() {
        val realContext = ApplicationProvider.getApplicationContext<Context>()
        val bluetoothManager = realContext.getSystemService(BluetoothManager::class.java)
        context = spy(realContext)
        context.stub {
            on { getSystemService(BluetoothManager::class.java) } doReturn bluetoothManager
            on { getSystemService(Context.BLUETOOTH_SERVICE) } doReturn bluetoothManager
        }

        packageManager = shadowOf(context.packageManager) as ShadowApplicationPackageManager
        preferenceGroup = spy(PreferenceScreen(context, null))
        preferenceGroup.stub { on { this.preferenceManager } doReturn preferenceManager }

        seeAllPreference =
            Preference(context).apply {
                key = "bluetooth_top_level_previously_connected_devices_see_all"
                order = 999
            }

        bluetoothAdapter = bluetoothManager.adapter
        shadowBluetoothAdapter = shadowOf(bluetoothAdapter) as ShadowBluetoothAdapter

        controller =
            PreviouslyConnectedDeviceDesktopPreferenceController(
                context,
                "bluetooth_top_level_previously_connected_devices",
            )
        controller.setBluetoothDeviceUpdater(bluetoothDeviceUpdater)
        controller.preferenceGroup = preferenceGroup
        controller.seeAllPreference = seeAllPreference

        preferenceScreen.stub { on { context } doReturn context }

        val dummyPair = Pair<Drawable, String>(ColorDrawable(0), "desc")
        cachedDevice1.stub {
            on { device } doReturn bluetoothDevice1
            on { address } doReturn FAKE_ADDRESS_1
            on { drawableWithDescription } doReturn dummyPair
        }
        bluetoothDevice1.stub { on { address } doReturn FAKE_ADDRESS_1 }

        cachedDevice2.stub {
            on { device } doReturn bluetoothDevice2
            on { address } doReturn FAKE_ADDRESS_2
            on { drawableWithDescription } doReturn dummyPair
        }
        bluetoothDevice2.stub { on { address } doReturn FAKE_ADDRESS_2 }

        cachedDevice3.stub {
            on { device } doReturn bluetoothDevice3
            on { address } doReturn FAKE_ADDRESS_3
            on { drawableWithDescription } doReturn dummyPair
        }
        bluetoothDevice3.stub { on { address } doReturn FAKE_ADDRESS_3 }

        cachedDevice4.stub {
            on { device } doReturn bluetoothDevice4
            on { address } doReturn FAKE_ADDRESS_4
            on { drawableWithDescription } doReturn dummyPair
        }
        bluetoothDevice4.stub { on { address } doReturn FAKE_ADDRESS_4 }
    }

    @Test
    fun onStart_shouldRegisterCallbackAndReceiver() {
        controller.onStart()

        verify(bluetoothDeviceUpdater).registerCallback()
        verify(bluetoothDeviceUpdater).refreshPreference()

        verify(context)
            .registerReceiver(
                controller.receiver,
                controller.bluetoothStateIntentFilter,
                Context.RECEIVER_EXPORTED,
            )
    }

    @Test
    fun onStop_shouldUnregisterCallbackAndReceiver() {
        controller.onStart()
        controller.onStop()

        verify(bluetoothDeviceUpdater).unregisterCallback()
        verify(context).unregisterReceiver(controller.receiver)
    }

    @Test
    fun getAvailabilityStatus_noBluetoothFeature_returnUnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_BluetoothFeature_returnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun displayPreference_findsPreferenceAndUpdatesVisibility() {
        shadowBluetoothAdapter.setEnabled(true)
        preferenceScreen.stub {
            on {
                findPreference<PreferenceGroup>("bluetooth_top_level_previously_connected_devices")
            } doReturn preferenceGroup
        }
        preferenceGroup.addPreference(seeAllPreference)
        controller.displayPreference(preferenceScreen)
        assertThat(seeAllPreference.summary).isEqualTo("")
    }

    @Test
    fun updatePreferenceVisibility_bluetoothEnabled_setsEmptySummary() {
        shadowBluetoothAdapter.setEnabled(true)
        controller.updatePreferenceVisibility()
        assertThat(seeAllPreference.summary).isEqualTo("")
    }

    @Test
    fun updatePreferenceVisibility_bluetoothDisabled_setsSummary() {
        shadowBluetoothAdapter.setEnabled(false)
        controller.updatePreferenceVisibility()
        assertThat(seeAllPreference.summary)
            .isEqualTo(context.getString(R.string.bluetooth_previously_connected_devices_off))
    }

    @Test
    fun onDeviceAdded_addsPreferenceAndSorts() {
        shadowBluetoothAdapter.setEnabled(true)
        shadowBluetoothAdapter.setMostRecentlyConnectedDevices(listOf(bluetoothDevice1))
        val btPref =
            BluetoothDevicePreference(context, cachedDevice1, false, 0).apply {
                key = "bt_device_pref_1"
            }
        controller.onDeviceAdded(btPref)
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(preferenceGroup.findPreference<Preference>("bt_device_pref_1")).isEqualTo(btPref)
    }

    @Test
    fun onDeviceRemoved_removesPreferenceAndSorts() {
        shadowBluetoothAdapter.setEnabled(true)
        shadowBluetoothAdapter.setMostRecentlyConnectedDevices(listOf(bluetoothDevice1))
        val btPref =
            BluetoothDevicePreference(context, cachedDevice1, false, 0).apply {
                key = "bt_device_pref_1"
            }
        controller.onDeviceAdded(btPref)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(preferenceGroup.findPreference<Preference>("bt_device_pref_1")).isEqualTo(btPref)

        controller.onDeviceRemoved(btPref)
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(preferenceGroup.findPreference<Preference>("bt_device_pref_1")).isNull()
    }
}
