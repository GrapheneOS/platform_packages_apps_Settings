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

package com.android.settings.network.apn

import androidx.core.net.toUri
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.category.Category

/**
 * The [PreferencesApiScreen] for the APN Edit screen.
 *
 * This screen allows users to edit the details of a specific Access Point Name (APN).
 */
@ProvidePreferenceScreen(ApnEditScreenApi.KEY, parameterized = true)
class ApnEditScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        purpose = R.string.apn_edit_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_MOBILE_DATA)

        parameters {
            parameter(name = PARAMETER_KEY, purpose = R.string.apn_settings, type = ApnKey)

            prepareSpaRoute { keyParameters ->
                val apnData =
                    keyParameters.getTyped<ApnsRepository.ApnKeyData>(PARAMETER_KEY)
                        ?: return@prepareSpaRoute ""
                val uriType = if (apnData.apnId == -1) INSERT_URL else EDIT_URL
                ApnEditPageProvider.getRoute(uriType, apnData.apnUri.toUri(), apnData.subId)
            }
        }
    }

    companion object {
        private const val TAG = "ApnEditScreenApi"
        const val KEY = "Apn_edit_screen"
        const val PARAMETER_KEY = "apn_key"
    }
}
