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
import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Binder
import android.util.Log
import androidx.annotation.Keep
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateItemProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateItemsProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateScreensProviderExecutorResult
import com.android.settings.appfunctions.utils.buildScreenDescription
import com.android.settings.appfunctions.utils.determineParamName
import com.android.settings.appfunctions.utils.resolveScreenAndPreferenceKey
import com.android.settings.metrics.SettingsApiProviderMetricsLoggerImpl
import com.android.settingslib.graph.BasicValue
import com.android.settingslib.graph.CatalystV2Provider
import com.android.settingslib.graph.GetFilter
import com.android.settingslib.graph.GetScreensRequest
import com.android.settingslib.graph.LocalCatalystV2Provider
import com.android.settingslib.graph.Parameter
import com.android.settingslib.graph.ParametersMap
import com.android.settingslib.graph.getAppFunctionLaunchIntent
import com.android.settingslib.ipc.ApiPermissionChecker
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItemResponse
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateScreen

/**
 * A [DeviceStateExecutor] that provides device state items and screens from Catalyst V2 API. Uses
 * [CatalystV2Provider.getScreens] to retrieve preference details & values, and screen descriptions
 * & intents respectively.
 */
@Keep
class CatalystStateGetterV2Executor(private val context: Context) : DeviceStateExecutor {
    private val provider: CatalystV2Provider by lazy {
        LocalCatalystV2Provider(
            context = context.applicationContext,
            readPermissionChecker = ApiPermissionChecker.alwaysAllow(),
            writePermissionChecker = ApiPermissionChecker.alwaysAllow(),
            callerSource = SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION,
            metricsLogger = SettingsApiProviderMetricsLoggerImpl(context),
        )
    }

    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateExecutorResult {
        if (params == null) {
            throw IllegalArgumentException("Provided params are null.")
        }

        Log.d(TAG, "Executing $appFunctionType")

        return when (appFunctionType) {
            DeviceStateAppFunctionType.GET_DEVICE_STATE -> {
                executeGetDeviceStateRequest(params)
            }

            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS -> {
                executeGetDeviceStateItemsRequest(params)
            }

            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS -> {
                executeGetDeviceStateScreensRequest(params)
            }

            else -> throw IllegalArgumentException("Unsupported appFunctionType: $appFunctionType")
        }
    }

    private suspend fun executeGetDeviceStateRequest(
        params: GenericDocument
    ): DeviceStateItemProviderExecutorResult {
        val unparsedParams = params.getPropertyDocument(GET_DEVICE_STATE_ITEM_PARAMS)
        val query = unparsedParams?.let { parsePreferenceQuery(it) }
        val itemResponse =
            if (query != null) {
                fetchDeviceStateItems(listOf(query)).firstOrNull()?.let {
                    DeviceStateItemResponse(deviceStateItem = it)
                }
            } else {
                null
            }

        return DeviceStateItemProviderExecutorResult(result = itemResponse)
    }

    private suspend fun executeGetDeviceStateItemsRequest(
        params: GenericDocument
    ): DeviceStateItemsProviderExecutorResult {
        val unparsedParamsArray =
            params.getPropertyDocumentArray(GET_DEVICE_STATE_ITEMS_PARAMS) ?: emptyArray()
        val queries = unparsedParamsArray.mapNotNull { itemParams ->
            parsePreferenceQuery(itemParams)
        }

        if (queries.isEmpty()) {
            return DeviceStateItemsProviderExecutorResult(emptyList())
        }

        return DeviceStateItemsProviderExecutorResult(items = fetchDeviceStateItems(queries))
    }

    private suspend fun executeGetDeviceStateScreensRequest(
        params: GenericDocument
    ): DeviceStateScreensProviderExecutorResult {
        val unparsedParamsArray =
            params.getPropertyDocumentArray(GET_DEVICE_STATE_SCREENS_PARAMS) ?: emptyArray()
        val screenKeys: List<String> = unparsedParamsArray.mapNotNull { itemParams ->
            itemParams.getPropertyString(SCREEN_KEY)
        }

        if (screenKeys.isEmpty()) {
            return DeviceStateScreensProviderExecutorResult(emptyList())
        }

        val filters = screenKeys.map { screenKey -> GetFilter(key = screenKey) }.toSet()
        val request =
            GetScreensRequest(
                includeFilters = filters,
                excludeFilters =
                    setOf(GetFilter(key = null, tag = PreferencesApiScreen.APP_FUNCTION_NONE)),
                includeDynamicData = true,
                includePreconditions = true,
                ignorePageLimit = true,
            )
        val response =
            provider.getScreens(
                request = request,
                callingPid = Binder.getCallingPid(),
                callingUid = Binder.getCallingUid(),
            )

        val preconditionStates =
            response.preconditions.associateBy { it.definition.preconditionKey ?: "" }

        val screens = screenKeys.map { screenKey ->
            val screenDefResponse = response.screens.find { it.definition.key == screenKey }
            if (screenDefResponse == null) {
                DeviceStateScreen(
                    description = "Error: Screen key not found",
                    intentUri = "N/A",
                    screenKey = screenKey,
                )
            } else {
                val screenDef = screenDefResponse.definition
                val isParameterized = screenDef.params != null

                // appfunction response uses ITEMIZATION_PLACEHOLDER instead of the direct
                // parameter
                val parametersMap =
                    if (isParameterized) {
                        ParametersMap.of(
                            mapOf(
                                "placeholder" to
                                    Parameter.ofValue(BasicValue.ofString(ITEMIZATION_PLACEHOLDER))
                            )
                        )
                    } else {
                        null
                    }
                val launchingIntent = getAppFunctionLaunchIntent(screenKey, parametersMap)

                val description = buildScreenDescription(context, screenDef, preconditionStates)

                DeviceStateScreen(
                    description = description,
                    intentUri = launchingIntent,
                    screenKey = screenKey,
                )
            }
        }

        return DeviceStateScreensProviderExecutorResult(screens = screens)
    }

    // Relevant data of a preference item from the executor call
    private data class PreferenceItemQuery(
        val rawKey: String,
        val key: String,
        val screenKey: String?,
        val paramValue: String?,
        val parametersMap: ParametersMap?,
    )

    private suspend fun parsePreferenceQuery(itemParams: GenericDocument): PreferenceItemQuery? {
        val rawKey = itemParams.getPropertyString(PREFERENCE_KEY) ?: return null
        val (screenKey, key) = resolveScreenAndPreferenceKey(context, rawKey)

        val itemizationKeys =
            itemParams.getPropertyStringArray(ITEMIZATION_KEYS)?.toList() ?: emptyList()
        val paramName = if (screenKey != null) determineParamName(screenKey) else null
        val paramValue =
            if (paramName != null && itemizationKeys.isNotEmpty()) {
                itemizationKeys.joinToString(",")
            } else {
                null
            }

        val parametersMap =
            if (paramValue != null && paramName != null) {
                Log.d(TAG, "Determined paramName $paramName, on screen $screenKey")

                ParametersMap.ofStatic(mapOf(paramName to paramValue))
            } else {
                null
            }

        return PreferenceItemQuery(
            rawKey = rawKey,
            key = key,
            screenKey = screenKey,
            paramValue = paramValue,
            parametersMap = parametersMap,
        )
    }

    private suspend fun fetchDeviceStateItems(
        queries: List<PreferenceItemQuery>
    ): List<DeviceStateItem> {
        val filters =
            queries
                .mapNotNull { query ->
                    val screenKey = query.screenKey ?: return@mapNotNull null
                    GetFilter(
                        key = screenKey,
                        parametersMaps =
                            if (query.parametersMap != null) setOf(query.parametersMap)
                            else emptySet(),
                    )
                }
                .toSet()

        val response =
            if (filters.isNotEmpty()) {
                val getScreensRequest =
                    GetScreensRequest(
                        includeFilters = filters,
                        excludeFilters =
                            setOf(
                                GetFilter(key = null, tag = PreferencesApiScreen.APP_FUNCTION_NONE)
                            ),
                        includeDynamicData = true,
                        includePreferences = true,
                        includePreconditions = true,
                        ignorePageLimit = true,
                        overwritePerScreenTimeout = OVERWRITE_PER_SCREEN_TIMEOUT_MS,
                    )

                provider.getScreens(
                    request = getScreensRequest,
                    callingPid = Binder.getCallingPid(),
                    callingUid = Binder.getCallingUid(),
                )
            } else {
                null
            }

        return queries.map { query ->
            val responseKey =
                if (query.paramValue != null) {
                    "${query.rawKey}:itemized[\"${query.paramValue}\"]"
                } else {
                    query.rawKey
                }

            val preferenceState = response?.preferences?.find { it.definition.key == query.key }

            if (preferenceState == null) {
                return@map DeviceStateItem(
                    key = responseKey,
                    purpose = "N/A",
                    jsonValue = "Error: Preference key not found",
                )
            }

            val instance =
                if (query.parametersMap != null) {
                    preferenceState.instances?.find { it.parametersMap == query.parametersMap }
                } else {
                    preferenceState.instances?.firstOrNull()
                }
            val value = instance?.value

            val screenDefinition = response.screens.find { it.definition.key == query.screenKey }
            val targetPreconditionKeys =
                (screenDefinition?.definition?.preconditions.orEmpty() +
                        preferenceState.definition.accessPreconditions +
                        preferenceState.definition.getPreconditions)
                    .map { it.preconditionKey }
                    .toSet()

            // check if the preference has failing preconditions
            var failingPreconditionReason: String? = null
            for ((preconditionDefinition, preconditionInstances) in response.preconditions) {
                if (preconditionDefinition.preconditionKey in targetPreconditionKeys) {
                    val preconditionInstance =
                        if (query.parametersMap != null) {
                            preconditionInstances?.find { it.parametersMap == query.parametersMap }
                        } else {
                            preconditionInstances?.firstOrNull()
                        }

                    if (preconditionInstance != null && !preconditionInstance.allowed) {
                        Log.d(
                            TAG,
                            "Preconditions failing for preference ${preferenceState.definition.key}",
                        )
                        failingPreconditionReason =
                            preconditionInstance.disallowedReason ?: "Precondition not met"
                        break
                    }
                }
            }

            val jsonValue =
                when {
                    failingPreconditionReason != null -> "Error: $failingPreconditionReason"
                    value == null || value == BasicValue.UnknownValue -> "Error: Invalid value"
                    else -> basicValueToString(value)
                }

            DeviceStateItem(
                key = responseKey,
                purpose = preferenceState.definition.purpose.ifEmpty { responseKey },
                jsonValue = jsonValue,
            )
        }
    }

    private fun basicValueToString(value: BasicValue?): String {
        return when (value) {
            is BasicValue.BooleanValue -> value.value.toString()
            is BasicValue.IntValue -> value.value.toString()
            is BasicValue.StringValue -> value.value
            is BasicValue.LongValue -> value.value.toString()
            is BasicValue.DoubleValue -> value.value.toString()
            else -> ""
        }
    }

    companion object {
        private const val TAG = "CatalystStateGetterV2Executor"
        private const val ITEMIZATION_PLACEHOLDER = "\$itemization"

        private const val GET_DEVICE_STATE_ITEM_PARAMS = "getDeviceStateItemParams"
        private const val GET_DEVICE_STATE_ITEMS_PARAMS = "getDeviceStateItemsParams"
        private const val GET_DEVICE_STATE_SCREENS_PARAMS = "getDeviceStateScreensParams"
        private const val SCREEN_KEY = "screenKey"
        private const val PREFERENCE_KEY = "key"
        private const val ITEMIZATION_KEYS = "itemizationKeys"
        private const val OVERWRITE_PER_SCREEN_TIMEOUT_MS = 3000
    }
}
