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
import android.content.pm.ApplicationInfo
import android.os.Binder
import android.provider.Settings.Global
import android.util.Log
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateMetadataProviderExecutorResult
import com.android.settings.appfunctions.utils.buildDescriptionParagraph
import com.android.settingslib.graph.BasicType
import com.android.settingslib.graph.BasicValue
import com.android.settingslib.graph.CatalystV2Provider
import com.android.settingslib.graph.GetFilter
import com.android.settingslib.graph.GetScreensRequest
import com.android.settingslib.graph.LocalCatalystV2Provider
import com.android.settingslib.graph.Parameter
import com.android.settingslib.graph.ParametersMap
import com.android.settingslib.graph.PreconditionInstance
import com.android.settingslib.graph.PreconditionState
import com.android.settingslib.graph.PreferenceDefinition
import com.android.settingslib.graph.PreferenceRelation
import com.android.settingslib.graph.ScreenDefinition
import com.android.settingslib.graph.SetPreferencesRequest
import com.android.settingslib.graph.TypeSpecState
import com.android.settingslib.graph.getAppFunctionLaunchIntent
import com.android.settingslib.graph.proto.PreconditionStability
import com.android.settingslib.ipc.ApiPermissionChecker
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItemMetadata
import com.google.android.appfunctions.schema.common.v1.devicestate.ItemizationDetail
import com.google.android.appfunctions.schema.common.v1.devicestate.ItemizationType
import com.google.android.appfunctions.schema.common.v1.devicestate.PerScreenMetadata
import com.google.android.appfunctions.schema.common.v1.devicestate.Sensitivity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope

/**
 * A [DeviceStateExecutor] that provides device state metadata information for Settings using
 * Catalyst V2 API.
 */
class CatalystStateMetadataV2ProviderExecutor(private val context: Context) : DeviceStateExecutor {

    // this is running in appfunctions so no further permission check is needed
    private val provider: CatalystV2Provider =
        LocalCatalystV2Provider(
            context = context,
            readPermissionChecker = ApiPermissionChecker.alwaysAllow<Any>(),
            setPreferencesPermissionChecker =
                ApiPermissionChecker.alwaysAllow<SetPreferencesRequest>(),
        )

    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateExecutorResult {
        Log.d(TAG, "execute called for $appFunctionType")

        val request =
            GetScreensRequest(
                includeFilters = emptySet(),
                excludeFilters =
                    setOf(GetFilter(key = null, tag = PreferencesApiScreen.APP_FUNCTION_NONE)),
                includeDynamicData = true,
                includePreferences = true,
                includeTypeSpecs = true,
                includePreconditions = true,
                ignorePageLimit = true,
            )
        val response = provider.getScreens(request, Binder.getCallingPid(), Binder.getCallingUid())
        Log.d(TAG, "getScreens returned ${response.screens.size} screens")
        val allScreens = response.screens
        val allPreferences = response.preferences.associateBy { it.definition.key }
        val allTypeSpecs = response.typeSpecs.associateBy { it.definition.typeSpecKey }
        val preconditionStates =
            response.preconditions.associateBy { it.definition.preconditionKey ?: "" }

        val perScreenDeviceStatesList = supervisorScope {
            allScreens
                .map { screenResponse ->
                    async {
                        val definition = screenResponse.definition
                        val screenKey = definition.key

                        val deviceStateItemMetadataList = mutableListOf<DeviceStateItemMetadata>()

                        for (element in definition.elements) {
                            if (element is PreferenceRelation) {
                                val prefKey = element.key
                                val prefState = allPreferences[prefKey] ?: continue
                                val prefDef = prefState.definition

                                val sensitivityLevel = prefDef.sensitivity.toSensitivity()

                                val writable = !prefDef.isReadOnly

                                val typeSpecKey = prefDef.type.typeSpecKey
                                val typeSpecState = typeSpecKey?.let { allTypeSpecs[it] }
                                val possibleValues = typeSpecState?.let {
                                    formatPossibleValues(prefKey, prefDef, it)
                                }

                                val hintText =
                                    buildHintText(definition, prefDef, preconditionStates)

                                deviceStateItemMetadataList.add(
                                    DeviceStateItemMetadata(
                                        key = "$screenKey/$prefKey",
                                        purpose = prefDef.purpose,
                                        name = null,
                                        sensitivity = sensitivityLevel,
                                        writable = writable,
                                        possibleValues = possibleValues,
                                        hintText = hintText,
                                    )
                                )
                            }
                        }

                        val description = buildScreenDescription(definition, preconditionStates)
                        val itemizationTypesList =
                            definition.params?.params?.values?.map { it.type.typeSpecKey }
                                ?: emptyList()

                        val isParameterized = definition.params != null
                        // appfunction response uses ITEMIZATION_PLACEHOLDER instead of the direct
                        // parameter
                        val parametersMap =
                            if (isParameterized) {
                                ParametersMap.of(
                                    mapOf(
                                        "placeholder" to
                                            Parameter.ofValue(
                                                BasicValue.ofString(
                                                    CatalystStateGetterExecutor
                                                        .ITEMIZATION_PLACEHOLDER
                                                )
                                            )
                                    )
                                )
                            } else {
                                null
                            }
                        val launchingIntent = getAppFunctionLaunchIntent(screenKey, parametersMap)

                        PerScreenMetadata(
                            description = description,
                            deviceStateItemsMetadata = deviceStateItemMetadataList,
                            intentUri = launchingIntent,
                            itemizationTypes = itemizationTypesList,
                        )
                    }
                }
                .awaitAll()
        }

        val topLevelItemizationTypes =
            allTypeSpecs.values.map { mapTypeSpecToItemizationType(it) }.toSet()

        Log.d(
            TAG,
            "Returning ${perScreenDeviceStatesList.size} screens metadata and ${topLevelItemizationTypes.size} itemization types",
        )
        return DeviceStateMetadataProviderExecutorResult(
            metadata = perScreenDeviceStatesList,
            itemizationTypes = topLevelItemizationTypes,
            hintText = ITEMIZATION_HINT_TEXT,
        )
    }

    private fun mapPossibleValues(typeSpecState: TypeSpecState): String? {
        val definition = typeSpecState.definition
        if (definition.finite) {
            val instance = typeSpecState.instances.firstOrNull() ?: return null
            val values = instance.values
            val paramsMap = instance.parametersMap
            val optionsMap = paramsMap.params

            return values.joinToString(separator = ", ") { describedValue ->
                val valStr = describedValue.value.toValueString()
                val desc =
                    describedValue.descriptor
                        ?: optionsMap[valStr]?.value?.getStringValueOrNull()
                        ?: valStr
                "$valStr ($desc)"
            }
        } else {
            val typeStr =
                when (definition.type) {
                    BasicType.BOOLEAN -> "BOOL"
                    BasicType.INT -> {
                        val restrictions = definition.intRestrictions
                        if (restrictions != null) {
                            val filterList = mutableListOf<String>()
                            if (restrictions.min != Int.MIN_VALUE) {
                                filterList.add("min=${restrictions.min}")
                            }
                            if (restrictions.max != Int.MAX_VALUE) {
                                filterList.add("max=${restrictions.max}")
                            }
                            if (restrictions.step > 1) {
                                filterList.add("step=${restrictions.step}")
                            }
                            val filterStr = filterList.joinToString(", ")
                            if (filterStr.isEmpty()) "INTEGER" else "INTEGER($filterStr)"
                        } else {
                            "INTEGER"
                        }
                    }
                    BasicType.DOUBLE -> "FLOAT" // Map double to FLOAT for LLM
                    BasicType.LONG -> "LONG"
                    BasicType.STRING -> "STRING"
                    else -> ""
                }
            return typeStr
        }
    }

    private fun formatPossibleValues(
        prefKey: String,
        prefDef: PreferenceDefinition,
        typeSpecState: TypeSpecState,
    ): String? {
        val typeSpecKey = prefDef.type.typeSpecKey
        return if (typeSpecKey != prefKey) {
            val builder = StringBuilder("itemization:$typeSpecKey")
            val unit = typeSpecState.definition.unitOfMeasurement
            if (unit != null) {
                builder.append(" [unit=$unit]")
            }
            builder.toString()
        } else {
            mapPossibleValues(typeSpecState)
        }
    }

    private fun buildHintText(
        screenDef: ScreenDefinition,
        prefDef: PreferenceDefinition,
        preconditionStates: Map<String, PreconditionState>,
    ): String? {
        val list = mutableListOf<String>()

        // 1. Access preconditions (screen level + preference level)
        val accessRelations = screenDef.preconditions + prefDef.accessPreconditions
        val accessDescriptions =
            accessRelations
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it]?.definition?.description }
                .filter { it.isNotEmpty() }
        if (accessDescriptions.isNotEmpty()) {
            list.add("Preconditions to accessing: ${accessDescriptions.joinToString(", ")}.")
        }

        // 2. Get preconditions
        val getDescriptions =
            prefDef.getPreconditions
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it]?.definition?.description }
                .filter { it.isNotEmpty() }
        if (getDescriptions.isNotEmpty()) {
            list.add("Preconditions to getting: ${getDescriptions.joinToString(", ")}.")
        }

        // 3. Set preconditions
        val setDescriptions =
            prefDef.writePreconditions
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it]?.definition?.description }
                .filter { it.isNotEmpty() }
        if (setDescriptions.isNotEmpty()) {
            list.add("Preconditions to setting: ${setDescriptions.joinToString(", ")}.")
        }

        val setWarning = prefDef.setWarning
        if (!setWarning.isNullOrEmpty()) {
            list.add(setWarning)
        }

        // 5. Stable access failures
        val firstStableAccessFailure =
            accessRelations
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it] }
                .flatMap { it.instances ?: emptySet<PreconditionInstance>() }
                .firstOrNull {
                    !it.allowed &&
                        it.stabilityLevel == PreconditionStability.STABLE_UNTIL_APK_UPDATE.number
                }
                ?.disallowedReason
                ?.takeIf { it.isNotEmpty() }
        if (firstStableAccessFailure != null) {
            list.add(
                "This is permanently unavailable on this device due to: $firstStableAccessFailure."
            )
        }

        // 6. Stable set failures
        val setRelations =
            screenDef.preconditions + prefDef.accessPreconditions + prefDef.writePreconditions
        val firstStableSetFailure =
            setRelations
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it] }
                .flatMap { it.instances ?: emptySet<PreconditionInstance>() }
                .firstOrNull {
                    !it.allowed &&
                        it.stabilityLevel == PreconditionStability.STABLE_UNTIL_APK_UPDATE.number
                }
                ?.disallowedReason
                ?.takeIf { it.isNotEmpty() }
        if (firstStableSetFailure != null) {
            list.add(
                "Setting this preference is permanently unavailable on this device due to: $firstStableSetFailure."
            )
        }

        return buildDescriptionParagraph(*list.toTypedArray(), separator = "\n").takeIf {
            it.isNotEmpty()
        }
    }

    private fun buildScreenDescription(
        screenDef: ScreenDefinition,
        preconditionStates: Map<String, PreconditionState>,
    ): String {
        val list = mutableListOf<String>()
        if (shouldIncludeScreenKey()) {
            list.add("[key=${screenDef.key}]")
        }
        if (screenDef.purpose.isNotEmpty()) {
            list.add(screenDef.purpose)
        }

        val accessRelations = screenDef.preconditions
        val accessDescriptions =
            accessRelations
                .map { it.preconditionKey }
                .mapNotNull { preconditionStates[it]?.definition?.description }
                .filter { it.isNotEmpty() }
        if (accessDescriptions.isNotEmpty()) {
            list.add("Preconditions to accessing: ${accessDescriptions.joinToString(", ")}.")
        }

        val accessPrecondStates =
            accessRelations.map { it.preconditionKey }.mapNotNull { preconditionStates[it] }
        val stableAccessFailures =
            accessPrecondStates
                .mapNotNull { precondState ->
                    val instances = precondState.instances ?: emptySet()
                    if (instances.isEmpty()) {
                        null
                    } else {
                        val failures = instances.filter {
                            !it.allowed &&
                                it.stabilityLevel ==
                                    PreconditionStability.STABLE_UNTIL_APK_UPDATE.number
                        }
                        if (failures.size == instances.size) {
                            failures
                                .mapNotNull { it.disallowedReason }
                                .firstOrNull { it.isNotEmpty() }
                        } else {
                            null
                        }
                    }
                }
                .toSet()
        if (stableAccessFailures.isNotEmpty()) {
            list.add(
                "This is permanently unavailable on this device due to: ${stableAccessFailures.joinToString(", ")}."
            )
        }

        return buildDescriptionParagraph(*list.toTypedArray())
    }

    private fun shouldIncludeScreenKey(): Boolean {
        val isDebuggable =
            (context.applicationContext.applicationInfo.flags and
                ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return isDebuggable &&
            Global.getInt(
                context.contentResolver,
                "com.android.settings.APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION",
                0,
            ) == 1
    }

    private fun mapTypeSpecToItemizationType(typeSpecState: TypeSpecState): ItemizationType {
        val definition = typeSpecState.definition
        val valuesList = mutableListOf<ItemizationDetail>()

        if (definition.finite) {
            val instance = typeSpecState.instances.firstOrNull()
            val values = instance?.values
            val paramsMap = instance?.parametersMap
            val optionsMap = paramsMap?.params

            values?.forEach { describedValue ->
                val valStr = describedValue.value.toValueString()
                val desc =
                    describedValue.descriptor
                        ?: optionsMap?.get(valStr)?.value?.getStringValueOrNull()
                        ?: valStr
                valuesList.add(ItemizationDetail(key = valStr, value = desc))
            }
        }

        return ItemizationType(
            key = definition.typeSpecKey,
            hintText = definition.description.ifEmpty { null },
            values = valuesList,
        )
    }

    private fun BasicValue.toValueString(): String {
        return when (this) {
            is BasicValue.StringValue -> value
            is BasicValue.IntValue -> value.toString()
            is BasicValue.BooleanValue -> value.toString()
            is BasicValue.DoubleValue -> value.toString()
            is BasicValue.LongValue -> value.toString()
            is BasicValue.UnknownValue -> ""
        }
    }

    private fun BasicValue.getStringValueOrNull(): String? {
        return (this as? BasicValue.StringValue)?.value
    }

    companion object {
        private const val TAG = "CatalystStateMetadataV2ProviderExecutor"
        internal const val ITEMIZATION_HINT_TEXT =
            "When an intentUri includes '%24itemization', that must be replaced by an actual itemization value before launching."
    }
}

internal fun (@SensitivityLevel Int).toSensitivity(): String? {
    return when (this) {
        SensitivityLevel.MUST_PROVIDE_UNDO -> Sensitivity.MUST_PROVIDE_UNDO
        SensitivityLevel.REQUIRES_CONFIRMATION -> Sensitivity.REQUIRES_CONFIRMATION
        else -> null
    }
}
