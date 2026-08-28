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

package com.android.settings.network.telephony

import android.Manifest
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.telephony.CarrierConfigManager
import android.telephony.SubscriptionManager
import android.util.Log
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.RestrictedLockUtilsInternal
import com.android.settingslib.WirelessUtils
import com.android.settingslib.datastore.Permissions.Companion.allOf
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.types.ListType
import com.android.settingslib.metadata.preferencesapi.unsafe

// LINT.IfChange
@ProvidePreferenceScreen(MobileNetworkScreenApi.KEY, parameterized = true)
class MobileNetworkScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = MobileNetworkSettings::class,
        purpose = R.string.mobile_network_pref_screen_purpose_api,
        alreadyPartiallyMigrated = MobileNetworkScreen::class,
    ) {

    init {
        flag { Flags.catalystMigration26q2() }
        tags(APP_FUNCTION_MOBILE_DATA)

        val subscriptionRepository = featureFactory.telephonyFeatureProvider.subscriptionRepository
        val telephonyRepository = featureFactory.telephonyFeatureProvider.telephonyRepository
        val carrierConfigRepository =
            featureFactory.telephonyFeatureProvider.carrierConfigRepository

        parameters {
            parameter(
                name = Settings.EXTRA_SUB_ID,
                purpose = R.string.mobile_network_pref_screen_parameter_sub_id_purpose,
                required = true,
                type =
                    GeneratedParameterType(
                        R.string.mobile_network_pref_screen_parameter_sub_id_description,
                        key = "MobileNetworkSubscriptionId",
                    ) {
                        subscriptionRepository.visibleActiveSubscriptionInfoList.map { info ->
                            GeneratedValue(
                                info.subscriptionId.toString().safe(),
                                info.displayName.toString().unsafe(),
                            )
                        }
                    },
            )

            // Maps the API parameter to the Intent Extra for the Fragment
            prepareScreenExtras { extras ->
                val subIdString = parameters[Settings.EXTRA_SUB_ID]
                Log.d(TAG, "subIdString: $subIdString")
                if (subIdString != null) {
                    val subId = subIdString.toInt()
                    extras.putInt(Settings.EXTRA_SUB_ID, subId)
                }
            }
        }

        preference(
            key = KEY_ROAMING_SWITCHING,
            purpose = R.string.mobile_network_data_roaming_switching_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition(R.string.data_roaming_switch_preconditions) {
                val subId =
                    keyParameters?.get(Settings.EXTRA_SUB_ID)?.toInt()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID

                if (!SubscriptionManager.isValidSubscriptionId(subId)) {
                    Custom("This is not a valid subscription id", stability = Stability.UNSTABLE)
                } else {
                    Allowed
                }
            }
            get {
                execute {
                    val subId = keyParameters?.get(Settings.EXTRA_SUB_ID)!!.toInt()
                    // Accesses the roaming state via TelephonyManager/Repository
                    telephonyRepository.isDataRoamingEnabled(subId)
                }
            }

            set {
                precondition(R.string.data_roaming_work_policy_precondition) {
                    val enforcedAdmin =
                        RestrictedLockUtilsInternal.checkIfRestrictionEnforced(
                            context,
                            UserManager.DISALLOW_DATA_ROAMING,
                            UserHandle.myUserId(),
                        )
                    if (enforcedAdmin != null) {
                        EnterpriseRestriction(R.string.user_settings_restricted_by_work_policy)
                    } else {
                        Allowed
                    }
                }
                precondition(R.string.data_roaming_carrier_config_precondition) {
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toInt()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID

                    if (
                        carrierConfigRepository.getBoolean(
                            subId,
                            CarrierConfigManager.KEY_FORCE_HOME_NETWORK_BOOL,
                        )
                    ) {
                        Custom(
                            "Roaming is disallowed by the carrier",
                            stability = Stability.UNSTABLE,
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value ->
                    val subId = keyParameters?.get(Settings.EXTRA_SUB_ID)!!.toInt()
                    telephonyRepository.setDataRoamingEnabled(subId, value)
                }
            }
        }

        preference(
            key = KEY_AUTO_DATA_SWITCHING,
            purpose = R.string.mobile_network_auto_data_switching_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.auto_data_switching_preconditions) {
                val subId =
                    keyParameters?.get(Settings.EXTRA_SUB_ID)?.toInt()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                if (!SubscriptionManager.isValidSubscriptionId(subId)) {
                    Custom(
                        "This is not a valid subscription id",
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                } else if (subscriptionRepository.getDefaultDataSubscriptionId() == subId) {
                    Custom("This is the default data subscription", stability = Stability.UNSTABLE)
                } else if (!telephonyRepository.isMobileDataCable()) {
                    Custom("Mobile data is not available", stability = Stability.UNSTABLE)
                } else {
                    Allowed
                }
            }
            get {
                execute {
                    val subId = keyParameters?.get(Settings.EXTRA_SUB_ID)!!.toInt()
                    telephonyRepository.isMobileDataSwitchPolicyEnabled(subId)
                }
            }
            set {
                execute { value ->
                    val subId = keyParameters?.get(Settings.EXTRA_SUB_ID)!!.toInt()
                    telephonyRepository.setMobileDataSwitchPolicyEnabled(subId, value)
                }
            }
        }

        preference(
            key = KEY_2G_NETWORK_PROTECTION,
            purpose = R.string.mobile_network_2g_network_protection_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.enable_2g_network_protection_preconditions) {
                val subId =
                    parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                if (!telephonyRepository.is2gSupportedOnDevice(subId)) {
                    return@precondition Custom(
                        "2G is not supported on this device",
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                }
                if (!telephonyRepository.is2gAvailable(subId)) {
                    return@precondition Custom(
                        "2G is not available for this subscription",
                        stability = Stability.UNSTABLE,
                    )
                }
                Allowed
            }
            get {
                permissions(Manifest.permission.READ_PHONE_STATE)
                execute {
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    val userManager = context.getSystemService(UserManager::class.java)
                    if (userManager?.hasUserRestriction(UserManager.DISALLOW_CELLULAR_2G) == true) {
                        return@execute true
                    }
                    telephonyRepository.is2gProtectionEnabled(subId)
                }
            }
            set {
                permissions(Manifest.permission.MODIFY_PHONE_STATE)
                precondition(R.string.enable_2g_network_protection_set_preconditions) {
                    val userManager = context.getSystemService(UserManager::class.java)
                    if (userManager?.hasUserRestriction(UserManager.DISALLOW_CELLULAR_2G) == true) {
                        return@precondition EnterpriseRestriction(
                            R.string.user_settings_restricted_by_work_policy
                        )
                    }

                    if (WirelessUtils.isAirplaneModeOn(context)) {
                        return@precondition Custom(
                            "Airplane mode is on",
                            stability = Stability.UNSTABLE,
                        )
                    }

                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    if (telephonyRepository.is2gOnlyPreferredNetworkMode(subId)) {
                        return@precondition Custom(
                            "Preferred network mode is 2G only",
                            stability = Stability.UNSTABLE,
                        )
                    }

                    Allowed
                }
                execute { value ->
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.set2gProtectionEnabled(subId, value)
                }
            }
        }

        // Require cellular encryption (Null cipher) toggle
        preference(
            key = KEY_REQUIRE_CELLULAR_ENCRYPTION,
            purpose = R.string.mobile_network_require_cellular_encryption_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.require_cellular_encryption_preconditions) {
                val subId =
                    parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                if (!telephonyRepository.isCellularEncryptionSupportedOnDevice(subId)) {
                    return@precondition Custom(
                        "Null cipher enablement is unsupported on this device",
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                }
                if (!telephonyRepository.isCellularEncryptionAvailable(subId)) {
                    return@precondition Custom(
                        "Null cipher toggle is disabled by DeviceConfig",
                        stability = Stability.UNSTABLE,
                    )
                }
                Allowed
            }
            get {
                permissions(Manifest.permission.READ_PHONE_STATE)
                execute {
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.isCellularEncryptionRequired(subId)
                }
            }
            set {
                permissions(Manifest.permission.MODIFY_PHONE_STATE)
                precondition(R.string.require_cellular_encryption_set_preconditions) {
                    if (WirelessUtils.isAirplaneModeOn(context)) {
                        return@precondition Custom(
                            "Airplane mode is on",
                            stability = Stability.UNSTABLE,
                        )
                    }
                    Allowed
                }
                execute { value ->
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.setCellularEncryptionRequired(subId, value)
                }
            }
        }

        // Voice over 5G (Vo5G / VoNR) toggle
        preference(
            key = KEY_VO5G,
            purpose = R.string.mobile_network_vo5g_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.enable_vo5g_preconditions) {
                val subId =
                    parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                if (!telephonyRepository.isVo5gSupportedOnDevice(subId)) {
                    return@precondition Custom(
                        "Vo5G is not supported on this device",
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                }
                if (!telephonyRepository.isVo5gAvailable(subId)) {
                    return@precondition Custom(
                        "Vo5G is not available for this carrier/subscription",
                        stability = Stability.UNSTABLE,
                    )
                }
                Allowed
            }
            get {
                permissions(Manifest.permission.READ_PHONE_STATE)
                execute {
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.isVo5gEnabled(subId)
                }
            }
            set {
                permissions(Manifest.permission.MODIFY_PHONE_STATE)
                precondition(R.string.enable_vo5g_set_preconditions) {
                    if (WirelessUtils.isAirplaneModeOn(context)) {
                        return@precondition Custom(
                            "Airplane mode is on",
                            stability = Stability.UNSTABLE,
                        )
                    }
                    if (telephonyRepository.isInCall()) {
                        return@precondition Custom(
                            "Cannot change Vo5G setting while in a call",
                            stability = Stability.UNSTABLE,
                        )
                    }
                    Allowed
                }
                execute { value ->
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.setVo5gEnabled(subId, value)
                }
            }
        }

        // App data usage list preference
        preference(
            key = KEY_APP_DATA_USAGE_LIST,
            purpose = R.string.mobile_network_app_data_usage_list_purpose,
            type = ListType.withString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.enable_app_data_usage_list_preconditions) {
                val subId =
                    parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                        ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                if (!telephonyRepository.isDataUsageAvailable(subId)) {
                    return@precondition Custom(
                        "Mobile data usage is not available for this subscription",
                        stability = Stability.UNSTABLE,
                    )
                }
                Allowed
            }
            get {
                permissions(
                    allOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.PACKAGE_USAGE_STATS,
                    )
                )
                execute {
                    val subId =
                        parameters[Settings.EXTRA_SUB_ID]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    telephonyRepository.getAppDataUsage(subId).map { (pkg, bytes) -> "$pkg:$bytes" }
                }
            }
        }
    }

    companion object {
        private const val TAG = "MobileNetworkScreenApi"
        const val KEY = "api_mobile_network_pref_screen"
        const val KEY_AUTO_DATA_SWITCHING = "prf_auto_data_enabled"
        const val KEY_ROAMING_SWITCHING = "prf_data_roaming_enabled"
        const val KEY_2G_NETWORK_PROTECTION = "prf_2g_network_protection_enabled"
        const val KEY_REQUIRE_CELLULAR_ENCRYPTION = "prf_require_cellular_encryption_enabled"
        const val KEY_VO5G = "prf_vo5g_enabled"
        const val KEY_APP_DATA_USAGE_LIST = "prf_app_data_usage_list"
    }
}
// LINT.ThenChange(MobileNetworkSettings.java,
//                 MobileNetworkScreen.kt)
