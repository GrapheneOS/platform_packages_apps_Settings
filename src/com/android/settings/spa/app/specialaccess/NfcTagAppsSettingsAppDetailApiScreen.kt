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

package com.android.settings.spa.app.specialaccess

import android.os.UserHandle
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.metadata.preferencesapi.category.Category

@ProvidePreferenceScreen(NfcTagAppsSettingsAppDetailApiScreen.KEY, parameterized = true)
class NfcTagAppsSettingsAppDetailApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        purpose = R.string.special_access_nfc_tag_apps_settings_detail_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_APPS)

        parameters {
            parameter(
                name = ARG_PACKAGE_NAME,
                purpose = R.string.app_parameter_purpose,
                required = true,
                type = NfcTagAppsPackageName,
            )

            prepareSpaRoute { params ->
                val packageName = params.getRequired(ARG_PACKAGE_NAME)
                "TogglePermissionAppInfoPage/NfcTagAppsSettings/$packageName/${UserHandle.myUserId()}"
            }
        }
    }

    companion object {
        const val KEY = "nfc_tag_apps_settings_app_detail"
        const val ARG_PACKAGE_NAME = "package"
    }
}
