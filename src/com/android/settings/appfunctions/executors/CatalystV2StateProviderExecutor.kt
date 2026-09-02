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
import com.android.settings.appfunctions.CatalystConfig
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateProviderExecutorResult
import com.android.settings.appfunctions.utils.buildDescriptionParagraph
import com.android.settings.metrics.SettingsApiProviderMetricsLoggerImpl
import com.android.settingslib.graph.BasicValue
import com.android.settingslib.graph.DescribedValue
import com.android.settingslib.graph.GetFilter
import com.android.settingslib.graph.GetScreensRequest
import com.android.settingslib.graph.GetScreensResponse
import com.android.settingslib.graph.LocalCatalystV2Provider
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
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_BATTERY
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NONE
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_STORAGE
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_UNCATEGORIZED
import com.android.settingslib.metadata.toSerializableString
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.PerScreenDeviceStates

/**
 * A [DeviceStateExecutor] that provides device state information for Settings using Catalyst V2
 * API. Configured in [CatalystStateProviderConfig].
 *
 * @param config the configuration defining enabled screens and their associated app function types.
 * @param context the application or UI context used to access system resources and initialize the
 *   local provider.
 */
class CatalystV2StateProviderExecutor(val config: CatalystConfig, context: Context) :
    DeviceStateExecutor {

    private val provider =
        LocalCatalystV2Provider(
            context = context.applicationContext,
            readPermissionChecker = ApiPermissionChecker.alwaysAllow(),
            writePermissionChecker = ApiPermissionChecker.alwaysAllow(),
            callerSource = SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION,
            metricsLogger = SettingsApiProviderMetricsLoggerImpl(context),
        )

    /** Types of preconditions evaluated when constructing device state responses. */
    enum class PreconditionType {
        /** Preconditions required to access the entire preference screen. */
        SCREEN_ACCESS,
        /** Preconditions required to read/get a preference value. */
        PREFERENCE_GET,
        /** Preconditions required to write/set a preference value. */
        PREFERENCE_SET,
    }

    private lateinit var keyedPreferenceStates: Map<String, PreferenceState>
    private lateinit var keyedPreferenceInstances:
        Map<PreferenceState, Map<ParametersMap?, PreferenceInstance>?>
    private lateinit var keyedPreconditionStates: Map<String, PreconditionState>
    private lateinit var keyedPreconditionInstances:
        Map<PreconditionState, Map<ParametersMap?, PreconditionInstance>?>

    /**
     * Executes the device state retrieval for the specified [appFunctionType] and optional
     * [params].
     *
     * Queries Catalyst V2 for screens configured for the given [appFunctionType] and converts the
     * resulting screen and preference metadata into a [DeviceStateProviderExecutorResult].
     *
     * @param appFunctionType the specific device state app function being executed.
     * @param params optional generic document containing execution parameters.
     * @return the aggregated [DeviceStateProviderExecutorResult] containing per-screen device
     *   states.
     */
    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateProviderExecutorResult {
        val screenFilters =
            config.screenConfigs
                .filter { it.enabled && it.appFunctionTypes.contains(appFunctionType) }
                .map { GetFilter(key = it.screenKey) }
                .toSet()

        if (screenFilters.isEmpty()) {
            return DeviceStateProviderExecutorResult(states = emptyList())
        }

        AppListRepositoryImpl.useCaching = true
        try {
            val request =
                GetScreensRequest(
                    includeFilters = screenFilters,
                    excludeFilters = setOf(GetFilter(key = null, tag = APP_FUNCTION_NONE)),
                    includeDynamicData = true,
                    includePreferences = true,
                    includePreconditions = true,
                    includeTypeSpecs = true,
                    ignorePageLimit = true,
                    overwritePerScreenTimeout = OVERWRITE_PER_SCREEN_TIMEOUT_MS,
                )

            val result =
                provider.getScreens(request, Binder.getCallingPid(), Binder.getCallingUid())
            return matchCatalystV2WithDeviceState(result)
        } finally {
            AppListRepositoryImpl.useCaching = false
        }
    }

    /**
     * Formats a [BasicValue] into its string representation for device state items.
     *
     * @param basicValue the primitive value wrapper to convert.
     * @return the string representation of the value.
     */
    private fun formatBasicValue(basicValue: BasicValue): String =
        when (basicValue) {
            is BasicValue.BooleanValue -> basicValue.value.toString()
            is BasicValue.DoubleValue -> basicValue.value.toString()
            is BasicValue.IntValue -> basicValue.value.toString()
            is BasicValue.LongValue -> basicValue.value.toString()
            is BasicValue.StringValue -> basicValue.value
            BasicValue.UnknownValue -> "Unknown value"
        }

    // TODO b/550269461 Add back when by-tag request is more efficient
    /**
     * Maps a [DeviceStateAppFunctionType] to its corresponding preference tag constant.
     *
     * @param appFunction the app function type to map.
     * @return the tag string or null if unmapped.
     */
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

    /**
     * Evaluates a list of [PreconditionState]s for a given [parameter] and [type], aggregating
     * passing and failing reasons into a readable description string.
     *
     * @param preconditionStates the preconditions to process.
     * @param parameter optional parameters associated with the screen/preference instance.
     * @param type the [PreconditionType] (e.g. SCREEN_ACCESS, PREFERENCE_GET, PREFERENCE_SET).
     * @return a formatted string listing failing and passing preconditions, or null if empty.
     */
    private fun processPreconditions(
        preconditionStates: List<PreconditionState>,
        parameter: ParametersMap? = null,
        type: PreconditionType,
    ): String? {
        val failures = mutableListOf<String>()
        val passes = mutableListOf<String>()
        preconditionStates.forEach { preconditionState ->
            keyedPreconditionInstances[preconditionState]?.get(parameter)?.let {
                preconditionInstance ->
                when (preconditionInstance.allowed) {
                    true -> preconditionState.definition.description?.let { passes.add(it) }
                    false -> preconditionInstance.disallowedReason?.let { failures.add(it) }
                }
            }
        }
        val preconditionText =
            when (type) {
                PreconditionType.SCREEN_ACCESS -> "screen access"
                PreconditionType.PREFERENCE_GET -> "get"
                PreconditionType.PREFERENCE_SET -> "set"
            }

        val aggregatedFails =
            if (!failures.isEmpty())
                "Failing $preconditionText preconditions: ${failures.joinToString(", ")}"
            else null
        val aggregatedPasses =
            if (!passes.isEmpty())
                "Passing $preconditionText preconditions: ${passes.joinToString(", ")}"
            else null
        return listOfNotNull(aggregatedFails, aggregatedPasses).joinToString(", ").takeIf {
            it.isNotEmpty()
        }
    }

    /**
     * Resolves a collection of [PreconditionRelation]s to their corresponding [PreconditionState]s.
     *
     * Filters for relations that match the container or are not applicable, mapping keys to state
     * objects.
     *
     * @param relations the precondition relations to resolve.
     * @return the list of resolved [PreconditionState]s.
     */
    private fun turnPreconditionRelationsToStates(
        relations: Collection<PreconditionRelation>
    ): List<PreconditionState> =
        relations
            .filter {
                it.relationType == RelationType.ofMatchContainer() ||
                    it.relationType == RelationType.ofNotApplicable()
            }
            .mapNotNull { keyedPreconditionStates[it.preconditionKey] }

    /**
     * Builds a [PerScreenDeviceStates] object for a single screen definition and parameter
     * instance.
     *
     * Extracts screen purpose, evaluates screen-level preconditions, populates [DeviceStateItem]s
     * for contained preferences, and computes the launch intent URI.
     *
     * @param screenDefinition the definition of the screen.
     * @param parameter optional parameter map for parameterized screens.
     * @param preferenceKeys list of preference keys belonging to this screen.
     * @return the constructed [PerScreenDeviceStates].
     */
    private fun buildPerScreenDeviceState(
        screenDefinition: ScreenDefinitionResponse,
        parameter: ParametersMap?,
        preferenceKeys: List<String>,
    ): PerScreenDeviceStates {
        val screenKey = screenDefinition.definition.key
        val screenPreconditions =
            turnPreconditionRelationsToStates(screenDefinition.definition.preconditions)
        val screenSuffix =
            parameter
                ?.params
                ?.mapNotNull { pm -> pm.value.value?.let { bv -> pm.key to formatBasicValue(bv) } }
                ?.toMap()
                ?.toSerializableString() ?: ""
        val screenDescription =
            buildDescriptionParagraph(
                screenDefinition.definition.purpose,
                processPreconditions(screenPreconditions, parameter, PreconditionType.SCREEN_ACCESS),
            )

        val deviceStateItems = preferenceKeys.mapNotNull { preferenceKey ->
            val preference = keyedPreferenceStates[preferenceKey] ?: return@mapNotNull null
            val preferenceInstance = keyedPreferenceInstances[preference]?.get(parameter)
            val preferenceHintText =
                listOfNotNull(
                        processPreconditions(
                            turnPreconditionRelationsToStates(
                                screenDefinition.definition.preconditions
                            ) +
                                turnPreconditionRelationsToStates(
                                    preference.definition.accessPreconditions
                                ) +
                                turnPreconditionRelationsToStates(
                                    preference.definition.getPreconditions
                                ),
                            parameter,
                            PreconditionType.PREFERENCE_GET,
                        ),
                        processPreconditions(
                            turnPreconditionRelationsToStates(
                                preference.definition.writePreconditions
                            ),
                            parameter,
                            PreconditionType.PREFERENCE_SET,
                        ),
                    )
                    .joinToString(". ")

            preferenceInstance?.let { preferenceInstance ->
                DeviceStateItem(
                    key = "$screenKey/${preference.definition.key}",
                    purpose = preference.definition.purpose,
                    jsonValue =
                        preferenceInstance.value?.let { formatBasicValue(it) }
                            ?: "Error: Not allowed to read value",
                    hintText = preferenceHintText,
                )
            }
        }

        return PerScreenDeviceStates(
            description = screenDescription + screenSuffix,
            deviceStateItems = deviceStateItems,
            intentUri = getAppFunctionLaunchIntent(screenDefinition.definition.key, parameter),
        )
    }

    /**
     * Retrieves all described values for a given type specification key from the Catalyst response.
     *
     * @param typeSpecKey the key identifying the type specification.
     * @param response the full [GetScreensResponse] containing type specs.
     * @return a list of [DescribedValue]s belonging to the specified type spec.
     */
    private fun getValuesForTypeSpec(
        typeSpecKey: String,
        response: GetScreensResponse,
    ): List<DescribedValue> {
        val typeSpec =
            response.typeSpecs.firstOrNull { typeSpec ->
                typeSpec.definition.typeSpecKey == typeSpecKey
            }
        return typeSpec?.instances?.flatMap { it.values } ?: listOf()
    }

    private fun shouldSkipScreen(screenDefinition: ScreenDefinitionResponse): Boolean {
        val hasNonStaticInfo = !screenDefinition.definition.preconditions.isEmpty()
        val hasStateProvidingPreference = !screenDefinition.definition.elements.isEmpty()
        return !(hasNonStaticInfo || hasStateProvidingPreference)
    }

    /**
     * Processes a single [ScreenDefinitionResponse], expanding parameterized screens into multiple
     * [PerScreenDeviceStates] (one per parameter value) or a single state if unparameterized.
     *
     * @param screenDefinition the screen definition to process.
     * @param response the full [GetScreensResponse].
     * @return a list of [PerScreenDeviceStates] for the screen.
     */
    private fun processScreenKey(
        screenDefinition: ScreenDefinitionResponse,
        response: GetScreensResponse,
    ): List<PerScreenDeviceStates> {
        if (shouldSkipScreen(screenDefinition)) return listOf()
        val preferenceKeys =
            screenDefinition.definition.elements
                .filter {
                    it is PreferenceRelation &&
                        (it.relationType == RelationType.ofMatchContainer() ||
                            it.relationType == RelationType.ofNotApplicable())
                }
                .map { (it as PreferenceRelation).key }

        val screenParameters =
            screenDefinition.definition.params
                ?.params
                ?.map { (paramKey, schema) ->
                    Pair(paramKey, getValuesForTypeSpec(schema.type.typeSpecKey, response))
                }
                ?.firstOrNull()

        return screenParameters?.second?.map { parameterValue ->
            buildPerScreenDeviceState(
                screenDefinition,
                ParametersMap.ofStatic(
                    mapOf(
                        screenParameters.first to
                        formatBasicValue(parameterValue.value)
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

    /**
     * Transforms the [GetScreensResponse] from Catalyst V2 into a
     * [DeviceStateProviderExecutorResult].
     *
     * Indexes preferences and preconditions by key and parameters, then processes all screens.
     *
     * @param catalystV2result the raw response from Catalyst V2.
     * @return the transformed [DeviceStateProviderExecutorResult].
     */
    private fun matchCatalystV2WithDeviceState(
        catalystV2result: GetScreensResponse
    ): DeviceStateProviderExecutorResult {
        keyedPreconditionStates =
            catalystV2result.preconditions
                .mapNotNull { preconditionState ->
                    preconditionState.definition.preconditionKey?.let { it to preconditionState }
                }
                .toMap()
        keyedPreconditionInstances =
            catalystV2result.preconditions.associateWith { preconditionState ->
                preconditionState.instances?.associateBy { it.parametersMap }
            }
        keyedPreferenceStates =
            catalystV2result.preferences.associate { preferenceState ->
                preferenceState.definition.key.let { it to preferenceState }
            }
        keyedPreferenceInstances =
            catalystV2result.preferences.associateWith { preferenceState ->
                preferenceState.instances?.associateBy { it.parametersMap }
            }
        return DeviceStateProviderExecutorResult(
            states =
                catalystV2result.screens.flatMap { processScreenKey(it, catalystV2result) }.toList()
        )
    }

    companion object {
        private const val OVERWRITE_PER_SCREEN_TIMEOUT_MS = 2000
    }
}
