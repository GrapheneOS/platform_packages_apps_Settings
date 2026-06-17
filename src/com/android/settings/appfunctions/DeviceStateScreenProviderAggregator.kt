/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.appfunctions

import android.app.appsearch.GenericDocument
import com.android.settings.appfunctions.executors.DeviceStateExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Aggregates results from multiple [DeviceStateExecutor]s that provide device state screens. */
class DeviceStateScreenProviderAggregator(private val executors: List<DeviceStateExecutor>) :
    DeviceStateAggregator(executors) {
    override suspend fun aggregate(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument,
        deviceLocale: String,
    ): Any {
        return when (appFunctionType) {
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS -> {
                val executorResults = coroutineScope {
                    executors
                        .map { executor ->
                            async {
                                executor.execute(appFunctionType, params)
                                    as DeviceStateScreensProviderExecutorResult
                            }
                        }
                        .awaitAll()
                }

                val allScreens = executorResults.flatMap { it.screens }

                allScreens
            }
            else ->
                throw IllegalArgumentException("Unsupported app function type: $appFunctionType")
        }
    }
}
