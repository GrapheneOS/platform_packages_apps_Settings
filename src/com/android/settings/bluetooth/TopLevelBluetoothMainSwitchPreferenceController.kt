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
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.text.TextUtils
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.Utils as SettingsUtils
import com.android.settings.core.TogglePreferenceController
import com.android.settings.password.PasswordUtils
import com.android.settings.slices.SliceBackgroundWorker
import com.android.settings.utils.DesktopSettingsUtils
import com.android.settingslib.widget.MainSwitchPreference

// LINT.IfChange
class TopLevelBluetoothMainSwitchPreferenceController(context: Context, preferenceKey: String) :
    TogglePreferenceController(context, preferenceKey), DefaultLifecycleObserver {

    @VisibleForTesting
    var bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    @VisibleForTesting var preference: MainSwitchPreference? = null

    @VisibleForTesting var alwaysDiscoverable: AlwaysDiscoverable? = null

    @VisibleForTesting var isAlwaysDiscoverable: Boolean = false

    @VisibleForTesting
    val bluetoothStateIntentFilter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)

    @VisibleForTesting
    var receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                handleStateChanged(state)
            }
        }

    override fun getAvailabilityStatus(): Int =
        if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) AVAILABLE
        else CONDITIONALLY_UNAVAILABLE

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
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        this.preference?.isChecked = isChecked
    }

    override fun isChecked(): Boolean = bluetoothAdapter?.isEnabled == true

    override fun setChecked(isChecked: Boolean): Boolean {
        val adapter = bluetoothAdapter ?: return false
        when (adapter.state) {
            BluetoothAdapter.STATE_TURNING_ON,
            BluetoothAdapter.STATE_TURNING_OFF -> return false
        }
        return if (isChecked) adapter.enable() else adapter.disable()
    }

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_bluetooth

    override fun hasAsyncUpdate(): Boolean = true

    override fun getBackgroundWorkerClass(): Class<out SliceBackgroundWorker<*>>? =
        BluetoothSwitchSliceWorker::class.java

    @VisibleForTesting
    fun handleStateChanged(state: Int) {
        when (state) {
            BluetoothAdapter.STATE_TURNING_ON,
            BluetoothAdapter.STATE_TURNING_OFF -> {
                preference?.isEnabled = false
            }
            BluetoothAdapter.STATE_ON -> {
                preference?.isEnabled = true
                preference?.isChecked = true
            }
            BluetoothAdapter.STATE_OFF -> {
                preference?.isEnabled = true
                preference?.isChecked = false
            }
            else -> {}
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        mContext.registerReceiver(receiver, bluetoothStateIntentFilter, Context.RECEIVER_EXPORTED)
        alwaysDiscoverable?.start()
        handleStateChanged(bluetoothAdapter?.state ?: BluetoothAdapter.STATE_OFF)
    }

    override fun onStop(owner: LifecycleOwner) {
        mContext.unregisterReceiver(receiver)
        alwaysDiscoverable?.stop()
    }

    @VisibleForTesting
    fun isAlwaysDiscoverable(callingAppPackageName: String?, action: String?): Boolean {
        Log.i(TAG, "Main Switch Always Discoverable: $callingAppPackageName, $action")
        if (!DesktopSettingsUtils.isDesktopSettingsReorgEnabled()) {
            return false
        }
        return if (TextUtils.equals(SLICE_ACTION, action)) false
        else
            TextUtils.equals(SettingsUtils.SETTINGS_PACKAGE_NAME, callingAppPackageName) ||
                TextUtils.equals(SettingsUtils.SYSTEMUI_PACKAGE_NAME, callingAppPackageName)
    }

    companion object {
        private const val TAG = "TopLevelBtMainSwitchPref"
        private const val SLICE_ACTION = "com.android.settings.SEARCH_RESULT_TRAMPOLINE"
    }
}
// LINT.ThenChange(top_level_bluetooth_screen.xml)
