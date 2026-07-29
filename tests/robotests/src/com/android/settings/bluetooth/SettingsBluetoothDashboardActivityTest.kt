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

import android.content.Intent
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import com.android.settings.Settings
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class])
class SettingsBluetoothDashboardActivityTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var activity: Settings.BluetoothDashboardActivity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Settings.BluetoothDashboardActivity::class.java).get()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getInitialFragmentName_flagAndSyspropEnabled_returnsTopLevelBluetoothDashboardFragment() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val fragmentName = activity.getInitialFragmentName(Intent())

        assertThat(fragmentName).isEqualTo(TopLevelBluetoothDashboardFragment::class.java.name)
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getInitialFragmentName_flagDisabled_returnsSuperFragmentName() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val fragmentName = activity.getInitialFragmentName(Intent())

        assertThat(fragmentName).isNotEqualTo(TopLevelBluetoothDashboardFragment::class.java.name)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getInitialFragmentName_syspropDisabled_returnsSuperFragmentName() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        val fragmentName = activity.getInitialFragmentName(Intent())

        assertThat(fragmentName).isNotEqualTo(TopLevelBluetoothDashboardFragment::class.java.name)
    }

    @Test
    fun instantiateInnerActivities_instantiatesSuccessfully() {
        val desktopActivity = Settings.BluetoothSettingsDesktopActivity()
        assertThat(desktopActivity).isNotNull()

        val previouslyConnectedActivity = Settings.PreviouslyBluetoothConnectedDeviceActivity()
        assertThat(previouslyConnectedActivity).isNotNull()
    }
}
