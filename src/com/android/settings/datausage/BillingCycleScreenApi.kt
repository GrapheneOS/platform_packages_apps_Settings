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

import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.unsafe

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

        val subscriptionRepository = featureFactory.telephonyFeatureProvider.subscriptionRepository

        parameters {
            parameter(
                name = PARAM_KEY,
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
            prepareScreenExtras { parameters, extras ->
                val subIdString = parameters.values[PARAM_KEY]
                if (subIdString != null) {
                    val subId = subIdString.toInt()
                    extras.putInt(PARAM_KEY, subId)
                }
            }
        }
    }

    companion object {
        const val KEY = "api_billing_preference_catalyst"
        const val PARAM_KEY = Settings.EXTRA_SUB_ID
    }
}
