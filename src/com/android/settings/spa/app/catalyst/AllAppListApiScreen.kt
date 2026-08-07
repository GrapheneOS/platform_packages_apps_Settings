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

package com.android.settings.spa.app.catalyst

import android.Manifest
import com.android.settings.R
import com.android.settings.applications.InstalledPackageName
import com.android.settings.applications.getPackageInfo
import com.android.settings.flags.Flags
import com.android.settings.spa.app.AllAppListPageProvider
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.ListType

@ProvidePreferenceScreen(AllAppListApiScreen.KEY)
class AllAppListApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        spaRoutePrefix = AllAppListPageProvider.name,
        purpose = R.string.see_all_apps_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }

        tags(APP_FUNCTION_APPS)

        preference(
            key = PRF_KEY_PACKAGE_NAMES,
            purpose = R.string.see_all_apps_package_names_purpose,
            type = ListType.withString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                permissions(Manifest.permission.QUERY_ALL_PACKAGES)
                execute {
                    InstalledPackageName.getCachedOptions(context, apiContext)
                        .filter { it.first.value.isNotEmpty() }
                        .map { it.first.value }
                }
            }
        }

        preference(
            key = PRF_KEY_APP_NAMES,
            purpose = R.string.see_all_apps_app_names_purpose,
            type = ListType.withString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                permissions(Manifest.permission.QUERY_ALL_PACKAGES)
                execute {
                    InstalledPackageName.getCachedOptions(context, apiContext)
                        .filter { it.first.value.isNotEmpty() }
                        .map { it.first.value + ":" + it.second.value }
                }
            }
        }

        preference(
            key = PRF_KEY_APP_VERSIONS,
            purpose = R.string.see_all_apps_app_versions_purpose,
            type = ListType.withString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                permissions(Manifest.permission.QUERY_ALL_PACKAGES)
                execute {
                    InstalledPackageName.getCachedOptions(context, apiContext)
                        .filter { it.first.value.isNotEmpty() }
                        .map {
                            it.first.value +
                                ":" +
                                (context.getPackageInfo(it.first.value)?.versionName ?: "")
                        }
                }
            }
        }
    }

    companion object {
        const val KEY = "all_app_list_screen"
        internal const val PRF_KEY_PACKAGE_NAMES = "prf_package_name_list"
        internal const val PRF_KEY_APP_NAMES = "prf_app_name_list"
        internal const val PRF_KEY_APP_VERSIONS = "prf_app_version_list"
    }
}
