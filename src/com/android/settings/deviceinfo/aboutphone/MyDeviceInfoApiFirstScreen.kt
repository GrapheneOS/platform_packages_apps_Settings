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

package com.android.settings.deviceinfo.aboutphone

import android.Manifest.permission.BLUETOOTH_ADMIN
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.NETWORK_SETTINGS
import android.Manifest.permission.OVERRIDE_WIFI_CONFIG
import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings.Global.DEVICE_NAME
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.flags.Flags
import com.android.settings.wifi.tether.WifiDeviceNameTextValidator
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.datastore.SettingsGlobalStore
import com.android.settingslib.datastore.and
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.MUSTPASS
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.utils.StringUtil

// LINT.IfChange
@ProvidePreferenceScreen(MyDeviceInfoApiFirstScreen.KEY)
class MyDeviceInfoApiFirstScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ABOUT_DEVICE,
        fragment = MyDeviceInfoFragment::class,
        purpose = R.string.my_device_info_pref_screen_purpose_api,
        alreadyPartiallyMigrated = MyDeviceInfoScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        preference(
            key = DEVICE_NAME_KEY,
            purpose = R.string.device_name_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            tags(MUSTPASS)
            precondition(R.string.device_name_config_precondition) {
                if (!context.resources.getBoolean(R.bool.config_show_device_name)) {
                    HardwareUnsupported(R.string.device_name_not_available)
                } else {
                    Allowed
                }
            }
            precondition(R.string.user_not_guest_precondition) {
                if (Utils.isGuestUser(context)) {
                    Custom(
                        "Guest users cannot change device name",
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                } else {
                    Allowed
                }
            }
            get {
                execute { SettingsGlobalStore.get(context).getString(DEVICE_NAME) ?: Build.MODEL }
            }
            set {
                permissions(
                    Permissions.allOf(WRITE_SECURE_SETTINGS, BLUETOOTH_ADMIN, BLUETOOTH_CONNECT) and
                        Permissions.anyOf(OVERRIDE_WIFI_CONFIG, NETWORK_SETTINGS)
                )
                valuePrecondition(
                    "Valid device name is required. A valid name is any non-whitespace string between 1 and 16 characters."
                ) { value ->
                    val validator = WifiDeviceNameTextValidator()
                    if (!validator.isTextValid(value)) {
                        Custom(
                            "New device name is invalid. ${validator.getErrorMessage(value)}",
                            stability = Stability.UNSTABLE,
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value -> context.updateDeviceName(value) }
            }
        }

        preference(
            key = BUILD_NUMBER_KEY,
            purpose = R.string.my_device_info_build_number_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            get { execute { Build.DISPLAY } }
        }

        preference(
            key = UPTIME_KEY,
            purpose = R.string.my_device_info_uptime_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val uptimeMillis = SystemClock.elapsedRealtime()
                    StringUtil.formatElapsedTime(context, uptimeMillis.toDouble(), false, false)
                        .toString()
                }
            }
        }

        preference(
            key = IP_ADDRESS_KEY,
            purpose = R.string.my_device_info_ip_address_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            precondition(R.string.ip_address_config_precondition) {
                if (!context.resources.getBoolean(R.bool.config_show_wifi_ip_address)) {
                    HardwareUnsupported(R.string.ip_address_not_available)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val connectivityManager =
                        context.getSystemService(ConnectivityManager::class.java)
                    getDefaultIpAddresses(connectivityManager)
                        ?: context.getString(com.android.settingslib.R.string.status_unavailable)
                }
            }
        }

        preference(
            key = WIFI_MAC_ADDRESS_KEY,
            purpose = R.string.my_device_info_wifi_mac_address_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            precondition(R.string.wifi_mac_address_config_precondition) {
                if (!context.resources.getBoolean(R.bool.config_show_wifi_mac_address)) {
                    HardwareUnsupported(R.string.wifi_mac_address_not_available)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val wifiManager = context.getSystemService(WifiManager::class.java)
                    getWifiMacAddress(wifiManager)
                        ?: context.getString(com.android.settingslib.R.string.status_unavailable)
                }
            }
        }

        preference(
            key = BLUETOOTH_ADDRESS_KEY,
            purpose = R.string.my_device_info_bt_address_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            precondition(R.string.bt_address_precondition) {
                if (BluetoothAdapter.getDefaultAdapter() == null) {
                    HardwareUnsupported(R.string.bt_address_not_available)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
                    getBluetoothAddress(bluetoothAdapter)
                        ?: context.getString(com.android.settingslib.R.string.status_unavailable)
                }
            }
        }
    }

    private fun getDefaultIpAddresses(cm: ConnectivityManager?): String? {
        val prop = cm?.let { it.getLinkProperties(it.activeNetwork) } ?: return null
        return formatIpAddresses(prop)
    }

    private fun formatIpAddresses(prop: LinkProperties): String? {
        val addresses = prop.allLinkAddresses
        if (addresses.isEmpty()) return null
        return addresses.joinToString("\n") { it.address.hostAddress }
    }

    @SuppressLint("HardwareIds")
    private fun getWifiMacAddress(wifiManager: WifiManager?): String? {
        val macAddresses = wifiManager?.factoryMacAddresses ?: return null
        if (macAddresses.isEmpty()) return null
        val macAddress = macAddresses[0]
        if (macAddress.isNullOrEmpty() || macAddress == WifiInfo.DEFAULT_MAC_ADDRESS) {
            return null
        }
        return macAddress
    }

    @SuppressLint("HardwareIds")
    private fun getBluetoothAddress(bluetoothAdapter: BluetoothAdapter?): String? {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            return null
        }
        val address = bluetoothAdapter.address
        if (address.isNullOrEmpty()) {
            return null
        }
        return address.lowercase()
    }

    companion object {
        const val KEY = "api_my_device_info_pref_screen"
        const val DEVICE_NAME_KEY = "prf_device_name"
        const val BUILD_NUMBER_KEY = "prf_build_number"
        const val UPTIME_KEY = "prf_uptime"
        const val IP_ADDRESS_KEY = "prf_wifi_ip_address"
        const val WIFI_MAC_ADDRESS_KEY = "prf_wifi_mac_address"
        const val BLUETOOTH_ADDRESS_KEY = "prf_bt_address"
    }
}
// LINT.ThenChange(MyDeviceInfoFragment.java,
//                 MyDeviceInfoScreen.kt,
//                 ../DeviceNamePreferenceController.java,
//                 ../BuildNumberPreferenceController.java,
//                 ../UptimePreferenceController.java,
//                 ../PhoneNumberPreferenceController.java,
//                 ../IpAddressPreferenceController.java,
//                 ../WifiMacAddressPreferenceController.java,
//                 ../BluetoothAddressPreferenceController.java)
