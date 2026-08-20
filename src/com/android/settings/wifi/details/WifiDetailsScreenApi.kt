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

package com.android.settings.wifi.details

import android.Manifest.permission
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settings.wifi.details.WifiNetworkDetailsFragment.KEY_CHOSEN_WIFIENTRY_KEY
import com.android.settings.wifi.repository.SavedNetworkInfo
import com.android.settingslib.datastore.Permissions.Companion.anyOf
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString

/**
 * The [PreferencesApiScreen] for the Wifi Details screen.
 *
 * This screen allows users to view and manage the details of a saved Wi-Fi network.
 */
@ProvidePreferenceScreen(WifiDetailsScreenApi.KEY, parameterized = true)
class WifiDetailsScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = WifiNetworkDetailsFragment::class,
        purpose = R.string.wifi_details_settings_purpose,
    ) {
    private val repository
        get() = featureFactory.wifiFeatureProvider.savedNetworkRepository

    private val network: SavedNetworkInfo?
        get() = keyParameters?.getTyped<SavedNetworkInfo>(PARAMETER_KEY)

    private val wifiConfiguration: WifiConfiguration?
        get() = network?.let { repository.getWifiConfiguration(it.lookupKey) }

    init {
        flag { Flags.catalystMigration26q2() }
        tags(APP_FUNCTION_MOBILE_DATA)

        parameters {
            parameter(
                name = PARAMETER_KEY,
                purpose = R.string.wifi_details_parameter_purpose,
                type = SavedNetwork,
            )

            prepareScreenExtras { extras ->
                val savedNetwork =
                    parameters.getTyped<SavedNetworkInfo>(PARAMETER_KEY)
                        ?: return@prepareScreenExtras
                extras.putString(KEY_CHOSEN_WIFIENTRY_KEY, savedNetwork.key)
            }
        }

        preference(
            key = SSID_PREF_KEY,
            purpose = R.string.wifi_network_name_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute { wifiConfiguration?.SSID?.removeSurrounding("\"") ?: network?.ssid ?: "" }
            }
        }

        preference(
            key = IS_CONNECTED_PREF_KEY,
            purpose = R.string.wifi_is_connected_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute {
                    val wifiManager = context.getSystemService(WifiManager::class.java)
                    val currentWifiInfo = wifiManager?.connectionInfo
                    val config = wifiConfiguration
                    if (currentWifiInfo != null && config != null) {
                        currentWifiInfo.networkId == config.networkId &&
                            currentWifiInfo.networkId != WifiConfiguration.INVALID_NETWORK_ID &&
                            currentWifiInfo.ssid?.removeSurrounding("\"") == network?.ssid
                    } else {
                        false
                    }
                }
            }
        }

        preference(
            key = AUTO_CONNECT_PREF_KEY,
            purpose = R.string.wifi_auto_connect_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute { wifiConfiguration?.allowAutojoin ?: false }
            }
            set {
                permissions(WIFI_WRITE_PERMISSIONS)
                execute { value ->
                    network?.let {
                        repository.setWifiConfiguration(it.lookupKey) { config ->
                            config.allowAutojoin = value
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val KEY = "wifi_details_settings"
        const val PARAMETER_KEY = "PARAMETER_KEY"

        const val SSID_PREF_KEY = "prf_ssid_data"
        const val IS_CONNECTED_PREF_KEY = "prf_is_connected"
        const val AUTO_CONNECT_PREF_KEY = "prf_auto_connect_enabled"

        private val WIFI_READ_PERMISSIONS =
            anyOf(permission.READ_WIFI_CREDENTIAL, permission.NETWORK_SETTINGS)
        private val WIFI_WRITE_PERMISSIONS =
            anyOf(
                permission.NETWORK_SETTINGS,
                permission.NETWORK_SETUP_WIZARD,
                permission.NETWORK_STACK,
                permission.OVERRIDE_WIFI_CONFIG,
            )
    }
}
