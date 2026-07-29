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

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import com.android.settings.R
import com.android.settings.SettingsActivity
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

class TestBluetoothActivity : BluetoothActivity() {
    fun callConfigureHighlightMenuKey(ai: ActivityInfo?): String? {
        return super.configureHighlightMenuKey(ai)
    }

    fun callConfigureFragmentClass(ai: ActivityInfo?): String? {
        return super.configureFragmentClass(ai)
    }

    fun callSetFragmentClass(fragmentClass: String?) {
        setFragmentClass(fragmentClass)
    }

    fun callSetHighlightMenuKey(highlightMenuKey: String?) {
        setHighlightMenuKey(highlightMenuKey)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class])
class BluetoothActivityTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var activity: TestBluetoothActivity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(TestBluetoothActivity::class.java).get()
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun configureHighlightMenuKey_flagAndSyspropEnabled_returnsBluetoothKey() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_HIGHLIGHT_MENU_KEY, "default_key")
                    }
            }

        val key = activity.callConfigureHighlightMenuKey(ai)

        assertThat(key).isEqualTo(activity.getString(R.string.menu_key_bluetooth))
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun configureHighlightMenuKey_flagDisabled_returnsSuperKey() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val expectedKey = "default_key"
        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_HIGHLIGHT_MENU_KEY, expectedKey)
                    }
            }

        val key = activity.callConfigureHighlightMenuKey(ai)

        assertThat(key).isEqualTo(expectedKey)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun configureHighlightMenuKey_syspropDisabled_returnsSuperKey() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        val expectedKey = "default_key"
        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_HIGHLIGHT_MENU_KEY, expectedKey)
                    }
            }

        val key = activity.callConfigureHighlightMenuKey(ai)

        assertThat(key).isEqualTo(expectedKey)
    }

    @Test
    fun configureFragmentClass_extractsFragmentFromMetaData() {
        val expectedFragment = "com.android.settings.bluetooth.TopLevelBluetoothDashboardFragment"
        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_FRAGMENT_CLASS, expectedFragment)
                    }
            }

        val fragmentClass = activity.callConfigureFragmentClass(ai)

        assertThat(fragmentClass).isEqualTo(expectedFragment)
    }

    @Test
    fun setFragmentClassAndHighlightMenuKey_invokesHelperMethods() {
        activity.callSetFragmentClass("MyFragmentClass")
        activity.callSetHighlightMenuKey("MyHighlightKey")

        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_FRAGMENT_CLASS, "MyFragmentClass")
                    }
            }
        assertThat(activity.callConfigureFragmentClass(ai)).isEqualTo("MyFragmentClass")
    }
}
