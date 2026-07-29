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
import android.content.Intent
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.Utils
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
class TopLevelBluetoothDashboardFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var fragment: TopLevelBluetoothDashboardFragment

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fragment = TopLevelBluetoothDashboardFragment()
    }

    @Test
    fun getMetricsCategory_returnsCorrectCategory() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.BLUETOOTH_FRAGMENT)
    }

    @Test
    fun getLogTag_returnsCorrectTag() {
        val method = TopLevelBluetoothDashboardFragment::class.java.getDeclaredMethod("getLogTag")
        method.isAccessible = true
        val tag = method.invoke(fragment) as String
        assertThat(tag).isEqualTo("TopLevelBluetoothDashboardFrag")
    }

    @Test
    fun getPreferenceScreenResId_returnsCorrectResId() {
        val method =
            TopLevelBluetoothDashboardFragment::class
                .java
                .getDeclaredMethod("getPreferenceScreenResId")
        method.isAccessible = true
        val resId = method.invoke(fragment) as Int
        assertThat(resId).isEqualTo(R.xml.top_level_bluetooth_screen)
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_flagDisabled_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")
        assertThat(fragment.isAlwaysDiscoverable(Utils.SETTINGS_PACKAGE_NAME, "some_action"))
            .isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_sliceAction_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val sliceAction = "com.android.settings.SEARCH_RESULT_TRAMPOLINE"
        assertThat(fragment.isAlwaysDiscoverable(Utils.SETTINGS_PACKAGE_NAME, sliceAction))
            .isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_callingPackageSettings_returnsTrue() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(fragment.isAlwaysDiscoverable(Utils.SETTINGS_PACKAGE_NAME, "some_action"))
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_callingPackageSystemUi_returnsTrue() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(fragment.isAlwaysDiscoverable(Utils.SYSTEMUI_PACKAGE_NAME, "some_action"))
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_otherCallingPackage_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(fragment.isAlwaysDiscoverable("com.example.otherapp", "some_action")).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun isAlwaysDiscoverable_nullCallingPackage_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        assertThat(fragment.isAlwaysDiscoverable(null, "some_action")).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onAttach_initializesPreferenceControllers() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        fragment.onAttach(activity)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun onStartAndOnStop_executesWithoutError() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val intent = Intent("android.settings.BLUETOOTH_SETTINGS")
        val activity = Robolectric.buildActivity(FragmentActivity::class.java, intent).setup().get()

        activity.supportFragmentManager.beginTransaction().add(fragment, null).commitNow()

        // Triggers onStart and onStop
        fragment.onStart()
        fragment.onStop()
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_flagDisabled_returnsEmpty() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val provider = TopLevelBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val res = provider.getXmlResourcesToIndex(context, true)
        assertThat(res == null || res.isEmpty()).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_flagAndSyspropEnabled_returnsCorrectXml() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val provider = TopLevelBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val res = provider.getXmlResourcesToIndex(context, true)
        assertThat(res).isNotNull()
        assertThat(res).isNotEmpty()
        assertThat(res!![0].xmlResId).isEqualTo(R.xml.top_level_bluetooth_screen)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun searchIndexProvider_syspropDisabled_returnsEmpty() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")
        val provider = TopLevelBluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
        val res = provider.getXmlResourcesToIndex(context, true)
        assertThat(res == null || res.isEmpty()).isTrue()
    }
}
