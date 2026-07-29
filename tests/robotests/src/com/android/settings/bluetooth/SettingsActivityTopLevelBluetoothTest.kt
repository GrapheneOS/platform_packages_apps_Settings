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
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.Settings
import com.android.settings.SettingsActivity
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowStorageManager
import org.robolectric.shadows.ShadowSystemProperties
import org.robolectric.shadows.ShadowUserManager

class TestSettingsActivity : SettingsActivity() {
    fun runDoUpdateTilesList() {
        try {
            val method = SettingsActivity::class.java.getDeclaredMethod("doUpdateTilesList")
            method.isAccessible = true
            method.invoke(this)
        } catch (e: Exception) {
            // Ignore downstream NPE from Utils.isBandwidthControlEnabled
        }
    }

    public override fun configureFragmentClass(ai: ActivityInfo): String? {
        return super.configureFragmentClass(ai)
    }

    public override fun configureHighlightMenuKey(ai: ActivityInfo): String? {
        return super.configureHighlightMenuKey(ai)
    }

    public fun callSetFragmentClass(fragmentClassName: String?) {
        setFragmentClass(fragmentClassName)
    }

    public fun callSetHighlightMenuKey(highlightMenuKey: String?) {
        setHighlightMenuKey(highlightMenuKey)
    }

    fun getTestFragmentClass(): String? {
        val field = SettingsActivity::class.java.getDeclaredField("mFragmentClass")
        field.isAccessible = true
        return field.get(this) as? String
    }

    fun getTestHighlightMenuKey(): String? {
        val field = SettingsActivity::class.java.getDeclaredField("mHighlightMenuKey")
        field.isAccessible = true
        return field.get(this) as? String
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [
            ShadowSystemProperties::class,
            ShadowApplicationPackageManager::class,
            ShadowStorageManager::class,
            ShadowUserManager::class,
        ]
)
class SettingsActivityTopLevelBluetoothTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var packageManager: ShadowApplicationPackageManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        packageManager = shadowOf(context.packageManager) as ShadowApplicationPackageManager
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateHeaderList_topLevelBluetoothEnabled_enablesDesktopAndDisablesLegacy() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.runDoUpdateTilesList()

        val legacyComponent = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val desktopComponent =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)

        assertThat(context.packageManager.getComponentEnabledSetting(desktopComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(context.packageManager.getComponentEnabledSetting(legacyComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateHeaderList_topLevelBluetoothDisabled_enablesLegacyAndDisablesDesktop() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.runDoUpdateTilesList()

        val legacyComponent = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val desktopComponent =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)

        assertThat(context.packageManager.getComponentEnabledSetting(legacyComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(context.packageManager.getComponentEnabledSetting(desktopComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateHeaderList_syspropDisabled_enablesLegacyAndDisablesDesktop() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.runDoUpdateTilesList()

        val legacyComponent = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val desktopComponent =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)

        assertThat(context.packageManager.getComponentEnabledSetting(legacyComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(context.packageManager.getComponentEnabledSetting(desktopComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateHeaderList_noBluetoothFeature_disablesBothLegacyAndDesktop() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)

        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.runDoUpdateTilesList()

        val legacyComponent = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val desktopComponent =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)

        assertThat(context.packageManager.getComponentEnabledSetting(legacyComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        assertThat(context.packageManager.getComponentEnabledSetting(desktopComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateHeaderList_nonAdminUser_enablesDesktopAndDisablesLegacy() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        val userManager = shadowOf(context.getSystemService(UserManager::class.java))
        userManager.setIsAdminUser(false)

        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.runDoUpdateTilesList()

        val legacyComponent = ComponentName(context, Settings.BluetoothSettingsActivity::class.java)
        val desktopComponent =
            ComponentName(context, Settings.BluetoothSettingsDesktopActivity::class.java)

        assertThat(context.packageManager.getComponentEnabledSetting(desktopComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        assertThat(context.packageManager.getComponentEnabledSetting(legacyComponent))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    @Test
    fun configureFragmentClass_returnsFragmentClassFromMetaData() {
        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_FRAGMENT_CLASS, "TestFragment")
                    }
            }
        assertThat(activity.configureFragmentClass(ai)).isEqualTo("TestFragment")
    }

    @Test
    fun configureHighlightMenuKey_returnsHighlightMenuKeyFromMetaData() {
        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        val ai =
            ActivityInfo().apply {
                metaData =
                    Bundle().apply {
                        putString(SettingsActivity.META_DATA_KEY_HIGHLIGHT_MENU_KEY, "TestKey")
                    }
            }
        assertThat(activity.configureHighlightMenuKey(ai)).isEqualTo("TestKey")
    }

    @Test
    fun setFragmentClassAndHighlightMenuKey_setsFieldsCorrectly() {
        val activity = Robolectric.buildActivity(TestSettingsActivity::class.java).create().get()
        activity.callSetFragmentClass("MyFragmentClass")
        activity.callSetHighlightMenuKey("MyHighlightMenuKey")
        assertThat(activity.getTestFragmentClass()).isEqualTo("MyFragmentClass")
        assertThat(activity.getTestHighlightMenuKey()).isEqualTo("MyHighlightMenuKey")
    }
}
