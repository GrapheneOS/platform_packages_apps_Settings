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

package com.android.settings.utils

import android.content.Context
import android.os.SystemProperties
import com.android.settings.R
import com.android.settings.flags.Flags

class DesktopSettingsUtils {
    companion object {
        /** Returns true if the desktop settings reorg is enabled via flag and sysprop. */
        @JvmStatic
        fun isDesktopSettingsReorgEnabled(): Boolean {
            return Flags.desktopSettingsReorg() &&
                SystemProperties.getBoolean("settings.bluetooth.top_level_bluetooth.enabled", false)
        }

        /** Returns true if the top-level device category should be shown. */
        @JvmStatic
        fun shouldShowTopLevelDeviceCategory(context: Context): Boolean {
            return Flags.showTopLevelDeviceCategory() &&
                context.resources.getBoolean(R.bool.config_show_top_level_device_category)
        }

        /** Returns true if external display settings should be shown. */
        @JvmStatic
        fun shouldShowExternalDisplaySettings(context: Context): Boolean {
            return shouldShowTopLevelDeviceCategory(context) || Flags.connectWirelessDisplay()
        }

        /**
         * Returns true if the reorganized Connected Devices and Device & accessories categories
         * should be shown.
         */
        @JvmStatic
        fun shouldShowDesktopSettingsReorg(context: Context): Boolean {
            return Flags.desktopSettingsReorg() &&
                context.resources.getBoolean(R.bool.config_show_desktop_settings_reorg)
        }

        /** Returns true if the print settings should be moved to device & accessories. */
        @JvmStatic
        fun shouldMovePrintSettingsToDeviceAccessories(context: Context): Boolean {
            return Flags.movePrintSettingsToDeviceAccessories() &&
                shouldShowTopLevelDeviceCategory(context)
        }
    }
}
