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

package com.android.settings.core.gateway

import com.android.settings.Settings
import com.android.settings.bluetooth.PreviouslyConnectedDeviceBluetoothDashboardFragment
import com.android.settings.bluetooth.TopLevelBluetoothDashboardFragment
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsGatewayTopLevelBluetoothTest {

    @Test
    fun entryFragments_containsTopLevelBluetoothFragment() {
        assertThat(SettingsGateway.ENTRY_FRAGMENTS)
            .asList()
            .contains(TopLevelBluetoothDashboardFragment::class.java.name)
    }

    @Test
    fun entryFragments_containsPreviouslyConnectedDeviceBluetoothDashboardFragment() {
        assertThat(SettingsGateway.ENTRY_FRAGMENTS)
            .asList()
            .contains(PreviouslyConnectedDeviceBluetoothDashboardFragment::class.java.name)
    }

    @Test
    fun settingsForRestricted_containsBluetoothSettingsDesktopActivity() {
        assertThat(SettingsGateway.SETTINGS_FOR_RESTRICTED)
            .asList()
            .contains(Settings.BluetoothSettingsDesktopActivity::class.java.name)
    }
}
