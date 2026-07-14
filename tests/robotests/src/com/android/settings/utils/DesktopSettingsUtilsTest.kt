/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.utils

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class DesktopSettingsUtilsTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private lateinit var mContext: Context

    @Before
    fun setUp() {
        mContext = RuntimeEnvironment.application
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldShowTopLevelDeviceCategory_flagOnAndConfigTrue_returnsTrue() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldShowTopLevelDeviceCategory(mContext)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldShowTopLevelDeviceCategory_flagOffAndConfigTrue_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldShowTopLevelDeviceCategory(mContext)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldShowTopLevelDeviceCategory_flagOnAndConfigFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_device_category,
            false,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelDeviceCategory(mContext)).isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldShowTopLevelDeviceCategory_flagOffAndConfigFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_device_category,
            false,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelDeviceCategory(mContext)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_TOP_LEVEL_BLUETOOTH)
    fun shouldShowTopLevelBluetoothCategory_flagOnAndConfigTrue_returnsTrue() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_bluetooth_category,
            true,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelBluetoothCategory(mContext)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_TOP_LEVEL_BLUETOOTH)
    fun shouldShowTopLevelBluetoothCategory_flagOffAndConfigTrue_returnsFalse() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_bluetooth_category,
            true,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelBluetoothCategory(mContext)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_TOP_LEVEL_BLUETOOTH)
    fun shouldShowTopLevelBluetoothCategory_flagOnAndConfigFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_bluetooth_category,
            false,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelBluetoothCategory(mContext)).isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_TOP_LEVEL_BLUETOOTH)
    fun shouldShowTopLevelBluetoothCategory_flagOffAndConfigFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(
            R.bool.config_show_top_level_bluetooth_category,
            false,
        )

        assertThat(DesktopSettingsUtils.shouldShowTopLevelBluetoothCategory(mContext)).isFalse()
    }

    @Test
    fun shouldShowDesktopSettingsReorg_flagOnAndConfigTrue_returnsTrue() {
        mSetFlagsRule.enableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
        SettingsShadowResources.overrideResource(R.bool.config_show_desktop_settings_reorg, true)

        assertThat(DesktopSettingsUtils.shouldShowDesktopSettingsReorg(mContext)).isTrue()
    }

    @Test
    fun shouldShowDesktopSettingsReorg_flagOffAndConfigTrue_returnsFalse() {
        mSetFlagsRule.disableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
        SettingsShadowResources.overrideResource(R.bool.config_show_desktop_settings_reorg, true)

        assertThat(DesktopSettingsUtils.shouldShowDesktopSettingsReorg(mContext)).isFalse()
    }

    @Test
    fun shouldShowDesktopSettingsReorg_flagOnAndConfigFalse_returnsFalse() {
        mSetFlagsRule.enableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
        SettingsShadowResources.overrideResource(R.bool.config_show_desktop_settings_reorg, false)

        assertThat(DesktopSettingsUtils.shouldShowDesktopSettingsReorg(mContext)).isFalse()
    }

    @Test
    fun shouldShowDesktopSettingsReorg_flagOffAndConfigFalse_returnsFalse() {
        mSetFlagsRule.disableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
        SettingsShadowResources.overrideResource(R.bool.config_show_desktop_settings_reorg, false)

        assertThat(DesktopSettingsUtils.shouldShowDesktopSettingsReorg(mContext)).isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_MOVE_PRINT_SETTINGS_TO_DEVICE_ACCESSORIES,
        Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY,
    )
    fun shouldMovePrintSettingsToDeviceAccessories_flagOnAndShowDeviceCategoryTrue_returnsTrue() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldMovePrintSettingsToDeviceAccessories(mContext))
            .isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_MOVE_PRINT_SETTINGS_TO_DEVICE_ACCESSORIES)
    @EnableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldMovePrintSettingsToDeviceAccessories_flagOffAndShowDeviceCategoryTrue_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldMovePrintSettingsToDeviceAccessories(mContext))
            .isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_MOVE_PRINT_SETTINGS_TO_DEVICE_ACCESSORIES)
    @DisableFlags(Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY)
    fun shouldMovePrintSettingsToDeviceAccessories_flagOnAndShowDeviceCategoryFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldMovePrintSettingsToDeviceAccessories(mContext))
            .isFalse()
    }

    @Test
    @DisableFlags(
        Flags.FLAG_MOVE_PRINT_SETTINGS_TO_DEVICE_ACCESSORIES,
        Flags.FLAG_SHOW_TOP_LEVEL_DEVICE_CATEGORY,
    )
    fun shouldMovePrintSettingsToDeviceAccessories_flagOffAndShowDeviceCategoryFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_top_level_device_category, true)

        assertThat(DesktopSettingsUtils.shouldMovePrintSettingsToDeviceAccessories(mContext))
            .isFalse()
    }
}
