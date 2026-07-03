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
import android.content.Intent
import android.util.Log
import androidx.annotation.Keep
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateItemProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateItemsProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateScreensProviderExecutorResult
import com.android.settings.appfunctions.utils.buildDescriptionParagraph
import com.android.settings.appfunctions.utils.determineParamName
import com.android.settings.appfunctions.utils.getPreference
import com.android.settings.appfunctions.utils.getPreferences
import com.android.settings.appfunctions.utils.settingsPreferenceValueToString
import com.android.settingslib.metadata.KeyParameters
import com.android.settingslib.metadata.PreferenceCoordinate
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.accessPreconditionsAsString
import com.android.settingslib.metadata.getPreferencePurpose
import com.android.settingslib.metadata.getPreferenceScreenTitle
import com.android.settingslib.metadata.getTrampolinedLaunchIntent
import com.android.settingslib.metadata.isExposable
import com.android.settingslib.metadata.stableAccessPreconditionFailuresAsString
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItemResponse
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A [DeviceStateExecutor] that provides device state items and screens from Catalyst. */
@Keep
class CatalystStateGetterExecutor(private val context: Context) : DeviceStateExecutor {
    private val apiContext by lazy { PreferenceScreenRegistry.apiContextGenerator(context) }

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
                    params.getPropertyDocumentArray(GET_DEVICE_STATE_ITEMS_PARAMS) ?: emptyArray()
                val coordinates =
                    unparsedParamsArray.mapNotNull { itemParams ->
                        val fullKey =
                            itemParams.getPropertyString(PREFERENCE_KEY) ?: return@mapNotNull null
                        val keyParts = fullKey.split("/", limit = 2)
                        val screenKey = keyParts[0]
                        val key = keyParts.getOrElse(1) { fullKey }

                        val itemizationKeys =
                            itemParams.getPropertyStringArray(ITEMIZATION_KEYS)?.toList()
                                ?: emptyList()
                        val keyParameters =
                            if (itemizationKeys.isNotEmpty()) {
                                val paramName = determineParamName(screenKey)
                                if (paramName != null) {
                                    KeyParameters(
                                        mapOf(paramName to itemizationKeys.joinToString(","))
                                    )
                                } else {
                                    null
                                }
                            } else {
                                null
                            }
                        PreferenceCoordinate(screenKey, keyParameters = keyParameters, key = key)
                    }

                if (coordinates.isEmpty()) {
                    return@withContext DeviceStateItemsProviderExecutorResult(emptyList())
                }

                val preferenceDetailsMap = getPreferences(context, coordinates)

                val items =
                    preferenceDetailsMap.mapNotNull { (coord, details) ->
                        if (details != null) {
                            val fullKey = "${coord.screenKey}/${coord.key}"
                            val paramValue = coord.getParamValue()
                            val responseKey =
                                if (paramValue != null) {
                                    "$fullKey:itemized[\"$paramValue\"]"
                                } else {
                                    fullKey
                                }
                            val errorPrefix = if (details.hasError) "Error: " else ""
                            val jsonValueString =
                                settingsPreferenceValueToString(details.settingsPreferenceValue)
                            DeviceStateItem(
                                key = responseKey,
                                purpose = details.purpose ?: responseKey,
                                jsonValue = "$errorPrefix$jsonValueString",
                            )
                        } else null
                    }
                return@withContext DeviceStateItemsProviderExecutorResult(items = items)
            }

            if (appFunctionType == DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS) {
                val unparsedParamsArray =
                    params.getPropertyDocumentArray(GET_DEVICE_STATE_SCREENS_PARAMS) ?: emptyArray()
                val screenKeys: List<String> =
                    unparsedParamsArray.mapNotNull { itemParams ->
                        itemParams.getPropertyString(SCREEN_KEY)
                    }

                if (screenKeys.isEmpty()) {
                    return@withContext DeviceStateScreensProviderExecutorResult(emptyList())
                }

                val screens =
                    screenKeys.map { screenKey ->
                        val isParameterized =
                            PreferenceScreenRegistry.isParameterized(context, screenKey)
                        val screenMetadata =
                            PreferenceScreenRegistry.createScreenInstanceForMetadata(
                                context,
                                screenKey,
                                apiContext,
                            )
                        if (
                            screenMetadata != null &&
                                screenMetadata.isExposable(context) &&
                                screenMetadata.isFlagEnabled(context)
                        ) {
                            val launchingIntent =
                                screenMetadata
                                    .getTrampolinedLaunchIntent(null)
                                    .apply {
                                        if (isParameterized) {
                                            putExtra(
                                                PreferenceScreenMetadata.EXTRA_ITEMIZATION,
                                                ITEMIZATION_PLACEHOLDER,
                                            )
                                        }
                                    }
                                    .toUri(Intent.URI_INTENT_SCHEME)

                            val description =
                                buildDescriptionParagraph(
                                    if (isParameterized) ""
                                    else
                                        screenMetadata.getPreferenceScreenTitle(context)?.toString()
                                            ?: "",
                                    screenMetadata.getPreferencePurpose(context),
                                    screenMetadata.accessPreconditionsAsString(context),
                                    screenMetadata.stableAccessPreconditionFailuresAsString(
                                        context,
                                        apiContext,
                                    ),
                                )

                            DeviceStateScreen(
                                description = description,
                                intentUri = launchingIntent,
                                screenKey = screenKey,
                            )
                        } else {
                            throw IllegalArgumentException("Screen key not found: $screenKey")
                        }
                    }
                return@withContext DeviceStateScreensProviderExecutorResult(screens = screens)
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

            val paramName = determineParamName(screenKey)
            val paramValue =
                if (paramName != null && itemizationKeys.isNotEmpty()) {
                    itemizationKeys.joinToString(",")
                } else {
                    null
                }

            val keyParameters =
                if (paramValue != null && paramName != null) {
                    Log.d(TAG, "Determined paramName: $paramName for screen: $screenKey")
                    KeyParameters(mapOf(paramName to paramValue))
                } else {
                    null
                }

            val value = getPreference(context, screenKey, key, keyParameters)
            requireNotNull(value) { "Key [$fullKey] not found" }
            val errorPrefix = if (value.hasError) "Error: " else ""
            val jsonValueString = settingsPreferenceValueToString(value.settingsPreferenceValue)
            val responseKey =
                if (paramValue != null) {
                    "$fullKey:itemized[\"$paramValue\"]"
                } else {
                    fullKey
                }
            val item =
                DeviceStateItem(
                    key = responseKey,
                    purpose = value.purpose ?: responseKey,
                    jsonValue = "$errorPrefix$jsonValueString",
                )
            val itemResponse = DeviceStateItemResponse(deviceStateItem = item)

            DeviceStateItemProviderExecutorResult(result = itemResponse)
        }

    private fun PreferenceCoordinate.getParamValue(): String? {
        // TODO(b/483316989): support multiple parameters
        return keyParameters?.values?.values?.firstOrNull()
    }

    companion object {
        const val ITEMIZATION_PLACEHOLDER = "\$itemization"
        private const val TAG = "CatalystStateGetterExecutor"

        private const val GET_DEVICE_STATE_ITEM_PARAMS = "getDeviceStateItemParams"
        private const val GET_DEVICE_STATE_ITEMS_PARAMS = "getDeviceStateItemsParams"
        private const val GET_DEVICE_STATE_SCREENS_PARAMS = "getDeviceStateScreensParams"
        private const val SCREEN_KEY = "screenKey"
        private const val PREFERENCE_KEY = "key"
        private const val ITEMIZATION_KEYS = "itemizationKeys"
    }
}
