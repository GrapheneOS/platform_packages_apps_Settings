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

package com.android.settings.fuelgauge

import android.content.Context
import android.os.Process
import androidx.annotation.VisibleForTesting
import com.android.settings.R
import com.android.settings.applications.InstalledPackageName
import com.android.settings.flags.Flags
import com.android.settings.fuelgauge.AdvancedPowerUsageDetail.EXTRA_PACKAGE_NAME
import com.android.settings.fuelgauge.AdvancedPowerUsageDetail.EXTRA_UID
import com.android.settings.fuelgauge.BatteryOptimizeHistoricalLogEntry.Action
import com.android.settings.fuelgauge.BatteryOptimizeUtils.MODE_OPTIMIZED
import com.android.settings.fuelgauge.BatteryOptimizeUtils.MODE_RESTRICTED
import com.android.settings.fuelgauge.BatteryOptimizeUtils.MODE_UNRESTRICTED
import com.android.settings.fuelgauge.batteryusage.BatteryDiffData
import com.android.settings.fuelgauge.batteryusage.PowerUsageAdvancedApiScreen
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.PercentageInt
import com.android.settingslib.metadata.preferencesapi.types.TimeDuration
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

// LINT.IfChange
// TODO(b/497686784): Re-enable this screen in the future with caching enabled.
// @ProvidePreferenceScreen(AdvancedPowerUsageDetailScreen.KEY, parameterized = true)
open class AdvancedPowerUsageDetailScreen :
    PowerUsageDetailBaseApiScreen(key = KEY, fragment = AdvancedPowerUsageDetail::class) {

    @set:VisibleForTesting
    var batteryUsageDataFetcher: suspend (Context) -> BatteryDiffData? = {
        PowerUsageAdvancedApiScreen.getBatteryDiffDataSinceLastFullCharge(it)
    }

    sealed class BatteryDiffDataState {
        object Unretrieved : BatteryDiffDataState()

        data class Retrieved(val data: BatteryDiffData?) : BatteryDiffDataState()
    }

    private suspend fun getBatteryDiffData(context: Context): BatteryDiffData? {
        return if (useCaching) {
            val currentState = cachedBatteryDiffData
            if (currentState is BatteryDiffDataState.Retrieved) {
                currentState.data
            } else {
                val newData = batteryUsageDataFetcher(context)
                cachedBatteryDiffData = BatteryDiffDataState.Retrieved(newData)
                newData
            }
        } else batteryUsageDataFetcher(context)
    }

    init {
        flag { Flags.catalystMigration26q3() }

        // TODO(b/497686784): Re-enable this screen in the future with caching enabled.
        tags(APP_FUNCTION_NONE)

        parameters {
            parameter(
                name = EXTRA_PACKAGE_NAME,
                purpose = R.string.power_background_usage_app_parameter_purpose,
                required = true,
                type = InstalledPackageName(),
            )
            prepareScreenExtras { extras ->
                val packageName = parameters[EXTRA_PACKAGE_NAME] ?: return@prepareScreenExtras
                val userId = Process.myUserHandle().identifier
                val uid =
                    FeatureFactory.appContext.packageManager.getPackageUidAsUser(
                        packageName,
                        userId,
                    )
                extras.putString(EXTRA_PACKAGE_NAME, packageName)
                extras.putInt(EXTRA_UID, uid)
            }
        }

        preference(
            key = SWITCH_KEY,
            purpose = R.string.power_background_usage_toggle_purpose,
            type = AnyBoolean,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    ensureBatteryOptimizeUtilsInitialized()
                    val mode = batteryOptimizeUtils.appOptimizationMode
                    return@execute mode != MODE_RESTRICTED
                }
            }
            set {
                precondition(R.string.power_background_usage_detail_screen_preconditions) {
                    requireBatteryOptimizationModeMutable()
                }

                execute { allowed ->
                    ensureBatteryOptimizeUtilsInitialized()
                    val currentMode = batteryOptimizeUtils.appOptimizationMode
                    val targetMode =
                        when (allowed) {
                            false -> MODE_RESTRICTED
                            true ->
                                if (currentMode == MODE_UNRESTRICTED) MODE_UNRESTRICTED
                                else MODE_OPTIMIZED
                        }
                    if (currentMode != targetMode) {
                        batteryOptimizeUtils.setAppUsageState(targetMode, Action.SETTINGS_API_APPLY)
                    }
                }
            }
        }

        preference(
            key = "battery_usage_screen_time",
            purpose = R.string.battery_usage_screen_time_package_purpose,
            type = TimeDuration,
        ) {
            // Annotating with most restrictive sensitivity as get is fine,
            // but set sensitivity is not yet reviewed
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            get {
                execute {
                    // TODO(b/508098845): Handle display of default values better in device state
                    // response
                    val background = getBatteryDiffData(context)
                    val packageName = parameters[EXTRA_PACKAGE_NAME]
                    val appEntry =
                        background?.appDiffEntryList?.find { it.packageName == packageName }
                    (TimeUnit.MILLISECONDS.toSeconds(appEntry?.mScreenOnTimeInMs ?: 0)).seconds
                }
            }
        }

        preference(
            key = "battery_usage_background_time",
            purpose = R.string.battery_usage_background_time_package_purpose,
            type = TimeDuration,
        ) {
            // Annotating with most restrictive sensitivity as get is fine,
            // but set sensitivity is not yet reviewed
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            get {
                execute {
                    val background = getBatteryDiffData(context)
                    val packageName = parameters[EXTRA_PACKAGE_NAME]
                    val appEntry =
                        background?.appDiffEntryList?.find { it.packageName == packageName }
                    val total =
                        (appEntry?.mBackgroundUsageTimeInMs ?: 0) +
                            (appEntry?.mForegroundServiceUsageTimeInMs ?: 0)
                    (TimeUnit.MILLISECONDS.toSeconds(total)).seconds
                }
            }
        }

        preference(
            key = "battery_usage_percentage",
            purpose = R.string.battery_usage_percentage_package_purpose,
            type = PercentageInt,
        ) {
            // Annotating with most restrictive sensitivity as get is fine,
            // but set sensitivity is not yet reviewed
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            get {
                execute {
                    val background = getBatteryDiffData(context)
                    val packageName = parameters[EXTRA_PACKAGE_NAME]
                    val appEntry =
                        background?.appDiffEntryList?.find { it.packageName == packageName }
                    val percentage =
                        (appEntry?.percentage ?: 0.0) + (appEntry?.adjustPercentageOffset ?: 0.0)
                    percentage.roundToInt()
                }
            }
        }
    }

    companion object {
        const val KEY = "advanced_power_usage_detail"
        const val SWITCH_KEY = "background_usage_allowability_switch"
        var cachedBatteryDiffData: BatteryDiffDataState = BatteryDiffDataState.Unretrieved
        var useCaching = false
            set(value) {
                cachedBatteryDiffData = BatteryDiffDataState.Unretrieved
                field = value
            }
    }
}
// LINT.ThenChange(AdvancedPowerUsageDetail.java)
