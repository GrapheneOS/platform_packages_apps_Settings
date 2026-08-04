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

package com.android.settings.display

import android.Manifest.permission.WRITE_SETTINGS
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.res.Resources
import android.os.UserManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.RestrictedLockUtilsInternal
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.preconditions.reusable.NoUserRestriction
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithString

// LINT.IfChange
@ProvidePreferenceScreen(ScreenTimeoutApiScreen.KEY)
class ScreenTimeoutApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.DISPLAY,
        fragment = ScreenTimeoutSettings::class,
        purpose = R.string.screen_timeout_purpose,
        alreadyPartiallyMigrated = ScreenTimeoutScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }
        precondition(NoUserRestriction(UserManager.DISALLOW_CONFIG_SCREEN_TIMEOUT))

        preference(
            key = PREFERENCE_KEY,
            purpose = R.string.current_screen_timeout_purpose,
            // TODO(b/541174412): figure out a support type in the infra.
            type = CustomEnum(ScreenTimeoutOption::class, R.string.current_screen_timeout_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val currentTimeout =
                        Settings.System.getLong(
                            context.contentResolver,
                            Settings.System.SCREEN_OFF_TIMEOUT,
                            ScreenTimeoutSettings.FALLBACK_SCREEN_TIMEOUT_VALUE.toLong(),
                        )
                    ScreenTimeoutOption.entries.find { it.asApiValue.toLong() == currentTimeout }
                        ?: ScreenTimeoutOption.SECONDS_30
                }
            }

            set {
                permissions(WRITE_SETTINGS)
                valuePrecondition(R.string.screen_timeout_value_precondition) { value ->
                    // TODO(b/541134665): Fix the wrong type of the valuePrecondition.
                    if (value.toLong() <= getMaxScreenTimeout(context, userId)) {
                        Allowed
                    } else {
                        EnterpriseRestriction(R.string.disabled_by_policy_title)
                    }
                }
                execute { value ->
                    Settings.System.putLong(
                        context.contentResolver,
                        Settings.System.SCREEN_OFF_TIMEOUT,
                        value.asApiValue.toLong(),
                    )
                }
            }
        }
    }

    internal fun getMaxScreenTimeout(context: Context, userId: Int): Long {
        var adminMaxTimeout = Long.MAX_VALUE
        var configMaxTimeout = Long.MAX_VALUE
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        if (dpm != null) {
            val info =
                dpm.getEnforcingAdminsForPolicy(
                    DevicePolicyIdentifiers.MAX_TIME_TO_LOCK_POLICY,
                    userId,
                )
            if (
                info.isEnforced ||
                    RestrictedLockUtilsInternal.checkIfMaximumTimeToLockIsSet(context) != null
            ) {
                adminMaxTimeout = dpm.getMaximumTimeToLock(null, userId)
            }
        }
        try {
            configMaxTimeout =
                context.resources.getInteger(R.integer.config_max_screen_timeout).toLong()
        } catch (_: Resources.NotFoundException) {
            // Do nothing
        }
        return minOf(adminMaxTimeout, configMaxTimeout)
    }

    companion object {
        const val KEY = "api_screen_timeout"
        const val PREFERENCE_KEY = "prf_screen_timeout_selector"
    }
}

internal enum class ScreenTimeoutOption(override val asApiValue: Int, private val index: Int) :
    EnumApiWithString<Int> {
    SECONDS_15(15000, 0),
    SECONDS_30(30000, 1),
    MINUTE_1(60000, 2),
    MINUTES_2(120000, 3),
    MINUTES_5(300000, 4),
    MINUTES_10(600000, 5),
    MINUTES_30(1800000, 6);

    override val purpose: String
        get() =
            FeatureFactory.appContext.resources
                .getStringArray(R.array.screen_timeout_entries)[index]
}
// LINT.ThenChange(ScreenTimeoutSettings.java, ScreenTimeoutPreferenceController.java,
// ScreenTimeoutScreen.kt)
