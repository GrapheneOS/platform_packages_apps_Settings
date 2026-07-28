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

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Looper
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE_UNSEARCHABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.search.SearchIndexableRaw
import com.google.common.collect.ImmutableList
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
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
@Config(
    shadows =
        [
            ShadowApplicationPackageManager::class,
            ShadowBluetoothUtils::class,
            ShadowBluetoothAdapter::class,
        ]
)
class ConnectedDeviceGroupControllerTest {

    private val PREFERENCE_KEY_1 = "pref_key_1"
    private val DEVICE_NAME = "device"

    private val dashboardFragment = mock<DashboardFragment>()
    private val connectedBluetoothDeviceUpdater = mock<ConnectedBluetoothDeviceUpdater>()
    private val preferenceScreen = mock<PreferenceScreen>()
    private val preferenceManager =
        mock<PreferenceManager>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)

    private val cachedDeviceManager = mock<CachedBluetoothDeviceManager>()
    private val localBluetoothManager = mock<LocalBluetoothManager>()
    private val cachedDevice = mock<CachedBluetoothDevice>()
    private val device = mock<BluetoothDevice>()

    private lateinit var packageManager: ShadowApplicationPackageManager
    private lateinit var preferenceGroup: PreferenceGroup
    private lateinit var context: Context
    private lateinit var preference: Preference
    private lateinit var controller: ConnectedDeviceGroupController
    private lateinit var audioManager: AudioManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preference = Preference(context)
        preference.key = PREFERENCE_KEY_1
        packageManager = shadowOf(context.packageManager) as ShadowApplicationPackageManager
        preferenceGroup = spy(PreferenceScreen(context, null))
        preferenceGroup.stub { on { this.preferenceManager } doReturn preferenceManager }
        dashboardFragment.stub { on { context } doReturn context }
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)

        ShadowBluetoothUtils.sLocalBluetoothManager = localBluetoothManager
        localBluetoothManager.stub { on { cachedDeviceManager } doReturn cachedDeviceManager }

        controller = ConnectedDeviceGroupController(context, "connected_device_list")
        controller.init(connectedBluetoothDeviceUpdater)
        controller.preferenceGroup = preferenceGroup

        cachedDevice.stub {
            on { name } doReturn DEVICE_NAME
            on { device } doReturn device
        }
        cachedDeviceManager.stub {
            on { cachedDevicesCopy } doReturn ImmutableList.of(cachedDevice)
        }

        audioManager = context.getSystemService(AudioManager::class.java)
        audioManager.mode = AudioManager.MODE_NORMAL

        preferenceScreen.stub { on { this.context } doReturn context }
    }

    @Test
    fun onDeviceAdded_firstAdd_becomeVisibleAndPreferenceAdded() {
        controller.onDeviceAdded(preference)

        assertThat(preferenceGroup.isVisible).isTrue()
        assertThat(preferenceGroup.findPreference<Preference>(PREFERENCE_KEY_1))
            .isEqualTo(preference)
    }

    @Test
    fun onDeviceRemoved_lastRemove_becomeInvisibleAndPreferenceRemoved() {
        preferenceGroup.addPreference(preference)

        controller.onDeviceRemoved(preference)

        assertThat(preferenceGroup.isVisible).isFalse()
        assertThat(preferenceGroup.preferenceCount).isEqualTo(0)
    }

    @Test
    fun onDeviceRemoved_notLastRemove_stillVisible() {
        preferenceGroup.isVisible = true
        preferenceGroup.addPreference(preference)
        preferenceGroup.addPreference(Preference(context))

        controller.onDeviceRemoved(preference)

        assertThat(preferenceGroup.isVisible).isTrue()
    }

    @Test
    fun displayPreference_becomeInvisible() {
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }

        controller.displayPreference(preferenceScreen)

        assertThat(preferenceGroup.isVisible).isFalse()
    }

    @Test
    fun onStart_shouldRegisterUpdaters() {
        controller.onStart()
        shadowOf(Looper.getMainLooper()).idle()

        verify(connectedBluetoothDeviceUpdater).setIsOngoingCall(false)
        verify(connectedBluetoothDeviceUpdater).registerCallback()
        verify(connectedBluetoothDeviceUpdater).refreshPreference()
    }

    @Test
    fun onStop_shouldUnregisterUpdaters() {
        controller.onStop()
        verify(connectedBluetoothDeviceUpdater).unregisterCallback()
    }

    @Test
    fun getAvailabilityStatus_noBluetoothFeature_returnUnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_BluetoothFeature_returnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE_UNSEARCHABLE)
    }

    @Test
    fun init_noBluetoothFeature_doesNotCrash() {
        val fragment = mock<DashboardFragment>()
        fragment.stub { on { context } doReturn context }
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)

        controller.init(fragment)
        controller.displayPreference(preferenceScreen)
    }

    @Test
    fun updateDynamicRawDataToIndex_deviceNotBonded_deviceIsNotSearchable() {
        device.stub { on { bondState } doReturn BluetoothDevice.BOND_NONE }
        val searchData = mutableListOf<SearchIndexableRaw>()

        controller.updateDynamicRawDataToIndex(searchData)

        assertThat(searchData).isEmpty()
    }

    @Test
    fun updateDynamicRawDataToIndex_deviceBonded_deviceIsSearchable() {
        device.stub { on { bondState } doReturn BluetoothDevice.BOND_BONDED }
        val searchData = mutableListOf<SearchIndexableRaw>()

        controller.updateDynamicRawDataToIndex(searchData)

        assertThat(searchData).isNotEmpty()
        assertThat(searchData[0].key).contains(DEVICE_NAME)
    }

    @Test
    fun onAudioModeChanged_shouldSetIsOngoingCallAndForceUpdate() {
        controller.onStart()
        audioManager.mode = AudioManager.MODE_IN_CALL

        controller.onAudioModeChanged()
        shadowOf(Looper.getMainLooper()).idle()

        verify(connectedBluetoothDeviceUpdater).setIsOngoingCall(true)
        verify(connectedBluetoothDeviceUpdater).forceUpdate()
    }
}
