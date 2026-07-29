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
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.utils.DesktopSettingsUtils

/** Base activity for bluetooth settings that dynamically manages sidebar highlighting. */
open class BluetoothActivity : SettingsActivity() {
    /**
     * Configures the highlight menu key for Bluetooth settings.
     *
     * For Desktop form factor, if the top-level Bluetooth category is enabled, we highlight the
     * custom Bluetooth menu item instead of the default Connected Devices menu item.
     */
    override fun configureHighlightMenuKey(ai: ActivityInfo?): String? {
        return if (DesktopSettingsUtils.isDesktopSettingsReorgEnabled()) {
            getString(R.string.menu_key_bluetooth)
        } else {
            super.configureHighlightMenuKey(ai)
        }
    }
}
