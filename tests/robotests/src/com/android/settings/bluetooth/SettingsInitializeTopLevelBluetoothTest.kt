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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.Settings
import com.android.settings.SettingsInitialize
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
class SettingsInitializeTopLevelBluetoothTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var packageManager: PackageManager
    private lateinit var settingsInitialize: SettingsInitialize

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        packageManager = context.packageManager
        settingsInitialize = SettingsInitialize()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onReceive_topLevelBluetoothEnabled_enablesDesktopActivityAndDisablesLegacy() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        settingsInitialize.onReceive(context, Intent(Intent.ACTION_USER_INITIALIZE))

        val desktopActivity =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)
        val previouslyConnectedActivity =
            ComponentName(context, Settings.PreviouslyBluetoothConnectedDeviceActivity::class.java)
        val legacyActivity = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val legacyAlias =
            ComponentName(
                "com.android.settings",
                "com.android.settings.bluetooth.BluetoothSettings",
            )

        assertThat(packageManager.getComponentEnabledSetting(desktopActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(packageManager.getComponentEnabledSetting(previouslyConnectedActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyAlias))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onReceive_flagDisabled_disablesDesktopActivityAndEnablesLegacy() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        settingsInitialize.onReceive(context, Intent(Intent.ACTION_USER_INITIALIZE))

        val desktopActivity =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)
        val previouslyConnectedActivity =
            ComponentName(context, Settings.PreviouslyBluetoothConnectedDeviceActivity::class.java)
        val legacyActivity = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val legacyAlias =
            ComponentName(
                "com.android.settings",
                "com.android.settings.bluetooth.BluetoothSettings",
            )

        assertThat(packageManager.getComponentEnabledSetting(desktopActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(packageManager.getComponentEnabledSetting(previouslyConnectedActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyAlias))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onReceive_syspropDisabled_disablesDesktopActivityAndEnablesLegacy() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        settingsInitialize.onReceive(context, Intent(Intent.ACTION_USER_INITIALIZE))

        val desktopActivity =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)
        val previouslyConnectedActivity =
            ComponentName(context, Settings.PreviouslyBluetoothConnectedDeviceActivity::class.java)
        val legacyActivity = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val legacyAlias =
            ComponentName(
                "com.android.settings",
                "com.android.settings.bluetooth.BluetoothSettings",
            )

        assertThat(packageManager.getComponentEnabledSetting(desktopActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(packageManager.getComponentEnabledSetting(previouslyConnectedActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyActivity))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(packageManager.getComponentEnabledSetting(legacyAlias))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
    }
}
