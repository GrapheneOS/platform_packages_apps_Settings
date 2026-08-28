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
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateSetterExecutorResult
import com.android.settings.appfunctions.GenericDeviceStateItemSetterParams
import com.android.settings.appfunctions.utils.determineParamName
import com.android.settings.appfunctions.utils.resolveScreenAndPreferenceKey
import com.android.settings.metrics.SettingsApiProviderMetricsLoggerImpl
import com.android.settingslib.graph.BasicType
import com.android.settingslib.graph.BasicValue
import com.android.settingslib.graph.CatalystV2Provider
import com.android.settingslib.graph.GetFilter
import com.android.settingslib.graph.GetScreensRequest
import com.android.settingslib.graph.LocalCatalystV2Provider
import com.android.settingslib.graph.ParametersMap
import com.android.settingslib.graph.SetPreferenceRequest
import com.android.settingslib.graph.SetPreferencesRequest
import com.android.settingslib.graph.SetResult
import com.android.settingslib.ipc.ApiPermissionChecker
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.google.android.appfunctions.schema.common.v1.devicestate.SetDeviceStateItemResponse

/**
 * A [DeviceStateExecutor] that sets a single device state item for Settings using Catalyst V2 API.
 * Uses [CatalystV2Provider.setPreferences] with a single request in the list.
 */
class CatalystStateSetterV2Executor(private val context: Context) : DeviceStateExecutor {

    private val provider by lazy {
        LocalCatalystV2Provider(
            context = context.applicationContext,

            // TODO(b/546022663): Revisit permission checkers
            readPermissionChecker = ApiPermissionChecker.alwaysAllow(),
            writePermissionChecker = ApiPermissionChecker.alwaysAllow(),
            callerSource = SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION,
            metricsLogger = SettingsApiProviderMetricsLoggerImpl(context),
        )
    }

    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateSetterExecutorResult {
        return try {
            if (params == null) {
                throw IllegalArgumentException("Provided params are null")
            }

            val result =
                when (appFunctionType) {
                    DeviceStateAppFunctionType.SET_DEVICE_STATE ->
                        executeSetDeviceStateRequest(appFunctionType, params)

                    else ->
                        SetDeviceStateItemResponse(
                            isSuccessful = false,
                            currentValue = "Not implemented",
                        )
                }

            DeviceStateSetterExecutorResult(result = result)
        } catch (e: Exception) {
            Log.e(TAG, "Error executing $appFunctionType", e)
            DeviceStateSetterExecutorResult(result = null)
        }
    }

    private suspend fun executeSetDeviceStateRequest(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument,
    ): SetDeviceStateItemResponse {
        val parsedParams = GenericDeviceStateItemSetterParams(appFunctionType, params)
        val itemParams = parsedParams.getSetDeviceStateItemParams()
        val rawKey = itemParams.key
        val (screenKey, preferenceKey) = resolveScreenAndPreferenceKey(context, rawKey)
        val rawValue = itemParams.value
        val expectedType =
            getExpectedBasicType(screenKey, preferenceKey)
                ?: return SetDeviceStateItemResponse(
                    isSuccessful = false,
                    currentValue = "N/A",
                    failureReason = "Preference key not found: $rawKey",
                )
        val basicValue = parseBasicValue(rawValue, expectedType)

        val parametersMap =
            if (itemParams.itemizationKeys.isNotEmpty()) {
                val paramName = screenKey?.let { determineParamName(it) }
                if (paramName == null) {
                    Log.e(TAG, "Cannot determine parameter name for preference: $rawKey")
                    return SetDeviceStateItemResponse(
                        isSuccessful = false,
                        currentValue = "N/A",
                        failureReason = "Cannot determine parameter name for preference: $rawKey",
                    )
                }
                ParametersMap.ofStatic(
                    mapOf(paramName to itemParams.itemizationKeys.joinToString(","))
                )
            } else {
                null
            }

        val singleRequest =
            SetPreferenceRequest(
                preferenceKey = preferenceKey,
                parametersMap = parametersMap,
                value = basicValue,
            )

        val setPreferencesRequest = SetPreferencesRequest(requests = listOf(singleRequest))
        val setPreferencesResult =
            provider.setPreferences(
                setPreferencesRequest,
                Binder.getCallingPid(),
                Binder.getCallingUid(),
            )
        val setResult = setPreferencesResult.results.firstOrNull()

        Log.d(TAG, "Executed single request V2 setPreferences() with result: ${setResult?.status}")

        return if (setResult?.status == SetResult.STATUS_SUCCESS) {
            SetDeviceStateItemResponse(isSuccessful = true, currentValue = rawValue)
        } else {
            SetDeviceStateItemResponse(
                isSuccessful = false,
                currentValue = "N/A",
                failureReason = setResult?.failureReason ?: "Error with status ${setResult?.status}",
            )
        }
    }

    private suspend fun getExpectedBasicType(
        screenKey: String?,
        preferenceKey: String,
    ): BasicType? {
        if (screenKey == null) {
            return null
        }

        return try {
            val getRequest =
                GetScreensRequest(
                    includeFilters = setOf(GetFilter(key = screenKey)),
                    excludeFilters =
                        setOf(GetFilter(key = null, tag = PreferencesApiScreen.APP_FUNCTION_NONE)),
                    includePreferences = true,
                    includeTypeSpecs = true,
                    ignorePageLimit = true,
                )
            val getResponse =
                provider.getScreens(getRequest, Binder.getCallingPid(), Binder.getCallingUid())
            val prefState =
                getResponse.preferences.firstOrNull { it.definition.key == preferenceKey }
            val typeSpecKey = prefState?.definition?.type?.typeSpecKey ?: return null
            getResponse.typeSpecs
                .firstOrNull { it.definition.typeSpecKey == typeSpecKey }
                ?.definition
                ?.type
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve type spec for $preferenceKey", e)
            null
        }
    }

    private fun parseBasicValue(valueStr: String, expectedType: BasicType?): BasicValue {
        return when (expectedType) {
            BasicType.BOOLEAN -> valueStr.toBooleanStrictOrNull()?.let { BasicValue.ofBoolean(it) }
            BasicType.INT -> valueStr.toIntOrNull()?.let { BasicValue.ofInt(it) }
            BasicType.LONG -> valueStr.toLongOrNull()?.let { BasicValue.ofLong(it) }
            BasicType.DOUBLE -> valueStr.toDoubleOrNull()?.let { BasicValue.ofDouble(it) }
            BasicType.STRING -> BasicValue.ofString(valueStr)
            else -> null
        } ?: fallbackParseBasicValue(valueStr)
    }

    private fun fallbackParseBasicValue(valueStr: String): BasicValue {
        Log.w(TAG, "Using fallback BasicValue parsing for value: $valueStr")

        valueStr.toBooleanStrictOrNull()?.let {
            return BasicValue.ofBoolean(it)
        }
        valueStr.toIntOrNull()?.let {
            return BasicValue.ofInt(it)
        }
        valueStr.toLongOrNull()?.let {
            return BasicValue.ofLong(it)
        }
        valueStr.toDoubleOrNull()?.let {
            return BasicValue.ofDouble(it)
        }

        return BasicValue.ofString(valueStr)
    }

    companion object {
        private const val TAG = "CatalystStateSetterV2Executor"
    }
}
