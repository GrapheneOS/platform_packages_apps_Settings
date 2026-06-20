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

package com.android.settings.fuelgauge.batteryusage

import android.content.Context
import android.util.Log
import androidx.annotation.OpenForTesting
import com.android.settings.fuelgauge.batteryusage.BatteryChartViewModel.SELECTED_INDEX_ALL
import com.android.settingslib.fuelgauge.PowerAllowlistBackend
import kotlinx.coroutines.CompletableDeferred

/**
 * Wrapper of expensive calls to battery data services
 */
@OpenForTesting
open class BatteryUtilsDataSource (private val context: Context) {
    /**
     * Gets the object with the battery differences since the last time the device was charged
     */
    open suspend fun getBatteryDiffDataSinceLastFullCharge(): BatteryDiffData? {
        val deferredResult = CompletableDeferred<Map<Long, BatteryDiffData>?>()
        val batteryLevelData =
            DataProcessManager.getBatteryLevelData(
                context,
                null,
                UserIdsSeries(context, /* isNonUIRequest= */ false),
                /* isFromPeriodJob= */ false,
            ) { diffDataMap ->
                deferredResult.complete(diffDataMap)
            }
        Log.d(TAG, "batteryLevelData: $batteryLevelData")

        val batteryDiffDataMap = deferredResult.await()
        Log.d(TAG, "batteryDiffDataMap: $batteryDiffDataMap")

        if (batteryLevelData == null || batteryDiffDataMap == null) {
            Log.w(TAG, "Battery level data or diff data map is null")
            return null
        }
        val batteryUsageMap =
            DataProcessor.generateBatteryUsageMap(context, batteryDiffDataMap, batteryLevelData)
        if (batteryUsageMap == null) {
            Log.w(TAG, "Failed to generate batteryUsageMap")
            return null
        }
        return batteryUsageMap[SELECTED_INDEX_ALL]?.get(SELECTED_INDEX_ALL)
    }
    open fun refreshPowerAllowlistBackend() {
        PowerAllowlistBackend.getInstance(context).refreshList()
    }
    companion object {
        const val TAG = "BatteryUtilsDataSource"
    }
}