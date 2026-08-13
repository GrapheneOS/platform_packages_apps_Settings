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

package com.android.settings.deviceinfo.simstatus

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.ServiceState
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.android.settings.R
import com.android.settings.deviceinfo.aboutphone.MyDeviceInfoFragment
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.Utils
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyInt
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithString
import com.android.settingslib.metadata.preferencesapi.types.PhoneNumber
import com.android.settingslib.metadata.preferencesapi.types.SimSlotId
import kotlinx.coroutines.flow.first

// LINT.IfChange
@ProvidePreferenceScreen(SimStatusApiScreen.KEY, parameterized = true)
class SimStatusApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ABOUT_DEVICE,
        fragment = MyDeviceInfoFragment::class,
        purpose = R.string.sim_status_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }

        tags(APP_FUNCTION_MOBILE_DATA)

        val repository = featureFactory.telephonyFeatureProvider.simStatusDialogRepository

        parameters {
            parameter(
                name = PARAM_SLOT_INDEX,
                purpose = R.string.sim_status_slot_index_purpose,
                required = true,
                type = SimSlotId(),
            )
        }

        preference(
            key = KEY_NETWORK_PROVIDER,
            purpose = R.string.sim_status_network_provider_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(Permissions.anyOf(android.Manifest.permission.READ_PHONE_STATE))
                execute {
                    val subInfo = getSubscriptionInfo(context, parameters[PARAM_SLOT_INDEX])
                    subInfo?.carrierName?.toString()
                        ?: context.getString(R.string.device_info_default)
                }
            }
        }

        preference(
            key = KEY_PHONE_NUMBER,
            purpose = R.string.sim_status_phone_number_purpose,
            type = PhoneNumber,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(
                    Permissions.anyOf(
                        android.Manifest.permission.READ_PHONE_STATE,
                        android.Manifest.permission.READ_SMS,
                        android.Manifest.permission.READ_PHONE_NUMBERS,
                    )
                )
                execute {
                    val subInfo = getSubscriptionInfo(context, parameters[PARAM_SLOT_INDEX])
                    val subManager = context.getSystemService(SubscriptionManager::class.java)
                    val rawNumber = subInfo?.let { subManager?.getPhoneNumber(it.subscriptionId) }
                    rawNumber ?: ""
                }
            }
        }

        preference(
            key = KEY_MOBILE_NETWORK_STATE,
            purpose = R.string.sim_status_mobile_network_state_purpose,
            type = CustomEnum(SimDataState::class, R.string.sim_data_state_enum_description),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(Permissions.anyOf(android.Manifest.permission.READ_PHONE_STATE))
                execute {
                    val subInfo = getSubscriptionInfo(context, parameters[PARAM_SLOT_INDEX])
                    if (subInfo != null) {
                        val tm =
                            context
                                .getSystemService(TelephonyManager::class.java)
                                ?.createForSubscriptionId(subInfo.subscriptionId)
                        SimDataState.fromInt(tm?.dataState ?: TelephonyManager.DATA_DISCONNECTED)
                    } else {
                        SimDataState.UNKNOWN
                    }
                }
            }
        }

        preference(
            KEY_SERVICE_STATE,
            R.string.sim_status_service_state_purpose,
            CustomEnum(SimServiceState::class, R.string.sim_status_service_state_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().serviceState
                }
            }
        }

        preference(
            KEY_SIGNAL_STRENGTH_DBM,
            R.string.sim_status_signal_strength_dbm_purpose,
            AnyInt,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().signalStrengthDbm
                        ?: 0
                }
            }
        }

        preference(
            KEY_SIGNAL_STRENGTH_ASU,
            R.string.sim_status_signal_strength_asu_purpose,
            AnyInt,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().signalStrengthAsu
                        ?: 0
                }
            }
        }

        preference(
            KEY_VOICE_NETWORK_TYPE,
            R.string.sim_status_voice_network_type_purpose,
            CustomEnum(SimNetworkType::class, R.string.sim_status_voice_network_type_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().voiceNetworkType
                }
            }
        }

        preference(
            KEY_DATA_NETWORK_TYPE,
            R.string.sim_status_data_network_type_purpose,
            CustomEnum(SimNetworkType::class, R.string.sim_status_data_network_type_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().dataNetworkType
                }
            }
        }

        preference(
            KEY_ROAMING,
            R.string.sim_status_roaming_purpose,
            AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().isRoaming
                }
            }
        }

        preference(
            KEY_ICCID,
            R.string.sim_status_iccid_purpose,
            AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)
            get {
                execute {
                    val slotIndex =
                        parameters[PARAM_SLOT_INDEX]?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
                    repository.simStatusDialogInfoBySlotFlow(slotIndex).first().iccid ?: ""
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getSubscriptionInfo(context: Context, slotIndexString: String?): SubscriptionInfo? {
        val slotIndex = slotIndexString?.toIntOrNull() ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
        val subManager = context.getSystemService(SubscriptionManager::class.java)
        return subManager?.getActiveSubscriptionInfoForSimSlotIndex(slotIndex)
    }

    companion object {
        const val KEY = "api_sim_status"
        const val PARAM_SLOT_INDEX = "slot_index"

        const val KEY_NETWORK_PROVIDER = "prf_network_provider"
        const val KEY_PHONE_NUMBER = "prf_phone_number"
        const val KEY_MOBILE_NETWORK_STATE = "prf_mobile_network_state"

        const val KEY_SERVICE_STATE = "prf_service_state"
        const val KEY_SIGNAL_STRENGTH_DBM = "prf_signal_strength_dbm"
        const val KEY_SIGNAL_STRENGTH_ASU = "prf_signal_strength_asu"
        const val KEY_VOICE_NETWORK_TYPE = "prf_voice_network_type"
        const val KEY_DATA_NETWORK_TYPE = "prf_data_network_type"
        const val KEY_ROAMING = "prf_roaming_enabled"
        const val KEY_ICCID = "prf_iccid"
    }
}

// LINT.ThenChange(SimStatusDialogController.java)

enum class SimServiceState(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    IN_SERVICE(ServiceState.STATE_IN_SERVICE, R.string.radioInfo_service_in),
    OUT_OF_SERVICE(ServiceState.STATE_OUT_OF_SERVICE, R.string.radioInfo_service_out),
    EMERGENCY_ONLY(ServiceState.STATE_EMERGENCY_ONLY, R.string.radioInfo_service_out),
    POWER_OFF(ServiceState.STATE_POWER_OFF, R.string.radioInfo_service_off),
    UNKNOWN(4, R.string.radioInfo_unknown);

    companion object {
        fun fromServiceState(serviceState: ServiceState?): SimServiceState {
            if (serviceState == null) return UNKNOWN
            val state = Utils.getCombinedServiceState(serviceState)
            return when (state) {
                ServiceState.STATE_IN_SERVICE -> IN_SERVICE
                ServiceState.STATE_OUT_OF_SERVICE -> OUT_OF_SERVICE
                ServiceState.STATE_EMERGENCY_ONLY -> EMERGENCY_ONLY
                ServiceState.STATE_POWER_OFF -> POWER_OFF
                else -> UNKNOWN
            }
        }
    }
}

enum class SimNetworkType(override val asApiValue: String, override val purpose: String) :
    EnumApiWithString<String> {
    UNKNOWN(
        "UNKNOWN",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_UNKNOWN),
    ),
    GPRS("GPRS", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_GPRS)),
    EDGE("EDGE", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_EDGE)),
    UMTS("UMTS", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_UMTS)),
    CDMA("CDMA", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_CDMA)),
    EVDO_0(
        "EVDO_0",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_EVDO_0),
    ),
    EVDO_A(
        "EVDO_A",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_EVDO_A),
    ),
    EVDO_B(
        "EVDO_B",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_EVDO_B),
    ),
    CDMA_1X_RTT(
        "1xRTT",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_1xRTT),
    ),
    LTE("LTE", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_LTE)),
    EHRPD(
        "EHRPD",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_EHRPD),
    ),
    IDEN("IDEN", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_IDEN)),
    HSDPA(
        "HSDPA",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_HSDPA),
    ),
    HSUPA(
        "HSUPA",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_HSUPA),
    ),
    HSPA("HSPA", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_HSPA)),
    HSPAP(
        "HSPAP",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_HSPAP),
    ),
    GSM("GSM", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_GSM)),
    TD_SCDMA(
        "TD_SCDMA",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_TD_SCDMA),
    ),
    IWLAN(
        "IWLAN",
        SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_IWLAN),
    ),
    NR("NR", SimStatusDialogController.getNetworkTypeName(TelephonyManager.NETWORK_TYPE_NR)),
    LTE_4G("LTE_4G", "4G"),
    NR_NSA("NR_NSA", "NR NSA");

    companion object {
        fun fromInt(value: Int): SimNetworkType {
            return when (value) {
                TelephonyManager.NETWORK_TYPE_GPRS -> GPRS
                TelephonyManager.NETWORK_TYPE_EDGE -> EDGE
                TelephonyManager.NETWORK_TYPE_UMTS -> UMTS
                TelephonyManager.NETWORK_TYPE_HSDPA -> HSDPA
                TelephonyManager.NETWORK_TYPE_HSUPA -> HSUPA
                TelephonyManager.NETWORK_TYPE_HSPA -> HSPA
                TelephonyManager.NETWORK_TYPE_CDMA -> CDMA
                TelephonyManager.NETWORK_TYPE_EVDO_0 -> EVDO_0
                TelephonyManager.NETWORK_TYPE_EVDO_A -> EVDO_A
                TelephonyManager.NETWORK_TYPE_EVDO_B -> EVDO_B
                TelephonyManager.NETWORK_TYPE_1xRTT -> CDMA_1X_RTT
                TelephonyManager.NETWORK_TYPE_LTE -> LTE
                TelephonyManager.NETWORK_TYPE_EHRPD -> EHRPD
                TelephonyManager.NETWORK_TYPE_IDEN -> IDEN
                TelephonyManager.NETWORK_TYPE_HSPAP -> HSPAP
                TelephonyManager.NETWORK_TYPE_GSM -> GSM
                TelephonyManager.NETWORK_TYPE_TD_SCDMA -> TD_SCDMA
                TelephonyManager.NETWORK_TYPE_IWLAN -> IWLAN
                TelephonyManager.NETWORK_TYPE_NR -> NR
                else -> UNKNOWN
            }
        }
    }
}

enum class SimDataState(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    CONNECTED(TelephonyManager.DATA_CONNECTED, R.string.radioInfo_data_connected),
    SUSPENDED(TelephonyManager.DATA_SUSPENDED, R.string.radioInfo_data_suspended),
    CONNECTING(TelephonyManager.DATA_CONNECTING, R.string.radioInfo_data_connecting),
    DISCONNECTED(TelephonyManager.DATA_DISCONNECTED, R.string.radioInfo_data_disconnected),
    UNKNOWN(TelephonyManager.DATA_UNKNOWN, R.string.radioInfo_unknown);

    companion object {
        fun fromInt(value: Int): SimDataState {
            return when (value) {
                TelephonyManager.DATA_CONNECTED -> CONNECTED
                TelephonyManager.DATA_SUSPENDED -> SUSPENDED
                TelephonyManager.DATA_CONNECTING -> CONNECTING
                TelephonyManager.DATA_DISCONNECTED -> DISCONNECTED
                else -> UNKNOWN
            }
        }
    }
}
