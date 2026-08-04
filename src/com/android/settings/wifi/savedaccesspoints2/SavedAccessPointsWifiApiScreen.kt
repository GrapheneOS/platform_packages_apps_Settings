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
package com.android.settings.wifi.savedaccesspoints2

import android.os.UserManager
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settings.wifi.details.SavedNetwork
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledForUser
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.types.ListType

// LINT.IfChange
@ProvidePreferenceScreen(SavedAccessPointsWifiApiScreen.KEY)
class SavedAccessPointsWifiApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = SavedAccessPointsWifiSettings2::class,
        purpose = R.string.saved_networks_purpose,
    ) {

    private val repository = featureFactory.wifiFeatureProvider.savedNetworkRepository

    init {
        tags(APP_FUNCTION_MOBILE_DATA)

        precondition(R.string.saved_networks_preconditions) {
            val userManager = context.getSystemService(UserManager::class.java)

            if (userManager != null && userManager.isGuestUser) {
                DisabledForUser("Saved networks are not available for guest users")
            } else if (repository.fetchSavedNetworksInfo().isNotEmpty()) {
                Allowed
            } else {
                Custom("No saved networks available", PreconditionStability.UNSTABLE)
            }
        }

        preference(
            key = PREFERENCE_KEY_SAVED_NETWORKS_LIST,
            purpose = R.string.saved_networks_purpose,
            type = ListType(SavedNetwork),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            get { execute { repository.fetchSavedNetworksInfo() } }
        }
    }

    companion object {
        const val KEY = "saved_networks"
        const val PREFERENCE_KEY_SAVED_NETWORKS_LIST = "saved_networks_list"
    }
}
// LINT.ThenChange(SavedAccessPointsWifiSettings2.java)
