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

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.os.Bundle
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import androidx.annotation.RequiresPermission
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settingslib.widget.SettingsThemeHelper

class BluetoothPairingDeviceInfoDialog : FragmentActivity() {
    @RequiresPermission(Manifest.permission.BROADCAST_CLOSE_SYSTEM_DIALOGS)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SettingsThemeHelper.isExpressiveTheme(this)) {
            setTheme(R.style.Transparent_Expressive)
        }
        window.addSystemFlags(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
        val device =
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (device == null) {
            finish()
            return
        }

        if (supportFragmentManager.findFragmentByTag(FRAGMENT_TAG) == null) {
            BluetoothPairingDeviceInfoDialogFragment.newInstance(device)
                .show(supportFragmentManager, FRAGMENT_TAG)
        }
        closeSystemDialogs()
    }

    companion object {
        const val FRAGMENT_TAG = "BTPairingDeviceInfoFrg"
    }
}
