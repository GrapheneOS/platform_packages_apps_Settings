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

package com.android.settings.network

import android.Manifest.permission.MODIFY_PHONE_STATE
import android.Manifest.permission.READ_PHONE_STATE
import android.telephony.SubscriptionManager
import android.util.Log
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.GeneratedType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.unsafe

/** Screen APIs for all SIMs' configuration */
@ProvidePreferenceScreen(MobileNetworkListScreenApi.KEY)
class MobileNetworkListScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = MobileNetworkListFragment::class,
        purpose = R.string.mobile_network_list_purpose,
        // Will remove this parameter after migrating the functions of MobileNetworkListScreen here
        alreadyPartiallyMigrated = MobileNetworkListScreen::class,
    ) {
    val subscriptionRepository = featureFactory.telephonyFeatureProvider.subscriptionRepository

    init {
        flag { Flags.catalystMigration26q4() }

        preference(
            key = PRF_KEY_PRIMARY_SIM_CALLS,
            purpose = R.string.sim_calls_preference_key_purpose,
            type =
                GeneratedType<Int>(
                    R.string.active_subscription_ids_description_for_primary_sim_calls
                ) {
                    val subscriptionOptions =
                        subscriptionRepository.visibleActiveSubscriptionInfoList
                            .filterNotNull()
                            .map { info ->
                                GeneratedValue(
                                    info.subscriptionId.safe(),
                                    info.displayName.toString().unsafe(),
                                )
                            }

                    val allOptions = subscriptionOptions.toMutableSet()
                    allOptions.add(
                        GeneratedValue(
                            SubscriptionManager.INVALID_SUBSCRIPTION_ID.safe(),
                            context.getString(R.string.sim_calls_ask_first_prefs_title).safe(),
                        )
                    )
                    allOptions
                },
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(READ_PHONE_STATE)
                precondition(R.string.get_primary_sim_calls_precondition) {
                    if (subscriptionRepository.activeSubscriptionIdList.isNotEmpty()) Allowed
                    else Custom("No active SIMs found", stability = PreconditionStability.UNSTABLE)
                }

                execute { subscriptionRepository.defaultVoiceSubscriptionId }
            }
            set {
                permissions(MODIFY_PHONE_STATE)
                precondition(R.string.set_primary_sim_calls_precondition) {
                    val activeSubNum = subscriptionRepository.activeSubscriptionIdList.size
                    if (activeSubNum > 1) Allowed
                    else
                        Custom(
                            "Device doesn't have multiple SIMs",
                            stability = PreconditionStability.UNSTABLE,
                        )
                }

                execute { value ->
                    Log.d(TAG, "Tries to set voice subscription id to $value")
                    subscriptionRepository.setDefaultVoiceSubscriptionId(value)
                }
            }
        }

        preference(
            key = PRF_KEY_PRIMARY_SIM_TEXTS,
            purpose = R.string.sim_sms_preference_key_purpose,
            type =
                GeneratedType<Int>(
                    R.string.active_subscription_ids_description_for_primary_sim_texts
                ) {
                    subscriptionRepository.visibleActiveSubscriptionInfoList
                        .filterNotNull()
                        .map { info ->
                            GeneratedValue(
                                info.subscriptionId.safe(),
                                info.displayName.toString().unsafe(),
                            )
                        }
                        .toSet()
                },
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(READ_PHONE_STATE)
                precondition(R.string.get_primary_sim_texts_precondition) {
                    if (subscriptionRepository.activeSubscriptionIdList.isNotEmpty()) Allowed
                    else Custom("No active SIMs found", stability = PreconditionStability.UNSTABLE)
                }

                execute { subscriptionRepository.defaultSmsSubscriptionId }
            }
            set {
                permissions(MODIFY_PHONE_STATE)
                precondition(R.string.set_primary_sim_texts_precondition) {
                    val activeSubNum = subscriptionRepository.activeSubscriptionIdList.size
                    if (activeSubNum > 1) Allowed
                    else
                        Custom(
                            "Device doesn't have multiple SIMs",
                            stability = PreconditionStability.UNSTABLE,
                        )
                }

                execute { value ->
                    Log.d(TAG, "Tries to set SMS subscription id to $value")
                    subscriptionRepository.defaultSmsSubscriptionId = value
                }
            }
        }

        preference(
            key = PRF_KEY_PRIMARY_SIM_MOBILE_DATA,
            purpose = R.string.sim_mobile_datas_preference_key_purpose,
            type =
                GeneratedType<Int>(
                    R.string.active_subscription_ids_description_for_primary_sim_mobile_data
                ) {
                    subscriptionRepository.visibleActiveSubscriptionInfoList
                        .filterNotNull()
                        .map { info ->
                            GeneratedValue(
                                info.subscriptionId.safe(),
                                info.displayName.toString().unsafe(),
                            )
                        }
                        .toSet()
                },
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(READ_PHONE_STATE)
                precondition(R.string.get_primary_sim_mobile_data_precondition) {
                    if (subscriptionRepository.activeSubscriptionIdList.isNotEmpty()) Allowed
                    else Custom("No active SIMs found", stability = PreconditionStability.UNSTABLE)
                }

                execute { subscriptionRepository.defaultDataSubscriptionId }
            }
            set {
                permissions(MODIFY_PHONE_STATE)
                precondition(R.string.set_primary_sim_mobile_data_precondition) {
                    val activeSubNum = subscriptionRepository.activeSubscriptionIdList.size
                    if (activeSubNum > 1) Allowed
                    else
                        Custom(
                            "Device doesn't have multiple SIMs",
                            stability = PreconditionStability.UNSTABLE,
                        )
                }

                execute { value ->
                    Log.d(TAG, "Tries to set mobile data subscription id to $value")
                    subscriptionRepository.defaultDataSubscriptionId = value
                }
            }
        }
    }

    companion object {
        private const val TAG = "MobileNetworkListScreenApi"
        // Will change the name after MobileNetworkListScreen is removed.
        const val KEY = "api_mobile_network_list"
        const val PRF_KEY_PRIMARY_SIM_CALLS = "prf_key_primary_sim_calls"
        const val PRF_KEY_PRIMARY_SIM_TEXTS = "prf_key_primary_sim_texts"
        const val PRF_KEY_PRIMARY_SIM_MOBILE_DATA = "prf_key_primary_sim_mobile_data"
    }
}
