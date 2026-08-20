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

import android.app.Application
import android.app.appsearch.GenericDocument
import android.content.Context
import android.os.Binder
import android.util.Log
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateProviderExecutorResult
import com.android.settings.appfunctions.utils.buildDescriptionParagraph
import com.android.settingslib.graph.BasicValue
import com.android.settingslib.graph.DescribedValue
import com.android.settingslib.graph.GetFilter
import com.android.settingslib.graph.GetScreensRequest
import com.android.settingslib.graph.GetScreensResponse
import com.android.settingslib.graph.LocalCatalystV2Provider
import com.android.settingslib.graph.Parameter
import com.android.settingslib.graph.ParametersMap
import com.android.settingslib.graph.PreconditionInstance
import com.android.settingslib.graph.PreconditionRelation
import com.android.settingslib.graph.PreconditionState
import com.android.settingslib.graph.PreferenceInstance
import com.android.settingslib.graph.PreferenceRelation
import com.android.settingslib.graph.PreferenceState
import com.android.settingslib.graph.RelationType
import com.android.settingslib.graph.ScreenDefinitionResponse
import com.android.settingslib.graph.getAppFunctionLaunchIntent
import com.android.settingslib.ipc.ApiPermissionChecker
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_BATTERY
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NONE
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_STORAGE
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_UNCATEGORIZED
import com.android.settingslib.metadata.toSerializableString
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.PerScreenDeviceStates

class CatalystV2StateProviderExecutor(
    context: Context,
) : DeviceStateExecutor {

    private val provider = LocalCatalystV2Provider(
        context.applicationContext as Application,
        readPermissionChecker = ApiPermissionChecker.alwaysAllow(),
        writePermissionChecker = ApiPermissionChecker.alwaysAllow()
    )

    enum class PreconditionType {
        SCREEN_ACCESS,
        PREFERENCE_GET,
        PREFERENCE_SET
    }

    private lateinit var keyedPreferenceStates: Map<String, PreferenceState>
    private lateinit var keyedPreferenceInstances: Map<PreferenceState, Map<ParametersMap?, PreferenceInstance>?>
    private lateinit var keyedPreconditionStates: Map<String, PreconditionState>
    private lateinit var keyedPreconditionInstances: Map<PreconditionState, Map<ParametersMap?, PreconditionInstance>?>

    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?
    ): DeviceStateProviderExecutorResult {
        val tag =
            matchAppFunctionWithTag(appFunctionType)
                ?: error("Unrecognized app function type for device states ${appFunctionType.name}")

        val request = GetScreensRequest(
            includeFilters = setOf(
                GetFilter(
                    key = null,
                    tag = tag
                )
            ),
            excludeFilters = setOf(GetFilter(
                key = null,
                tag = APP_FUNCTION_NONE
            )),
            includeDynamicData = true,
            includePreferences = true,
            includePreconditions = true,
            includeTypeSpecs = true,
            ignorePageLimit = true
        )

        val result = provider.getScreens(
            request,
            Binder.getCallingPid(),
            Binder.getCallingUid()
        )

        return matchCatalystV2WithDeviceState(result)
    }

    private fun formatBasicValue(
        basicValue: BasicValue
    ): String =
        when (basicValue) {
            is BasicValue.BooleanValue -> basicValue.value.toString()
            is BasicValue.DoubleValue -> basicValue.value.toString()
            is BasicValue.IntValue -> basicValue.value.toString()
            is BasicValue.LongValue -> basicValue.value.toString()
            is BasicValue.StringValue -> basicValue.value
            BasicValue.UnknownValue -> "Unknown value"
        }

    private fun matchAppFunctionWithTag(appFunction: DeviceStateAppFunctionType): String? {
        return when (appFunction) {
            DeviceStateAppFunctionType.GET_UNCATEGORIZED -> APP_FUNCTION_UNCATEGORIZED
            DeviceStateAppFunctionType.GET_STORAGE -> APP_FUNCTION_STORAGE
            DeviceStateAppFunctionType.GET_BATTERY -> APP_FUNCTION_BATTERY
            DeviceStateAppFunctionType.GET_MOBILE_DATA -> APP_FUNCTION_MOBILE_DATA
            DeviceStateAppFunctionType.GET_NOTIFICATIONS -> APP_FUNCTION_NOTIFICATIONS
            DeviceStateAppFunctionType.GET_APPS -> APP_FUNCTION_APPS
            else -> null
        }
    }

    private fun processPreconditions(
        preconditionStates: List<PreconditionState>,
        parameter: ParametersMap? = null,
        type: PreconditionType,
    ): String? {
        val failures = mutableListOf<String>()
        val passes = mutableListOf<String>()
        preconditionStates.forEach { preconditionState ->
            keyedPreconditionInstances[preconditionState]?.get(parameter)?.let { preconditionInstance ->
                when (preconditionInstance.allowed) {
                    true -> preconditionState.definition.description?.let { passes.add(it) }
                    false -> preconditionInstance.disallowedReason?.let { failures.add(it) }
                }
            }
        }
        val preconditionText = when (type) {
            PreconditionType.SCREEN_ACCESS -> "screen access"
            PreconditionType.PREFERENCE_GET -> "get"
            PreconditionType.PREFERENCE_SET -> "set"
        }

        val aggregatedFails = if (!failures.isEmpty()) "Failing $preconditionText preconditions: ${failures.joinToString(", ")}" else null
        val aggregatedPasses = if (!passes.isEmpty()) "Passing $preconditionText preconditions: ${passes.joinToString(", ")}" else null
        return listOfNotNull(aggregatedFails, aggregatedPasses)
            .joinToString(", ")
            .takeIf { it.isNotEmpty() }
    }

    private fun turnPreconditionRelationsToStates(relations: Collection<PreconditionRelation>): List<PreconditionState> =
        relations.filter {
            it.relationType == RelationType.ofMatchContainer() || it.relationType == RelationType.ofNotApplicable()
        }.mapNotNull {
            keyedPreconditionStates[it.preconditionKey]
        }

    private fun buildPerScreenDeviceState(
        screenDefinition: ScreenDefinitionResponse,
        parameter: ParametersMap?,
        preferenceKeys: List<String>,
    ): PerScreenDeviceStates {
        val screenKey = screenDefinition.definition.key
        val screenPreconditions = turnPreconditionRelationsToStates(screenDefinition.definition.preconditions)
        val screenSuffix = parameter?.params?.mapNotNull{ pm ->
            pm.value.value?.let {bv -> pm.key to formatBasicValue(bv)
            }}?.toMap()?.toSerializableString() ?: ""
        val screenDescription = buildDescriptionParagraph(
            screenDefinition.definition.purpose,
            processPreconditions(
                screenPreconditions,
                parameter,
                PreconditionType.SCREEN_ACCESS,
            ),
        )

        val deviceStateItems = preferenceKeys.mapNotNull { preferenceKey ->
            val preference = keyedPreferenceStates[preferenceKey] ?: return@mapNotNull null
            val preferenceInstance = keyedPreferenceInstances[preference]?.get(parameter)
            val preferenceHintText = listOfNotNull(
                processPreconditions(
                    turnPreconditionRelationsToStates(screenDefinition.definition.preconditions)
                            + turnPreconditionRelationsToStates(preference.definition.accessPreconditions)
                            + turnPreconditionRelationsToStates(preference.definition.getPreconditions),
                    parameter,
                    PreconditionType.PREFERENCE_GET
                ),
                processPreconditions(
                    turnPreconditionRelationsToStates(preference.definition.writePreconditions),
                    parameter,
                    PreconditionType.PREFERENCE_SET
                )
            ).joinToString(". ")

            preferenceInstance?.let { preferenceInstance ->
                DeviceStateItem(
                    key = "$screenKey/${preference.definition.key}",
                    purpose = preference.definition.purpose,
                    jsonValue = preferenceInstance.value?.let { formatBasicValue(it) } ?: "Error: Not allowed to read value",
                    hintText = preferenceHintText
                )
            }
        }

        return PerScreenDeviceStates(
            description = screenDescription + screenSuffix,
            deviceStateItems = deviceStateItems,
            intentUri = getAppFunctionLaunchIntent(
                screenDefinition.definition.key,
                parameter
            )
        )
    }

    private fun getValuesForTypeSpec(typeSpecKey: String, response: GetScreensResponse): List<DescribedValue> {
        val typeSpec = response.typeSpecs.firstOrNull { typeSpec ->
            typeSpec.definition.typeSpecKey == typeSpecKey
        }
        return typeSpec?.instances?.flatMap {
            it.values
        } ?: listOf()
    }

    private fun processScreenKey(
        screenDefinition: ScreenDefinitionResponse,
        response: GetScreensResponse
    ): List<PerScreenDeviceStates> {
        val preferenceKeys = screenDefinition.definition.elements.filter {
            it is PreferenceRelation && (it.relationType == RelationType.ofMatchContainer() || it.relationType == RelationType.ofNotApplicable())
        }.map {
            (it as PreferenceRelation).key
        }

        val screenParameters = screenDefinition.definition.params?.params?.map { (paramKey, schema) ->
            Pair(paramKey, getValuesForTypeSpec(schema.type.typeSpecKey, response))
        }?.firstOrNull()

        return screenParameters?.second?.map { parameterValue ->
            buildPerScreenDeviceState(
                screenDefinition,
                ParametersMap(
                    mapOf(
                        screenParameters.first to
                        Parameter.ofValue(parameterValue.value)
                    )
                ),
                preferenceKeys = preferenceKeys,
            )
        }?.toList() ?: listOf(
            buildPerScreenDeviceState(
                screenDefinition,
                null,
                preferenceKeys,
            )
        )
    }

    private fun matchCatalystV2WithDeviceState(catalystV2result: GetScreensResponse): DeviceStateProviderExecutorResult {
        keyedPreconditionStates = catalystV2result.preconditions.mapNotNull { preconditionState ->
            preconditionState.definition.preconditionKey?.let {
                it to preconditionState
            }
        }.toMap()
        keyedPreconditionInstances = catalystV2result.preconditions.associateWith { preconditionState ->
            preconditionState.instances?.associateBy { it.parametersMap }
        }
        keyedPreferenceStates = catalystV2result.preferences.associate { preferenceState ->
            preferenceState.definition.key.let {
                it to preferenceState
            }
        }
        keyedPreferenceInstances = catalystV2result.preferences.associateWith { preferenceState ->
            preferenceState.instances?.associateBy { it.parametersMap }
        }
        return DeviceStateProviderExecutorResult(
            states = catalystV2result.screens.flatMap {
                processScreenKey(it, catalystV2result)
            }.toList()
        )
    }

}