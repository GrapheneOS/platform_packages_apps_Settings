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

package com.android.settings.api

import android.content.Context
import com.android.settings.fuelgauge.batteryusage.BatteryUtilsRepository
import com.android.settings.fuelgauge.batteryusage.FuelGaugeInternalApi
import com.android.settings.notification.NotificationInternalApi
import com.android.settings.notification.NotificationRepository
import com.android.settingslib.datastore.ApiContext

/** A [ApiContext] implementation for Settings, which uses a Android [Context] */
class SettingsApiContext
@OptIn(FuelGaugeInternalApi::class, NotificationInternalApi::class)
@JvmOverloads
constructor(
    val context: Context,
    @property:FuelGaugeInternalApi
    val batteryUtils: BatteryUtilsRepository = BatteryUtilsRepository(context),
    @property:NotificationInternalApi
    val notificationRepository: NotificationRepository = NotificationRepository(context),
) : ApiContext {
    override fun getString(resId: Int): String = context.getString(resId)
}

fun ApiContext.asSettings() = this as SettingsApiContext
