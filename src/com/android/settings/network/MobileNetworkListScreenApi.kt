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

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category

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

    init {
        flag { Flags.catalystMigration26q4() }
    }

    companion object {
        private const val TAG = "MobileNetworkListScreenApi"
        // Will change the name after MobileNetworkListScreen is removed.
        const val KEY = "api_mobile_network_list"
    }
}
