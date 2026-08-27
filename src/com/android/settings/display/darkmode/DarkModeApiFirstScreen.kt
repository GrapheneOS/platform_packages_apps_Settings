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

package com.android.settings.display.darkmode

import android.Manifest
import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.location.LocationManager
import android.os.PowerManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.fuelgauge.batterysaver.BatterySaverPreference
import com.android.settings.fuelgauge.batterysaver.BatterySaverScreen
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.MUSTPASS_SET
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes
import com.android.settingslib.metadata.preferencesapi.types.TimeOfDay
import java.time.LocalTime

// LINT.IfChange
@ProvidePreferenceScreen(DarkModeApiFirstScreen.KEY)
class DarkModeApiFirstScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.DISPLAY,
        fragment = DarkModeSettingsFragment::class,
        purpose = R.string.dark_ui_mode_purpose_api,
        alreadyPartiallyMigrated = DarkModeScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        preference(
            key = RADIO_PREFERENCE_KEY,
            purpose = R.string.dark_theme_mode_selector_purpose,
            type =
                CustomEnum(
                    DarkThemeMode::class,
                    R.string.dark_theme_mode_selector_customenum_description,
                ),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val isExpanded =
                        Settings.Secure.getInt(
                            context.contentResolver,
                            Settings.Secure.ACCESSIBILITY_FORCE_INVERT_COLOR_ENABLED,
                            STANDARD_DARK_THEME,
                        ) == EXPANDED_DARK_THEME

                    if (isExpanded) {
                        DarkThemeMode.EXPANDED
                    } else {
                        DarkThemeMode.STANDARD
                    }
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    var darkThemeMode = STANDARD_DARK_THEME
                    when (value) {
                        DarkThemeMode.STANDARD -> darkThemeMode = STANDARD_DARK_THEME
                        DarkThemeMode.EXPANDED -> darkThemeMode = EXPANDED_DARK_THEME
                    }
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.ACCESSIBILITY_FORCE_INVERT_COLOR_ENABLED,
                        darkThemeMode,
                    )
                }
            }
        }

        preference(
            key = DARK_THEME_START_TIME,
            purpose = R.string.dark_theme_start_time_purpose,
            type = TimeOfDay,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            tags(MUSTPASS_SET)
            permissions(Manifest.permission.MODIFY_DAY_NIGHT_MODE)

            precondition(R.string.dark_theme_custom_time_precondition) {
                val uiModeManager = context.getSystemService(UiModeManager::class.java)
                if (
                    uiModeManager?.nightMode == UiModeManager.MODE_NIGHT_CUSTOM &&
                        uiModeManager.nightModeCustomType ==
                            UiModeManager.MODE_NIGHT_CUSTOM_TYPE_SCHEDULE
                ) {
                    Allowed
                } else {
                    InvalidPreference(
                        otherPreferenceScreenKey = KEY,
                        otherPreferenceKey = DarkModeSchedulePreference.KEY,
                        reason = R.string.dark_theme_custom_time_invalid_preference,
                    )
                }
            }

            get {
                execute {
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.customNightModeStart ?: LocalTime.of(0, 0)
                }
            }

            set {
                precondition(R.string.dark_theme_power_saver_precondition) {
                    if (!context.isPowerSaveMode()) {
                        Allowed
                    } else {
                        InvalidPreference(
                            otherPreferenceScreenKey = BatterySaverScreen.KEY,
                            otherPreferenceKey = BatterySaverPreference.KEY,
                            reason = R.string.api_dark_theme_screen_invalid_preference,
                        )
                    }
                }
                execute { value ->
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.customNightModeStart = value
                }
            }
        }

        preference(
            key = DARK_THEME_END_TIME,
            purpose = R.string.dark_theme_end_time_purpose,
            type = TimeOfDay,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            tags(MUSTPASS_SET)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            permissions(Manifest.permission.MODIFY_DAY_NIGHT_MODE)
            precondition(R.string.dark_theme_custom_time_precondition) {
                val uiModeManager = context.getSystemService(UiModeManager::class.java)
                if (
                    uiModeManager?.nightMode == UiModeManager.MODE_NIGHT_CUSTOM &&
                        uiModeManager.nightModeCustomType ==
                            UiModeManager.MODE_NIGHT_CUSTOM_TYPE_SCHEDULE
                ) {
                    Allowed
                } else {
                    InvalidPreference(
                        otherPreferenceScreenKey = KEY,
                        otherPreferenceKey = DARK_THEME_AUTO_MODE,
                        reason = R.string.dark_theme_custom_time_invalid_preference,
                    )
                }
            }

            get {
                execute {
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.customNightModeEnd ?: LocalTime.of(0, 0)
                }
            }

            set {
                precondition(R.string.dark_theme_power_saver_precondition) {
                    if (!context.isPowerSaveMode()) {
                        Allowed
                    } else {
                        InvalidPreference(
                            otherPreferenceScreenKey = BatterySaverScreen.KEY,
                            otherPreferenceKey = BatterySaverPreference.KEY,
                            reason = R.string.api_dark_theme_screen_invalid_preference,
                        )
                    }
                }

                execute { value ->
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.customNightModeEnd = value
                }
            }
        }

        preference(
            key = DARK_THEME_ACTIVATED,
            purpose = R.string.dark_ui_activated_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            tags(MUSTPASS_SET)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            permissions(Manifest.permission.MODIFY_DAY_NIGHT_MODE)
            get {
                execute {
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                }
            }
            set {
                precondition(R.string.dark_theme_power_saver_precondition) {
                    if (!context.isPowerSaveMode()) {
                        Allowed
                    } else {
                        InvalidPreference(
                            otherPreferenceScreenKey = BatterySaverScreen.KEY,
                            otherPreferenceKey = BatterySaverPreference.KEY,
                            reason = R.string.api_dark_theme_screen_invalid_preference,
                        )
                    }
                }
                execute { value ->
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.setNightModeActivated(value)
                }
            }
        }

        preference(
            key = DARK_THEME_AUTO_MODE,
            purpose = R.string.dark_ui_auto_mode_purpose,
            type = CustomEnum(DarkThemeAutoMode::class, R.string.dark_ui_auto_mode_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            tags(MUSTPASS_SET)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            permissions(Manifest.permission.MODIFY_DAY_NIGHT_MODE)
            get { execute { context.getDarkThemeAutoMode() } }
            set {
                precondition(R.string.dark_theme_power_saver_precondition) {
                    if (!context.isPowerSaveMode()) {
                        Allowed
                    } else {
                        InvalidPreference(
                            otherPreferenceScreenKey = BatterySaverScreen.KEY,
                            otherPreferenceKey = BatterySaverPreference.KEY,
                            reason = R.string.api_dark_theme_screen_invalid_preference,
                        )
                    }
                }
                valuePrecondition(R.string.night_display_auto_mode_twilight_location_disabled) {
                    value ->
                    val autoMode = DarkThemeAutoMode.entries.firstOrNull { it.asApiValue == value }
                    if (autoMode == DarkThemeAutoMode.TWILIGHT && !context.isLocationEnabled) {
                        Custom(
                            R.string.night_display_auto_mode_twilight_location_disabled,
                            stability = Stability.UNSTABLE,
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value -> context.setDarkThemeAutoMode(value) }
            }
        }
    }

    private fun Context.getDarkThemeAutoMode(): DarkThemeAutoMode {
        val uiModeManager =
            getSystemService(UiModeManager::class.java) ?: return DarkThemeAutoMode.NEVER
        return when (uiModeManager.nightMode) {
            UiModeManager.MODE_NIGHT_AUTO -> DarkThemeAutoMode.TWILIGHT
            UiModeManager.MODE_NIGHT_CUSTOM -> {
                val isCustomBedtime =
                    BedtimeSettings(this).getBedtimeSettingsIntent() != null &&
                        (uiModeManager.nightModeCustomType ==
                            UiModeManager.MODE_NIGHT_CUSTOM_TYPE_BEDTIME)
                if (isCustomBedtime) DarkThemeAutoMode.BEDTIME else DarkThemeAutoMode.CUSTOM_TIME
            }
            else -> DarkThemeAutoMode.NEVER
        }
    }

    private fun Context.setDarkThemeAutoMode(mode: DarkThemeAutoMode) {
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        when (mode) {
            DarkThemeAutoMode.NEVER -> {
                val isNightMode =
                    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                uiModeManager.nightMode =
                    if (isNightMode) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
            }
            DarkThemeAutoMode.TWILIGHT -> {
                uiModeManager.nightMode = UiModeManager.MODE_NIGHT_AUTO
            }
            DarkThemeAutoMode.CUSTOM_TIME -> {
                uiModeManager.nightModeCustomType = UiModeManager.MODE_NIGHT_CUSTOM_TYPE_SCHEDULE
                uiModeManager.nightMode = UiModeManager.MODE_NIGHT_CUSTOM
            }
            DarkThemeAutoMode.BEDTIME -> {
                uiModeManager.nightModeCustomType = UiModeManager.MODE_NIGHT_CUSTOM_TYPE_BEDTIME
                uiModeManager.nightMode = UiModeManager.MODE_NIGHT_CUSTOM
            }
        }
    }

    companion object {
        const val KEY = "api_dark_ui_mode"
        internal const val RADIO_PREFERENCE_KEY = "prf_dark_theme_mode"
        internal const val STANDARD_DARK_THEME = 0
        internal const val EXPANDED_DARK_THEME = 1
        internal const val DARK_THEME_START_TIME = "prf_dark_theme_start_time"
        internal const val DARK_THEME_END_TIME = "prf_dark_theme_end_time"
        internal const val DARK_THEME_ACTIVATED = "prf_dark_theme_activated"
        internal const val DARK_THEME_AUTO_MODE = "prf_dark_theme_auto_mode"

        private fun Context.isPowerSaveMode() =
            getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

        private val Context.isLocationEnabled: Boolean
            get() = getSystemService(LocationManager::class.java)?.isLocationEnabled == true
    }
}

// LINT.ThenChange(DarkModeScreen.kt,
//                 StandardDarkModeSelectorPreference.kt,
//                 ExpandedDarkModeSelectorPreference.kt,
//                 DarkModeCustomTimePreference.kt)

internal enum class DarkThemeMode(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    STANDARD(
        DarkModeApiFirstScreen.STANDARD_DARK_THEME,
        R.string.accessibility_standard_dark_theme_title,
    ),
    EXPANDED(
        DarkModeApiFirstScreen.EXPANDED_DARK_THEME,
        R.string.accessibility_expanded_dark_theme_title,
    ),
}

enum class DarkThemeAutoMode(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    NEVER(0, R.string.dark_ui_auto_mode_never),
    CUSTOM_TIME(1, R.string.dark_ui_auto_mode_custom),
    TWILIGHT(2, R.string.dark_ui_auto_mode_auto),
    BEDTIME(3, R.string.dark_ui_auto_mode_custom_bedtime),
}
