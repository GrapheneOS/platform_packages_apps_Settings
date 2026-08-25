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
import android.net.wifi.WifiInfo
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
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes
import com.android.wifitrackerlib.Utils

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

        preference(
            key = SECURITY_PREF_KEY,
            purpose = R.string.wifi_security_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute {
                    wifiConfiguration?.let {
                        Utils.getSecurityString(context, getSecurityTypes(it), false)
                    } ?: ""
                }
            }
        }

        preference(
            key = NETWORK_USAGE_PREF_KEY,
            purpose = R.string.wifi_network_usage_purpose,
            type =
                CustomEnum(NetworkUsage::class, R.string.wifi_network_usage_customenum_description),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute {
                    when (wifiConfiguration?.meteredOverride) {
                        WifiConfiguration.METERED_OVERRIDE_METERED -> NetworkUsage.METERED
                        WifiConfiguration.METERED_OVERRIDE_NOT_METERED -> NetworkUsage.UNMETERED
                        else -> NetworkUsage.AUTO
                    }
                }
            }
            set {
                permissions(WIFI_WRITE_PERMISSIONS)
                execute { value ->
                    network?.let {
                        repository.setWifiConfiguration(it.lookupKey) { config ->
                            config.meteredOverride = value.asApiValue
                        }
                    }
                }
            }
        }

        preference(
            key = SHARE_NETWORK_PREF_KEY,
            purpose = R.string.wifi_share_network_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute { wifiConfiguration?.shared ?: false }
            }
            set {
                permissions(WIFI_WRITE_PERMISSIONS)
                execute { value ->
                    network?.let {
                        repository.setWifiConfiguration(it.lookupKey) { config ->
                            config.shared = value
                        }
                    }
                }
            }
        }

        preference(
            key = ALLOW_EDIT_NETWORK_PREF_KEY,
            purpose = R.string.wifi_allow_edit_network_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(WIFI_READ_PERMISSIONS)
                execute { wifiConfiguration?.isAllowedToUpdateByOtherUsers ?: false }
            }
            set {
                permissions(WIFI_WRITE_PERMISSIONS)
                execute { value ->
                    network?.let {
                        repository.setWifiConfiguration(it.lookupKey) { config ->
                            config.setAllowedToUpdateByOtherUsers(value)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val KEY = "wifi_details_settings"
        const val PARAMETER_KEY = "PARAMETER_KEY"

        const val SSID_PREF_KEY = "prf_ssid"
        const val IS_CONNECTED_PREF_KEY = "prf_is_wifi_connected"
        const val AUTO_CONNECT_PREF_KEY = "prf_auto_connect_enabled"
        const val SECURITY_PREF_KEY = "prf_security"
        const val NETWORK_USAGE_PREF_KEY = "prf_network_usage"
        const val SHARE_NETWORK_PREF_KEY = "prf_share_network_enabled"
        const val ALLOW_EDIT_NETWORK_PREF_KEY = "prf_allow_edit_network_enabled"

        private val WIFI_READ_PERMISSIONS =
            anyOf(permission.READ_WIFI_CREDENTIAL, permission.NETWORK_SETTINGS)
        private val WIFI_WRITE_PERMISSIONS =
            anyOf(
                permission.NETWORK_SETTINGS,
                permission.NETWORK_SETUP_WIZARD,
                permission.NETWORK_STACK,
                permission.OVERRIDE_WIFI_CONFIG,
            )

        internal fun getSecurityTypes(config: WifiConfiguration): List<Int> {
            val securityTypes = mutableListOf<Int>()
            if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WAPI_CERT)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_WAPI_CERT)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WAPI_PSK)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_WAPI_PSK)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.SUITE_B_192)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.OWE)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_OWE)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.SAE)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_SAE)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA2_PSK)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_PSK)
            } else if (
                config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_EAP) ||
                    config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.IEEE8021X)
            ) {
                if (
                    config.requirePmf &&
                        !config.allowedPairwiseCiphers.get(WifiConfiguration.PairwiseCipher.TKIP) &&
                        config.allowedProtocols.get(WifiConfiguration.Protocol.RSN)
                ) {
                    securityTypes.add(WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE)
                } else {
                    securityTypes.add(WifiInfo.SECURITY_TYPE_EAP)
                    securityTypes.add(WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE)
                }
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_PSK)) {
                securityTypes.add(WifiInfo.SECURITY_TYPE_PSK)
            } else if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.NONE)) {
                if (config.wepKeys != null && config.wepKeys.any { it != null }) {
                    securityTypes.add(WifiInfo.SECURITY_TYPE_WEP)
                } else {
                    securityTypes.add(WifiInfo.SECURITY_TYPE_OPEN)
                }
            }
            return securityTypes
        }
    }
}

enum class NetworkUsage(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    AUTO(WifiConfiguration.METERED_OVERRIDE_NONE, R.string.wifi_metered_auto_purpose),
    METERED(WifiConfiguration.METERED_OVERRIDE_METERED, R.string.wifi_metered_metered_purpose),
    UNMETERED(
        WifiConfiguration.METERED_OVERRIDE_NOT_METERED,
        R.string.wifi_metered_unmetered_purpose,
    ),
}
