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

package com.android.settings.datausage

import android.Manifest
import android.annotation.SuppressLint
import android.net.NetworkPolicy
import android.provider.Settings
import android.telephony.SubscriptionManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.datastore.Permissions.Companion.allOf
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.metadata.preferencesapi.types.SubscriptionId

@SuppressLint("MissingPermission")
@ProvidePreferenceScreen(BillingCycleScreenApi.KEY, parameterized = true)
class BillingCycleScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = BillingCycleSettings::class,
        purpose = R.string.billing_cycle_pref_screen_api_purpose,
        alreadyPartiallyMigrated = BillingCycleScreen::class,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_MOBILE_DATA)

        val repository = featureFactory.telephonyFeatureProvider.networkPolicyRepository

        parameters {
            parameter(
                name = PARAM_KEY,
                purpose = R.string.mobile_network_pref_screen_parameter_sub_id_purpose,
                required = true,
                type = SubscriptionId,
            )

            // Maps the API parameter to the Intent Extra for the Fragment
            prepareScreenExtras { extras ->
                val subIdString = parameters[PARAM_KEY]
                if (subIdString != null) {
                    val subId = subIdString.toInt()
                    extras.putInt(PARAM_KEY, subId)
                }
            }
        }

        preference(
            key = DATA_WARNING_SWITCH_KEY,
            purpose = R.string.data_warning_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute {
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.isDataWarningEnabled(subId)
                }
            }
            set {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute { value ->
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.setDataWarningEnabled(subId, value)
                }
            }
        }

        preference(
            key = DATA_WARNING_BYTES_KEY,
            purpose = R.string.data_warning_value_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute {
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.getPolicyWarningBytes(subId).toString()
                }
            }
            set {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute { value ->
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.setPolicyWarningBytes(
                        subId,
                        value.toLongOrNull() ?: NetworkPolicy.WARNING_DISABLED,
                    )
                }
            }
        }

        preference(
            key = DATA_LIMIT_SWITCH_KEY,
            purpose = R.string.data_limit_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute {
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.isDataLimitEnabled(subId)
                }
            }
            set {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute { value ->
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.setDataLimitEnabled(subId, value)
                }
            }
        }

        preference(
            key = DATA_LIMIT_BYTES_KEY,
            purpose = R.string.data_limit_value_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute {
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.getPolicyLimitBytes(subId).toString()
                }
            }
            set {
                permissions(SUBSCRIBER_ID_PERMISSIONS)
                execute { value ->
                    val subId =
                        keyParameters?.get(Settings.EXTRA_SUB_ID)?.toIntOrNull()
                            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    repository.setPolicyLimitBytes(
                        subId,
                        value.toLongOrNull() ?: NetworkPolicy.LIMIT_DISABLED,
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "BillingCycleScreenApi"
        const val KEY = "api_billing_preference_catalyst"
        const val PARAM_KEY = Settings.EXTRA_SUB_ID
        const val DATA_WARNING_SWITCH_KEY = "prf_data_warning_enabled"
        const val DATA_WARNING_BYTES_KEY = "prf_data_warning_bytes"
        const val DATA_LIMIT_SWITCH_KEY = "prf_data_limit_enabled"
        const val DATA_LIMIT_BYTES_KEY = "prf_data_limit_bytes"
        val SUBSCRIBER_ID_PERMISSIONS =
            allOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.MANAGE_NETWORK_POLICY)
    }
}
