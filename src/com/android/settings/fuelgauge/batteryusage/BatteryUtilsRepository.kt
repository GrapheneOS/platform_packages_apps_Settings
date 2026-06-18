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
import androidx.annotation.OpenForTesting
import com.android.settings.api.ApiCache
import com.android.settings.api.asSettings
import com.android.settingslib.datastore.ApiContext
import java.util.concurrent.atomic.AtomicBoolean


/**
 * Repository layer for interacting with Battery-related values.
 */
@OpenForTesting
open class BatteryUtilsRepository (
    private val context: Context,
    private val batteryUtilsDataSource: BatteryUtilsDataSource = BatteryUtilsDataSource(context)
) {
    @FuelGaugeInternalApi
    open val batteryDiffDataSinceLastFullCharge = ApiCache("BatteryUtils_getBatteryDiffDataSinceLastFullCharge") {
        batteryUtilsDataSource.getBatteryDiffDataSinceLastFullCharge()
    }

    private val hasRefreshPowerAllowlistBackendBeenCalled = AtomicBoolean(false)

    @FuelGaugeInternalApi
    open fun refreshPowerAllowlistBackend() {
        if(!hasRefreshPowerAllowlistBackendBeenCalled.getAndSet(true)) {
            batteryUtilsDataSource.refreshPowerAllowlistBackend()
        }
    }
}

@RequiresOptIn(
    level = RequiresOptIn.Level.ERROR,
    message = "This API is restricted to the com.android.settings.fuelgauge package."
)
@Retention(AnnotationRetention.BINARY)
annotation class FuelGaugeInternalApi

@OptIn(FuelGaugeInternalApi::class)
fun ApiContext.asBattery() = this.asSettings().batteryUtils