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

@file:Suppress("DEPRECATION")

package com.android.settings.bluetooth

import android.annotation.SuppressLint
import android.app.settings.SettingsEnums
import android.content.Context
import android.net.Uri
import android.provider.SearchIndexableResource
import com.android.settings.R
import com.android.settings.connecteddevice.AvailableMediaDeviceGroupController
import com.android.settings.connecteddevice.audiosharing.AudioSharingDevicePreferenceController
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.utils.DesktopSettingsUtils
import com.android.settingslib.bluetooth.BluetoothUtils
import com.android.settingslib.search.SearchIndexable

// LINT.IfChange
@SearchIndexable(forTarget = SearchIndexable.ALL and SearchIndexable.ARC.inv())
class TopLevelBluetoothDashboardFragment : DashboardFragment() {

    override fun getMetricsCategory(): Int = SettingsEnums.BLUETOOTH_FRAGMENT

    override fun getLogTag(): String = TAG

    override fun getPreferenceScreenResId(): Int = R.xml.top_level_bluetooth_screen

    @SuppressLint("VisibleForTests")
    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (BluetoothUtils.isAudioSharingUIAvailable(context)) {
            use(AudioSharingDevicePreferenceController::class.java).init(this)
        }
        use(AvailableMediaDeviceGroupController::class.java).init(this)
        use(ConnectedDeviceGroupController::class.java).init(this)
        use(PreviouslyConnectedDeviceDesktopPreferenceController::class.java).init(this)
        use(TopLevelBluetoothNearbyGroupController::class.java)
            .setSliceUri(Uri.parse(getString(R.string.config_nearby_devices_slice_uri)))
        use(BluetoothDeviceRenamePreferenceController::class.java).setFragment(this)
    }

    companion object {
        private const val TAG = "TopLevelBluetoothDashboardFrag"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.top_level_bluetooth_screen) {
                override fun isPageSearchEnabled(context: Context): Boolean =
                    DesktopSettingsUtils.isDesktopSettingsReorgEnabled()

                override fun getXmlResourcesToIndex(
                    context: Context,
                    enabled: Boolean,
                ): List<SearchIndexableResource> {
                    if (!isPageSearchEnabled(context)) return emptyList()
                    return super.getXmlResourcesToIndex(context, enabled)
                }
            }
    }
}
// LINT.ThenChange(top_level_bluetooth_screen.xml)
