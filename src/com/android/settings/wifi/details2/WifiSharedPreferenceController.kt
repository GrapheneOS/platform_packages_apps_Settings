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

package com.android.settings.wifi.details2

import android.content.Context
import android.content.DialogInterface
import android.net.wifi.WifiConfiguration
import android.os.Bundle
import android.text.TextUtils
import androidx.appcompat.app.AlertDialog
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.core.TogglePreferenceController
import com.android.settings.wifi.WifiUtils
import com.android.settings.wifi.details.WifiNetworkDetailsFragment
import com.android.settings.wifi.helper.SavedWifiHelper
import com.android.wifitrackerlib.WifiEntry

class WifiSharedPreferenceController(
    context: Context,
    preferenceKey: String,
    private val savedWifiHelper: SavedWifiHelper,
    private val wifiEntry: WifiEntry,
) : TogglePreferenceController(context, preferenceKey) {

    override fun getAvailabilityStatus(): Int {
        return if (WifiUtils.isWifiMultiuserEnabled()) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun isChecked(): Boolean {
        return wifiEntry.isSharedWithOtherUsers()
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        val matchingWifiEntry: WifiEntry? = getMatchingWifiEntry(isChecked)
        val matchingWifiConfiguration: WifiConfiguration? =
            matchingWifiEntry?.getWifiConfiguration()
        if (matchingWifiEntry != null && matchingWifiConfiguration != null) {
            showAlertDialog(matchingWifiEntry, matchingWifiConfiguration)
            return true
        }

        wifiEntry.setSharedWithOtherUsers(isChecked)
        return true
    }

    override fun getSliceHighlightMenuRes(): Int {
        return R.string.menu_key_network
    }

    private fun showAlertDialog(
        matchingWifiEntry: WifiEntry,
        matchingWifiConfiguration: WifiConfiguration,
    ) {
        val ssid = matchingWifiEntry.ssid
        if (ssid.isNullOrEmpty()) {
            return
        }

        val shared = matchingWifiConfiguration.shared
        val key = matchingWifiEntry.getKey()
        val title =
            if (shared) mContext.getString(R.string.wifi_share_conflict_dialog_title)
            else mContext.getString(R.string.wifi_private_conflict_dialog_title)
        val message =
            if (shared) mContext.getString(R.string.wifi_share_conflict_dialog_message, ssid)
            else mContext.getString(R.string.wifi_private_conflict_dialog_message, ssid)
        AlertDialog.Builder(mContext)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(mContext.getString(R.string.wifi_conflict_dialog_switch)) {
                dialog: DialogInterface,
                which: Int ->
                if (wifiEntry.connectedState == WifiEntry.CONNECTED_STATE_CONNECTED) {
                    matchingWifiEntry.connect(null)
                }
                launchNetworkDetailsPage(mContext, key, metricsCategory)
                (mContext as? android.app.Activity)?.finish()
            }
            .setNegativeButton(mContext.getString(R.string.wifi_conflict_dialog_cancel)) {
                dialog: DialogInterface,
                which: Int ->
                dialog.dismiss()
            }
            .show()
    }

    private fun launchNetworkDetailsPage(context: Context, key: String, metricsCategory: Int) {
        val bundle: Bundle = Bundle()
        bundle.putString(WifiNetworkDetailsFragment.KEY_CHOSEN_WIFIENTRY_KEY, key)

        SubSettingLauncher(context)
            .setTitleText(context.getText(R.string.pref_title_network_details))
            .setDestination(WifiNetworkDetailsFragment::class.java.name)
            .setArguments(bundle)
            .setSourceMetricsCategory(metricsCategory)
            .launch()
    }

    private fun getMatchingWifiEntry(shared: Boolean): WifiEntry? {
        val currentConfig = wifiEntry.getWifiConfiguration() ?: return null
        val tempConfig = WifiConfiguration(currentConfig)
        tempConfig.shared = shared

        val savedNetworkTracker = savedWifiHelper.savedNetworkTracker ?: return null
        val savedEntries: List<WifiEntry> =
            savedNetworkTracker.savedWifiEntries + savedNetworkTracker.subscriptionWifiEntries

        return savedEntries.firstOrNull { entry: WifiEntry ->
            TextUtils.equals(tempConfig.key, entry.getWifiConfiguration()?.key)
        }
    }
}
