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

package com.android.settings.device

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbPortStatus
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.connecteddevice.usb.ConnectedUsbDeviceUpdater
import com.android.settings.connecteddevice.usb.UsbBackend
import com.android.settings.connecteddevice.usb.UsbConnectionBroadcastReceiver
import com.android.settings.core.BasePreferenceController
import com.android.settings.utils.DesktopSettingsUtils

/** Controller dedicated to managing the USB preference entry in the Device & accessories page. */
class DeviceUsbPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey), DefaultLifecycleObserver {

    companion object {
        private const val TAG = "DeviceUsbPrefCtrl"
    }

    @VisibleForTesting var preference: Preference? = null

    @VisibleForTesting
    var usbBackend: UsbBackend? = null
        get() {
            if (field == null) {
                field = UsbBackend(mContext)
            }
            return field
        }

    @VisibleForTesting
    var usbReceiver: UsbConnectionBroadcastReceiver? = null
        get() {
            if (field == null) {
                field =
                    UsbConnectionBroadcastReceiver(
                        mContext,
                        { connected, functions, powerRole, dataRole, _ ->
                            Log.d(
                                TAG,
                                "onUsbConnectionChanged: connected=$connected, functions=$functions",
                            )
                            refreshSummary(connected, functions, powerRole, dataRole)
                        },
                        usbBackend!!,
                    )
            }
            return field
        }

    private var isListening: Boolean = false

    override fun getAvailabilityStatus(): Int {
        if (!DesktopSettingsUtils.isDesktopSettingsReorgEnabled()) {
            Log.d(TAG, "getAvailabilityStatus: UNSUPPORTED_ON_DEVICE (desktop reorg disabled)")
            return UNSUPPORTED_ON_DEVICE
        }
        val hasFeature =
            mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_ACCESSORY) ||
                mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST) ||
                (android.hardware.usb.flags.Flags.enableFeatureUsbDevice() &&
                    mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_DEVICE))
        val status = if (hasFeature) AVAILABLE else UNSUPPORTED_ON_DEVICE
        Log.d(TAG, "getAvailabilityStatus: status=$status, hasFeature=$hasFeature")
        return status
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
        Log.d(TAG, "displayPreference: key=$preferenceKey, preferenceFound=${preference != null}")
    }

    override fun onStart(owner: LifecycleOwner) {
        Log.d(TAG, "onStart called: isAvailable=$isAvailable, isListening=$isListening")
        if (isAvailable && !isListening) {
            usbReceiver?.register()
            isListening = true
            Log.d(TAG, "usbReceiver.register() executed")
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        Log.d(TAG, "onStop called: isListening=$isListening")
        if (isListening) {
            usbReceiver?.unregister()
            isListening = false
            Log.d(TAG, "usbReceiver.unregister() executed")
        }
    }

    @VisibleForTesting
    fun refreshSummary(connected: Boolean, functions: Long, powerRole: Int, dataRole: Int) {
        Log.d(TAG, "refreshSummary: preference=${preference?.key}, connected=$connected")
        preference?.let { pref ->
            if (connected) {
                val effectiveFunctions =
                    if (dataRole == UsbPortStatus.DATA_ROLE_DEVICE) functions
                    else UsbManager.FUNCTION_NONE
                val summaryRes = ConnectedUsbDeviceUpdater.getSummary(effectiveFunctions, powerRole)
                pref.setSummary(summaryRes)
            } else {
                pref.setSummary(R.string.disconnected)
            }
        }
    }
}
