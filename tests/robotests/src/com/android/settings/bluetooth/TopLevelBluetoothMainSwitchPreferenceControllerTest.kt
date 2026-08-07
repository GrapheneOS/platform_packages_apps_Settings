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
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.Utils as SettingsUtils
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.flags.Flags
import com.android.settingslib.widget.MainSwitchPreference
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class])
class TopLevelBluetoothMainSwitchPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var controller: TopLevelBluetoothMainSwitchPreferenceController
    private val preferenceKey = "bluetooth_main_switch"
    private val mockAdapter = mock<BluetoothAdapter>()

    @Before
    fun setUp() {
        context = spy(ContextWrapper(ApplicationProvider.getApplicationContext()))
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        controller = TopLevelBluetoothMainSwitchPreferenceController(context, preferenceKey)
        controller.bluetoothAdapter = mockAdapter
    }

    @After
    fun tearDown() {
        ShadowSystemProperties.reset()
    }

    @Test
    fun getAvailabilityStatus_hasBluetooth_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun isChecked_adapterEnabled_returnsTrue() {
        mockAdapter.stub { on { isEnabled } doReturn true }

        assertThat(controller.isChecked).isTrue()
    }

    @Test
    fun isChecked_adapterDisabled_returnsFalse() {
        mockAdapter.stub { on { isEnabled } doReturn false }

        assertThat(controller.isChecked).isFalse()
    }

    @Test
    fun setChecked_true_enablesAdapter() {
        mockAdapter.stub { on { enable() } doReturn true }

        val result = controller.setChecked(true)

        verify(mockAdapter).enable()
        assertThat(result).isTrue()
    }

    @Test
    fun setChecked_false_disablesAdapter() {
        mockAdapter.stub { on { disable() } doReturn true }

        val result = controller.setChecked(false)

        verify(mockAdapter).disable()
        assertThat(result).isTrue()
    }

    @Test
    fun getSliceHighlightMenuRes_returnsMenuKeyBluetooth() {
        assertThat(controller.sliceHighlightMenuRes).isEqualTo(R.string.menu_key_bluetooth)
    }

    @Test
    fun displayPreference_findsPreference() {
        val screen = mock<PreferenceScreen>()
        val mainSwitchPref = MainSwitchPreference(context)
        screen.stub {
            on { findPreference<MainSwitchPreference>(preferenceKey) } doReturn mainSwitchPref
        }

        controller.displayPreference(screen)

        assertThat(controller.preference).isEqualTo(mainSwitchPref)
    }

    @Test
    fun handleStateChanged_turningOnOrOff_disablesPreference() {
        val mainSwitchPref = spy(MainSwitchPreference(context))
        controller.preference = mainSwitchPref

        controller.handleStateChanged(BluetoothAdapter.STATE_TURNING_ON)
        assertThat(mainSwitchPref.isEnabled).isFalse()

        controller.handleStateChanged(BluetoothAdapter.STATE_TURNING_OFF)
        assertThat(mainSwitchPref.isEnabled).isFalse()
    }

    @Test
    fun handleStateChanged_stateOn_enablesAndChecksPreference() {
        val mainSwitchPref = spy(MainSwitchPreference(context))
        controller.preference = mainSwitchPref

        controller.handleStateChanged(BluetoothAdapter.STATE_ON)

        assertThat(mainSwitchPref.isEnabled).isTrue()
        assertThat(mainSwitchPref.isChecked).isTrue()
    }

    @Test
    fun handleStateChanged_stateOff_enablesAndUnchecksPreference() {
        val mainSwitchPref = spy(MainSwitchPreference(context))
        controller.preference = mainSwitchPref

        controller.handleStateChanged(BluetoothAdapter.STATE_OFF)

        assertThat(mainSwitchPref.isEnabled).isTrue()
        assertThat(mainSwitchPref.isChecked).isFalse()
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
    fun receiver_onReceive_updatesPreferenceState() {
        val mainSwitchPref = spy(MainSwitchPreference(context))
        controller.preference = mainSwitchPref

        val intent = Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
        intent.putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
        controller.receiver.onReceive(context, intent)

        assertThat(mainSwitchPref.isChecked).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_flagEnabled_returnsExpected() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        assertThat(controller.isAlwaysDiscoverable(SettingsUtils.SETTINGS_PACKAGE_NAME, ""))
            .isTrue()
        assertThat(controller.isAlwaysDiscoverable(SettingsUtils.SYSTEMUI_PACKAGE_NAME, ""))
            .isTrue()
        assertThat(controller.isAlwaysDiscoverable("other.package", "")).isFalse()
        assertThat(
                controller.isAlwaysDiscoverable(
                    SettingsUtils.SETTINGS_PACKAGE_NAME,
                    "com.android.settings.SEARCH_RESULT_TRAMPOLINE",
                )
            )
            .isFalse()
    }

    @Test
    fun isAlwaysDiscoverable_flagDisabled_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        assertThat(controller.isAlwaysDiscoverable(SettingsUtils.SETTINGS_PACKAGE_NAME, ""))
            .isFalse()
    }

    @Test
    fun hasAsyncUpdate_returnsTrue() {
        assertThat(controller.hasAsyncUpdate()).isTrue()
    }

    @Test
    fun getBackgroundWorkerClass_returnsBluetoothSwitchSliceWorker() {
        assertThat(controller.backgroundWorkerClass)
            .isEqualTo(BluetoothSwitchSliceWorker::class.java)
    }

    @Test
    fun setChecked_whenTurningOnOrOff_returnsFalseAndDoesNotCallEnableOrDisable() {
        mockAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_TURNING_ON }
        var result = controller.setChecked(true)
        assertThat(result).isFalse()
        verify(mockAdapter, never()).enable()

        mockAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_TURNING_OFF }
        result = controller.setChecked(false)
        assertThat(result).isFalse()
        verify(mockAdapter, never()).disable()
    }
}
