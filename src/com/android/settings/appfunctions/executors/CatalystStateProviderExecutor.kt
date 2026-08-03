/*
 * Copyright 2025 The Android Open Source Project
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
import android.os.BaseBundle
import android.os.Process
import android.os.SystemClock
import android.provider.Settings.Global
import android.util.Log
import com.android.settings.appfunctions.CatalystConfig
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateProviderExecutorResult
import com.android.settings.appfunctions.executors.timeoutrunner.AsyncScreenTimeoutRunner
import com.android.settings.appfunctions.executors.timeoutrunner.ScreenTimeoutResult
import com.android.settings.appfunctions.executors.timeoutrunner.ScreenTimeoutRunner
import com.android.settings.appfunctions.utils.buildDescriptionParagraph
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.graph.getStorage
import com.android.settingslib.metadata.PersistentPreference
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceHierarchyNode
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.ReadWritePermit.Companion.ALLOW
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.accessPreconditionsAsString
import com.android.settingslib.metadata.getPreferencePurpose
import com.android.settingslib.metadata.getPreferenceScreenTitle
import com.android.settingslib.metadata.getPreferenceTitle
import com.android.settingslib.metadata.getTrampolinedLaunchIntent
import com.android.settingslib.metadata.isExposable
import com.android.settingslib.metadata.preferencesapi.ApiPreference
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.markStringAsExternalData
import com.android.settingslib.metadata.resolvedAccessAndGetPreconditionsAsString
import com.android.settingslib.metadata.resolvedSetPreconditionsAsString
import com.android.settingslib.metadata.setPreconditionsAsString
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.android.settingslib.utils.applications.AppUtils
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.LocalizedString
import com.google.android.appfunctions.schema.common.v1.devicestate.PerScreenDeviceStates
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/* A [DeviceStateProvider] that provides device state information for Settings that are
exposed using Catalyst framework. Configured in [CatalystStateProviderConfig]. */
class CatalystStateProviderExecutor
@JvmOverloads
constructor(
    val config: CatalystConfig,
    private val context: Context,
    private val englishContext: Context,
    private val timeoutRunner: ScreenTimeoutRunner = AsyncScreenTimeoutRunner(),
) : DeviceStateExecutor {
    private val perScreenConfigMap =
        config.screenConfigs.filter { it.enabled }.associateBy { it.screenKey }
    private val screenKeyList = perScreenConfigMap.keys.toList()
    private val apiContext = PreferenceScreenRegistry.apiContextGenerator(context)

    override suspend fun execute(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument?,
    ): DeviceStateProviderExecutorResult {
        // Cache the app list as it is used for multiple screens and is expensive to compute.
        AppListRepositoryImpl.useCaching = true
        try {
            val perScreenDeviceStatesList = mutableListOf<PerScreenDeviceStates>()
            val maxParallelism =
                Global.getInt(
                    context.contentResolver,
                    SETTING_MAX_PARALLELISM,
                    DEFAULT_MAX_PARALLELISM,
                )
            val perScreenTimeoutMs =
                Global.getLong(
                        context.contentResolver,
                        SETTING_PER_SCREEN_TIMEOUT_MS,
                        DEFAULT_PER_SCREEN_TIMEOUT_MS,
                    )
                    .milliseconds
            val maxExecutionTimeMs =
                Global.getLong(
                        context.contentResolver,
                        SETTING_MAX_EXECUTION_TIME_MS,
                        DEFAULT_MAX_EXECUTION_TIME_MS,
                    )
                    .milliseconds

            val logAppFunctionTime =
                Global.getInt(context.contentResolver, SETTING_LOG_APPFUNCTION_TIME, 1) == 1
            val shouldIncludeScreenKey =
                AppUtils.isDebuggable() &&
                    Global.getInt(
                        context.contentResolver,
                        APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION,
                        0,
                    ) == 1

            val semaphore = Semaphore(maxParallelism)
            var deferredList = emptyList<Pair<String, Deferred<List<PerScreenDeviceStates>?>>>()
            val timeLogs = ConcurrentHashMap<String, Long>()

            val startTimeAll = SystemClock.elapsedRealtime()
            withTimeoutOrNull(maxExecutionTimeMs) {
                coroutineScope {
                    deferredList = screenKeyList.map { screenKey ->
                        screenKey to
                            async {
                                processScreenKey(
                                    screenKey,
                                    appFunctionType,
                                    perScreenTimeoutMs,
                                    semaphore,
                                    shouldIncludeScreenKey,
                                    logAppFunctionTime,
                                    timeLogs,
                                )
                            }
                    }
                    deferredList.map { it.second }.awaitAll()
                }
            } ?: Log.w(TAG, "Max execution time of $maxExecutionTimeMs exceeded.")

            if (logAppFunctionTime) {
                val totalTime = SystemClock.elapsedRealtime() - startTimeAll
                Log.d(TAG, "AppFunction $appFunctionType took ${totalTime}ms")
                timeLogs.entries
                    .sortedByDescending { if (it.value == -1L) Long.MAX_VALUE else it.value }
                    .forEach { entry ->
                        val timeStr = if (entry.value == -1L) "timed out" else "${entry.value}ms"
                        Log.d(TAG, "Screen ${entry.key} took $timeStr")
                    }
            }

            val completedKeys = mutableSetOf<String>()
            val results = mutableListOf<List<PerScreenDeviceStates>>()

            for ((screenKey, deferred) in deferredList) {
                if (deferred.isCompleted && !deferred.isCancelled) {
                    completedKeys.add(screenKey)
                    val res = deferred.getCompleted()
                    if (res != null) {
                        results.add(res)
                    }
                }
            }

            val incompleteKeys = screenKeyList - completedKeys
            if (incompleteKeys.isNotEmpty()) {
                Log.w(TAG, "Screens not processed due to max execution time: $incompleteKeys")
            }

            perScreenDeviceStatesList.addAll(results.flatten())
            return DeviceStateProviderExecutorResult(states = perScreenDeviceStatesList)
        } finally {
            // Disable caching for the next execution to avoid stale data.
            AppListRepositoryImpl.useCaching = false
        }
    }

    private suspend fun processScreenKey(
        screenKey: String,
        appFunctionType: DeviceStateAppFunctionType,
        perScreenTimeoutMs: Duration,
        semaphore: Semaphore,
        shouldIncludeScreenKey: Boolean,
        logAppFunctionTime: Boolean,
        timeLogs: ConcurrentHashMap<String, Long>,
    ): List<PerScreenDeviceStates>? {
        var executionTime = -1L
        try {
            return semaphore.withPermit {
                val startTime = SystemClock.elapsedRealtime()
                try {
                    val result =
                        timeoutRunner.runWithTimeout(perScreenTimeoutMs) {
                            processScreenKeyInternal(
                                screenKey,
                                appFunctionType,
                                shouldIncludeScreenKey,
                            )
                        }
                    handleScreenTimeoutResult(
                        screenKey,
                        perScreenTimeoutMs,
                        result,
                        logAppFunctionTime,
                        timeLogs,
                    )
                } finally {
                    executionTime = SystemClock.elapsedRealtime() - startTime
                }
            }
        } finally {
            if (logAppFunctionTime && !timeLogs.containsKey(screenKey)) {
                if (executionTime == -1L) {
                    Log.e(TAG, "executionTime is -1 for screen: $screenKey")
                    timeLogs[screenKey] = -1L
                } else {
                    timeLogs[screenKey] = executionTime
                }
            }
        }
    }

    private fun handleScreenTimeoutResult(
        screenKey: String,
        perScreenTimeoutMs: Duration,
        result: ScreenTimeoutResult<List<PerScreenDeviceStates>?>,
        logAppFunctionTime: Boolean,
        timeLogs: ConcurrentHashMap<String, Long>,
    ): List<PerScreenDeviceStates>? =
        when (result) {
            is ScreenTimeoutResult.Success -> result.value
            is ScreenTimeoutResult.TimedOut -> {
                Log.e(
                    TAG,
                    "Timed out building screen: $screenKey, with timeout $perScreenTimeoutMs",
                )
                if (logAppFunctionTime) {
                    timeLogs[screenKey] = -1L
                }
                null
            }
            is ScreenTimeoutResult.Failure -> {
                Log.e(TAG, "Failed building screen: $screenKey", result.cause)
                null
            }
        }

    private suspend fun CoroutineScope.processScreenKeyInternal(
        screenKey: String,
        appFunctionType: DeviceStateAppFunctionType,
        shouldIncludeScreenKey: Boolean,
    ): List<PerScreenDeviceStates>? {
        try {
            val hierarchyMap =
                getEnabledPreferencesHierarchy(
                    config,
                    context,
                    apiContext,
                    appFunctionType,
                    screenKey,
                )
            if (hierarchyMap.isEmpty()) return null

            val firstInstance = hierarchyMap.entries.first()
            val firstScreenMetadata = firstInstance.key
            val firstPreferences = firstInstance.value

            if (!firstScreenMetadata.isExposable(context)) return null
            if (!firstScreenMetadata.isFlagEnabled(context)) return null

            val hasNonStaticInfo =
                firstScreenMetadata.accessPreconditionsAsString(context) != null ||
                    firstScreenMetadata.setPreconditionsAsString(context) != null ||
                    firstScreenMetadata.getEnabledDescription() != null ||
                    (firstScreenMetadata as? PreferenceAvailabilityProvider)
                        ?.availabilityDescription != null

            val hasStateProvidingPreference = firstPreferences.any {
                it.metadata.isExposable(context)
            }

            return if (hasNonStaticInfo || hasStateProvidingPreference) {
                hierarchyMap.mapNotNull { (screenMetadata, preferences) ->
                    buildPerScreenDeviceStates(screenMetadata, preferences, shouldIncludeScreenKey)
                }
            } else {
                null
            }
        } catch (e: Throwable) {
            Log.e(TAG, "error building $screenKey", e)
            return null
        }
    }

    private suspend fun buildPerScreenDeviceStates(
        screenMetaData: PreferenceScreenMetadata,
        preferencesHierarchy: List<PreferenceHierarchyNode>,
        shouldIncludeScreenKey: Boolean,
    ): PerScreenDeviceStates {
        val deviceStateItemList = mutableListOf<DeviceStateItem>()
        preferencesHierarchy.forEach {
            val metadata = it.metadata
            val jsonValue =
                if (metadata is PersistentPreference<*>) {
                    getDeviceStateItemValueForPreference(metadata)
                } else {
                    null
                }
            jsonValue?.let {
                deviceStateItemList.add(
                    DeviceStateItem(
                        // Binding key is either equal to the key or contains the package name or
                        // other item specific id necessary to distinguish the items.
                        key = "${screenMetaData.key}/${metadata.bindingKey}",
                        purpose = metadata.getPreferencePurpose(context).toString(),
                        name = metadata.getName(),
                        jsonValue = it,
                        hintText = metadata.getHint(),
                    )
                )
            }
        }

        val basicDescription =
            buildDescriptionParagraph(
                screenMetaData.getPreferenceScreenTitle(context)?.toString(),
                screenMetaData.getPreferencePurpose(context).toString(),
                screenMetaData.resolvedAccessAndGetPreconditionsAsString(context, apiContext),
                screenMetaData.resolvedSetPreconditionsAsString(context, apiContext),
            )

        val keyParameters = screenMetaData.keyParameters

        val descriptionSuffix =
            if (keyParameters != null && keyParameters != ValidatedKeyParameters.EMPTY) {
                "${keyParameters.toParametersString()}"
            } else {
                val arguments = screenMetaData.arguments?.clone() as? BaseBundle
                arguments?.remove("source")
                if (arguments == null) {
                    ""
                } else {
                    ". " + arguments.keySet().joinToString(", ") { "$it=${arguments.get(it)}" }
                }
            }
        val descriptionPrefix = if (shouldIncludeScreenKey) "[key=${screenMetaData.key}]" else ""
        val description = descriptionPrefix + basicDescription + descriptionSuffix

        val intentUri =
            screenMetaData
                .getTrampolinedLaunchIntent(null)
                .apply {
                    if (keyParameters != null && keyParameters != ValidatedKeyParameters.EMPTY) {
                        putExtra(
                            PreferenceScreenMetadata.EXTRA_ITEMIZATION,
                            keyParameters.values.values.joinToString(","),
                        )
                    }
                }
                .toUri(Intent.URI_INTENT_SCHEME)

        val states =
            PerScreenDeviceStates(
                description = description,
                deviceStateItems = deviceStateItemList,
                intentUri = intentUri,
            )

        return states
    }

    private fun PreferenceMetadata.getName() =
        if (this is PreferencesApiScreen || this is ApiPreference<*, *>) null
        else {
            val englishString = this.getPreferenceTitle(englishContext).toString()
            val localizedString = this.getPreferenceTitle(context).toString()
            if (englishString != "null" || localizedString != "null") {
                LocalizedString(
                    english = this.getPreferenceTitle(englishContext).toString(),
                    localized = this.getPreferenceTitle(context).toString(),
                )
            } else null
        }

    private suspend fun PreferenceMetadata.getHint() =
        listOfNotNull(
                resolvedAccessAndGetPreconditionsAsString(context, apiContext),
                resolvedSetPreconditionsAsString(context, apiContext),
            )
            .joinToString(". ")

    private fun getDeviceStateItemValueForPreference(metadata: PersistentPreference<*>): String? {
        val allowedRead =
            metadata.isReadAllowedExecutors(
                context = context,
                apiContext = apiContext,
                callingPid = Process.myPid(),
                callingUid = Process.myUid(),
            )

        if (!allowedRead) {
            return "Error: Not allowed to read value"
        }

        val storage = metadata.getStorage(context, apiContext)
        val value = storage.getValue(metadata.key, metadata.valueType as Class<*>) ?: return null

        return when {
            metadata.valueType == String::class.java -> {
                // We should be smarter here and only mark external if the data is
                // actually unsafe.
                markStringAsExternalData(value as String)
            }

            metadata.valueType == List::class.java && metadata is ApiPreference<*, *> -> {
                val apiPref = metadata as ApiPreference<List<Any>, List<Any>>
                (value as? List<Any>)?.let(apiPref.type.externalType::toString)
            }

            else -> value.toString()
        }
    }

    fun <T> PersistentPreference<T>.isReadAllowedExecutors(
        context: Context,
        apiContext: ApiContext,
        callingPid: Int,
        callingUid: Int,
    ) =
        when (this) {
            is ApiPreference<*, *> -> this.getReadPermit(context, apiContext)
            else -> this.getReadPermit(context, callingPid, callingUid)
        } == ALLOW &&
            this.isExposable(context) &&
            (this as? PreferenceAvailabilityProvider)?.isAvailable(context) ?: true

    companion object {
        private const val TAG = "CatalystStateProviderExecutor"
    }
}
