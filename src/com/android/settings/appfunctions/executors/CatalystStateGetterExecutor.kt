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

package com.android.settings.appfunctions.executors

import android.app.appsearch.GenericDocument
import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.annotation.Keep
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateItemProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateItemsProviderExecutorResult
import com.android.settings.appfunctions.utils.determineParamName
import com.android.settings.appfunctions.utils.getPreference
import com.android.settings.appfunctions.utils.getPreferences
import com.android.settings.appfunctions.utils.settingsPreferenceValueToString
import com.android.settingslib.metadata.KeyParameters
import com.android.settingslib.metadata.PreferenceCoordinate
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.utils.applications.AppUtils
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItemResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A [DeviceStateExecutor] that provides device state items from Catalyst. */
@Keep
class CatalystStateGetterExecutor(private val context: Context) : DeviceStateExecutor {
    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateExecutorResult =
        withContext(Dispatchers.IO) {
            if (params == null) {
                throw IllegalArgumentException("Provided params are null.")
            }

            if (appFunctionType == DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS) {
                val unparsedParamsArray =
                    params.getPropertyDocumentArray(GET_DEVICE_STATE_ITEMS_PARAMS)
                        ?: emptyArray()
                val keys: List<String> = unparsedParamsArray.mapNotNull { itemParams ->
                    itemParams.getPropertyString(PREFERENCE_KEY)
                }

                if (keys.isEmpty()) {
                    return@withContext DeviceStateItemsProviderExecutorResult(emptyList())
                }

                val coordinates =
                    keys.map { fullKey ->
                        val keyParts = fullKey.split("/", limit = 2)
                        val screenKey = keyParts[0]
                        val key = keyParts.getOrElse(1) { fullKey }
                        PreferenceCoordinate(screenKey, keyParameters = null, key = key)
                    }

                val preferenceDetailsMap = getPreferences(context, coordinates)

                val items = preferenceDetailsMap.mapNotNull { (coord, details) ->
                    if (details != null) {
                        val fullKey = "${coord.screenKey}/${coord.key}"
                        val errorPrefix = if (details.hasError) "Error: " else ""
                        val jsonValueString =
                            settingsPreferenceValueToString(details.settingsPreferenceValue)
                        DeviceStateItem(
                            key = fullKey,
                            purpose = fullKey,
                            jsonValue = "$errorPrefix$jsonValueString",
                        )
                    } else null
                }
                return@withContext DeviceStateItemsProviderExecutorResult(items = items)
            }

            check(appFunctionType == DeviceStateAppFunctionType.GET_DEVICE_STATE) {
                "Requesting getSetDeviceStateItemParams for a $appFunctionType params."
            }

            val unparsedParams =
                requireNotNull(params.getPropertyDocument(GET_DEVICE_STATE_ITEM_PARAMS)) {
                    "Missing getDeviceStateItemParams in the request: $params"
                }

            val fullKey = unparsedParams.getPropertyString(PREFERENCE_KEY)
            requireNotNull(fullKey) { "Missing key in parameters $params" }

            val keyParts = fullKey.split("/", limit = 2)
            val screenKey = keyParts[0]
            val key = keyParts.getOrElse(1) { fullKey }

            val itemizationKeys =
                unparsedParams.getPropertyStringArray(ITEMIZATION_KEYS)?.toList() ?: emptyList()

            val keyParameters =
                if (itemizationKeys.isNotEmpty()) {
                    val paramName = determineParamName(screenKey)
                    if (paramName != null) {
                        Log.d(TAG, "Determined paramName: $paramName for screen: $screenKey")
                        KeyParameters(mapOf(paramName to itemizationKeys.joinToString(",")))
                    } else {
                        null
                    }
                } else {
                    null
                }

            val value = getPreference(context, screenKey, key, keyParameters)
            requireNotNull(value) { "Key [$fullKey] not found" }
            val errorPrefix = if (value.hasError) "Error: " else ""
            val jsonValueString = settingsPreferenceValueToString(value.settingsPreferenceValue)
            val item =
                DeviceStateItem(
                    key = fullKey,
                    purpose = fullKey,
                    jsonValue = "$errorPrefix$jsonValueString",
                )
            val itemResponse = DeviceStateItemResponse(deviceStateItem = item)

            DeviceStateItemProviderExecutorResult(result = itemResponse)
        }

    companion object {
        private const val TAG = "CatalystStateGetterExecutor"

        private const val GET_DEVICE_STATE_ITEM_PARAMS = "getDeviceStateItemParams"
        private const val GET_DEVICE_STATE_ITEMS_PARAMS = "getDeviceStateItemsParams"
        private const val PREFERENCE_KEY = "key"
        private const val ITEMIZATION_KEYS = "itemizationKeys"
    }
}
