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

import android.app.settings.SettingsEnums
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class])
class PreviouslyConnectedDeviceBluetoothDashboardFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var fragment: PreviouslyConnectedDeviceBluetoothDashboardFragment

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fragment = PreviouslyConnectedDeviceBluetoothDashboardFragment()
    }

    @Test
    fun getMetricsCategory_returnsCorrectCategory() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.PREVIOUSLY_CONNECTED_DEVICES)
    }

    @Test
    fun getPreferenceScreenResId_returnsCorrectXml() {
        val method =
            DashboardFragment::class.java.getDeclaredMethod("getPreferenceScreenResId").apply {
                isAccessible = true
            }
        val resId = method.invoke(fragment) as Int
        assertThat(resId).isEqualTo(R.xml.previously_connected_bluetooth_devices_desktop)
    }

    @Test
    fun getLogTag_returnsCorrectTag() {
        val method =
            DashboardFragment::class.java.getDeclaredMethod("getLogTag").apply {
                isAccessible = true
            }
        val logTag = method.invoke(fragment) as String
        assertThat(logTag).isEqualTo("PreConnectedDeviceFrag")
    }

    @Test
    fun onAttach_initsSavedDeviceBluetoothGroupController() {
        fragment.onAttach(context)
        val useMethod =
            DashboardFragment::class.java.getDeclaredMethod("use", Class::class.java).apply {
                isAccessible = true
            }
        val controller = useMethod.invoke(fragment, SavedDeviceBluetoothGroupController::class.java)
        assertThat(controller).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_flagDisabled_returnsNonIndexableKeys() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val provider =
            PreviouslyConnectedDeviceBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val keys = provider.getNonIndexableKeys(context)
        assertThat(keys).isNotEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_flagAndSyspropEnabled_returnsCorrectXml() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val provider =
            PreviouslyConnectedDeviceBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val res = provider.getXmlResourcesToIndex(context, true)
        assertThat(res).isNotNull()
        assertThat(res).isNotEmpty()
        assertThat(res!![0].xmlResId)
            .isEqualTo(R.xml.previously_connected_bluetooth_devices_desktop)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_syspropDisabled_returnsNonIndexableKeys() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")
        val provider =
            PreviouslyConnectedDeviceBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val keys = provider.getNonIndexableKeys(context)
        assertThat(keys).isNotEmpty()
    }
}
