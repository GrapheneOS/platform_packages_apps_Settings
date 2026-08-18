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

package com.android.settings.applications

import android.Manifest
import android.content.Context
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.types.TimeDuration
import com.android.settingslib.metadata.preferencesapi.unsafe
import kotlin.time.Duration.Companion.milliseconds

// LINT.IfChange
@ProvidePreferenceScreen(RecentAppsApiScreen.KEY, parameterized = true)
open class RecentAppsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        fragment = AppDashboardFragment::class,
        purpose = R.string.recently_opened_apps_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q4() }

        parameters {
            parameter(
                name = PARAM_PACKAGE,
                purpose = R.string.recently_opened_apps_package_purpose,
                required = true,
                type =
                    GeneratedParameterType(
                        R.string.recently_opened_apps_package_purpose,
                        key = "RecentAppPackage",
                    ) {
                        getRecentAppsMap(context, RECENT_APP_COUNT).keys.map { pkg ->
                            GeneratedValue(pkg.unsafe(), pkg.unsafe())
                        }
                    },
            )
        }

        permissions(Manifest.permission.PACKAGE_USAGE_STATS)

        tags(APP_FUNCTION_APPS)

        precondition(R.string.recently_opened_apps_precondition) {
            val packageName = parameters.getRequired(PARAM_PACKAGE)
            val recentAppsMap = getRecentAppsMap(context, RECENT_APP_COUNT)
            if (recentAppsMap.containsKey(packageName)) {
                Allowed
            } else {
                Custom(
                    R.string.recently_opened_apps_not_recent_reason,
                    stability = Stability.UNSTABLE,
                )
            }
        }

        preference(
            key = KEY_LAST_USED_TIME,
            purpose = R.string.app_last_used_time_purpose,
            type = TimeDuration,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                permissions(Manifest.permission.PACKAGE_USAGE_STATS)
                execute {
                    val packageName = parameters.getRequired(PARAM_PACKAGE)
                    val recentAppsMap = getRecentAppsMap(context, RECENT_APP_COUNT)
                    val wrapper =
                        recentAppsMap[packageName]
                            ?: error(
                                "Recent app usage stats not available for package: $packageName"
                            )
                    val stats =
                        wrapper.mUsageStats
                            ?: error("Usage stats missing for package: $packageName")
                    (getCurrentTimeMillis() - stats.lastTimeUsed)
                        .milliseconds
                        .coerceAtLeast(0.milliseconds)
                }
            }
        }
    }

    /** Open for unit test mocking. */
    @androidx.annotation.VisibleForTesting
    open fun getCurrentTimeMillis(): Long = System.currentTimeMillis()

    /** Open for unit test mocking. */
    @androidx.annotation.VisibleForTesting
    open fun getRecentAppsMap(
        context: Context,
        limit: Int,
    ): Map<String, RecentAppStatsMixin.UsageStatsWrapper> {
        val mixin = RecentAppStatsMixin(context, limit, /* excludeProfiles= */ true)
        mixin.loadDisplayableRecentApps(limit)
        return mixin.recentApps
            .mapNotNull { wrapper ->
                val pkg = wrapper.mUsageStats?.packageName ?: return@mapNotNull null
                pkg to wrapper
            }
            .toMap()
    }

    companion object {
        const val KEY = "recently_opened_apps_screen"
        const val PARAM_PACKAGE = "package"
        const val KEY_LAST_USED_TIME = "last_used_time"
        private const val RECENT_APP_COUNT = AppsPreferenceController.SHOW_RECENT_APP_COUNT
    }
}
// LINT.ThenChange(AppsPreferenceController.java)
