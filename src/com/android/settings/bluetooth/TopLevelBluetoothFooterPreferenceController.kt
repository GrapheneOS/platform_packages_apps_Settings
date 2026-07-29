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

import android.app.Activity
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.text.BidiFormatter
import android.text.TextUtils
import android.util.Log
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.Utils as SettingsUtils
import com.android.settings.core.BasePreferenceController
import com.android.settings.core.SubSettingLauncher
import com.android.settings.location.BluetoothScanningFragment
import com.android.settings.password.PasswordUtils
import com.android.settings.utils.DesktopSettingsUtils
import com.android.settingslib.widget.FooterPreference

/** Controller to show and update footer preference on the top-level Bluetooth settings page. */
class TopLevelBluetoothFooterPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey),
    DefaultLifecycleObserver,
    View.OnClickListener {

    @VisibleForTesting
    var bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    @VisibleForTesting var preference: FooterPreference? = null

    @VisibleForTesting var alwaysDiscoverable: AlwaysDiscoverable? = null

    @VisibleForTesting var isAlwaysDiscoverable: Boolean = false

    @VisibleForTesting
    val bluetoothStateIntentFilter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)

    @VisibleForTesting
    val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                    val state =
                        intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    updateFooterPreference(state)
                }
            }
        }

    override fun getAvailabilityStatus(): Int =
        if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
            AVAILABLE_UNSEARCHABLE
        else UNSUPPORTED_ON_DEVICE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)

        val activity = mContext as? Activity
        val callingAppPackageName = activity?.let {
            PasswordUtils.getCallingAppPackageName(it.activityToken)
        }
        val action = activity?.intent?.action ?: ""
        isAlwaysDiscoverable = isAlwaysDiscoverable(callingAppPackageName, action)
        if (isAlwaysDiscoverable) {
            alwaysDiscoverable = AlwaysDiscoverable(mContext)
        }

        updateFooterPreference(bluetoothAdapter?.state ?: BluetoothAdapter.STATE_OFF)
    }

    override fun onStart(owner: LifecycleOwner) {
        mContext.registerReceiver(receiver, bluetoothStateIntentFilter, Context.RECEIVER_EXPORTED)
        alwaysDiscoverable?.start()
        updateFooterPreference(bluetoothAdapter?.state ?: BluetoothAdapter.STATE_OFF)
    }

    override fun onStop(owner: LifecycleOwner) {
        mContext.unregisterReceiver(receiver)
        alwaysDiscoverable?.stop()
    }

    override fun onClick(v: View?) {
        SubSettingLauncher(mContext)
            .setDestination(BluetoothScanningFragment::class.java.name)
            .setSourceMetricsCategory(SettingsEnums.BLUETOOTH_FRAGMENT)
            .launch()
    }

    @VisibleForTesting
    fun updateFooterPreference(bluetoothState: Int) {
        val footer = preference ?: return
        if (bluetoothState == BluetoothAdapter.STATE_ON) {
            val deviceTitle = getPreferenceTitle()
            if (!TextUtils.isEmpty(deviceTitle)) {
                footer.title = deviceTitle
            } else {
                footer.setTitle(R.string.bluetooth_off_footer)
            }
            footer.setLearnMoreText("")
            footer.setLearnMoreAction(null)
        } else {
            if (Utils.isBluetoothScanningEnabled(mContext)) {
                if (isAutoOnFeatureAvailable()) {
                    footer.setTitle(R.string.bluetooth_scanning_on_info_message_auto_on_available)
                } else {
                    footer.setTitle(R.string.bluetooth_scanning_on_info_message)
                }
                footer.setLearnMoreText(mContext.getString(R.string.bluetooth_scan_change))
                footer.setLearnMoreAction { onClick(it) }
            } else {
                if (isAutoOnFeatureAvailable()) {
                    footer.setTitle(R.string.bluetooth_empty_list_bluetooth_off_auto_on_available)
                } else {
                    footer.setTitle(R.string.bluetooth_empty_list_bluetooth_off)
                }
                footer.setLearnMoreText("")
                footer.setLearnMoreAction(null)
            }
        }
    }

    @VisibleForTesting
    fun getPreferenceTitle(): CharSequence? {
        val deviceName = bluetoothAdapter?.name
        if (TextUtils.isEmpty(deviceName)) {
            return null
        }
        return TextUtils.expandTemplate(
            mContext.getText(R.string.bluetooth_device_name_summary),
            BidiFormatter.getInstance().unicodeWrap(deviceName),
        )
    }

    @VisibleForTesting
    fun isAutoOnFeatureAvailable(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return try {
            adapter.isAutoOnSupported
        } catch (e: Exception) {
            Log.e(TAG, "Error calling isAutoOnFeatureAvailable()", e)
            false
        }
    }

    @VisibleForTesting
    fun isAlwaysDiscoverable(callingAppPackageName: String?, action: String?): Boolean {
        if (!DesktopSettingsUtils.isDesktopSettingsReorgEnabled()) {
            return false
        }
        return if (TextUtils.equals(SLICE_ACTION, action)) false
        else
            TextUtils.equals(SettingsUtils.SETTINGS_PACKAGE_NAME, callingAppPackageName) ||
                TextUtils.equals(SettingsUtils.SYSTEMUI_PACKAGE_NAME, callingAppPackageName)
    }

    companion object {
        private const val TAG = "TopLevelBtFooterPref"
        private const val SLICE_ACTION = "com.android.settings.SEARCH_RESULT_TRAMPOLINE"
    }
}
