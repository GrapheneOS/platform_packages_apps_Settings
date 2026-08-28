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

package com.android.settings.appfunctions

import android.app.KeyguardManager
import android.app.appfunctions.AppFunctionException
import android.app.appfunctions.AppFunctionException.ERROR_CANCELLED
import android.app.appfunctions.AppFunctionException.ERROR_DENIED
import android.app.appfunctions.AppFunctionException.ERROR_FUNCTION_NOT_FOUND
import android.app.appfunctions.AppFunctionException.ERROR_SYSTEM_ERROR
import android.app.appfunctions.AppFunctionService
import android.app.appfunctions.ExecuteAppFunctionRequest
import android.app.appfunctions.ExecuteAppFunctionResponse
import android.app.appsearch.GenericDocument
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.pm.SigningInfo
import android.content.res.Configuration
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.os.SystemClock
import android.os.Trace
import android.provider.Settings
import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.VisibleForTesting
import com.android.settings.appfunctions.executors.AndroidApiStateMetadataProviderExecutor
import com.android.settings.appfunctions.executors.AndroidApiStateProviderExecutor
import com.android.settings.appfunctions.executors.AndroidApiStateSetterExecutor
import com.android.settings.appfunctions.executors.CatalystStateGetterV2Executor
import com.android.settings.appfunctions.executors.CatalystStateMetadataV2ProviderExecutor
import com.android.settings.appfunctions.executors.CatalystStateSetterV2Executor
import com.android.settings.appfunctions.executors.CatalystV2StateProviderExecutor
import com.android.settings.appfunctions.executors.DeviceStateExecutor
import com.android.settings.flags.Flags
import com.android.settings.metrics.AppFunctionMetricsLogger
import com.android.settings.metrics.toMetricsId
import com.android.settings.utils.getLocale
import com.android.settingslib.metadata.AppFunctionMetricsLoggerInterface
import com.android.settingslib.metadata.SettingsApiCallerSourceContext
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * An abstract [AppFunctionService] that provides device state information.
 *
 * Subclasses must implement [executors] to define the data sources and transformations for device
 * state.
 */
@Keep
abstract class AbstractDeviceStateAppFunctionService : AppFunctionService() {
    open val metricsLogger: AppFunctionMetricsLoggerInterface = AppFunctionMetricsLogger()

    protected lateinit var englishContext: Context
        private set

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val executionMutex = Mutex()
    open val executionTimeoutMs: Long
        get() =
            Settings.Global.getLong(
                applicationContext.contentResolver,
                SETTING_EXECUTION_TIMEOUT_MS,
                DEFAULT_EXECUTION_TIMEOUT_MS,
            )

    open val deviceStateProviderExecutors: List<DeviceStateExecutor> by lazy {
        listOf(
            CatalystV2StateProviderExecutor(getSettingsCatalystConfig(), englishContext),
            AndroidApiStateProviderExecutor(englishContext),
        )
    }
    val deviceStateProviderAggregator by lazy {
        DeviceStateProviderAggregator(deviceStateProviderExecutors)
    }

    open val deviceStateItemProviderExecutors: List<DeviceStateExecutor> by lazy {
        val executor = CatalystStateGetterV2Executor(englishContext)
        listOf(executor)
    }
    val deviceStateItemProviderAggregator by lazy {
        DeviceStateItemProviderAggregator(deviceStateItemProviderExecutors)
    }

    open val deviceStateScreenProviderExecutors: List<DeviceStateExecutor> by lazy {
        val executor = CatalystStateGetterV2Executor(englishContext)
        listOf(executor)
    }
    val deviceStateScreenProviderAggregator by lazy {
        DeviceStateScreenProviderAggregator(deviceStateScreenProviderExecutors)
    }

    open val deviceStateMetadataProviderExecutors: List<DeviceStateExecutor> by lazy {
        val catalystMetadataExecutor = CatalystStateMetadataV2ProviderExecutor(englishContext)
        listOf(catalystMetadataExecutor, AndroidApiStateMetadataProviderExecutor(englishContext))
    }
    val deviceStateMetadataProviderAggregator by lazy {
        DeviceStateMetadataProviderAggregator(deviceStateMetadataProviderExecutors)
    }

    open val deviceStateSetterExecutors: List<DeviceStateExecutor> by lazy {
        val catalystSetterExecutor = CatalystStateSetterV2Executor(applicationContext)
        listOf(catalystSetterExecutor, AndroidApiStateSetterExecutor(applicationContext))
    }
    val deviceStateSetterAggregator by lazy {
        DeviceStateSetterAggregator(deviceStateSetterExecutors)
    }

    open val aggregators: Map<DeviceStateAppFunctionType, DeviceStateAggregator> by lazy {
        val map =
            mutableMapOf(
                DeviceStateAppFunctionType.GET_UNCATEGORIZED to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_STORAGE to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_BATTERY to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_MOBILE_DATA to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_NOTIFICATIONS to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_APPS to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_METADATA to deviceStateMetadataProviderAggregator,
                DeviceStateAppFunctionType.GET_DEVICE_STATE to deviceStateItemProviderAggregator,
                DeviceStateAppFunctionType.SET_DEVICE_STATE to deviceStateSetterAggregator,
                DeviceStateAppFunctionType.ADJUST_DEVICE_STATE_BY_PERCENTAGE to
                    deviceStateSetterAggregator,
                DeviceStateAppFunctionType.OFFSET_DEVICE_STATE_BY_VALUE to
                    deviceStateSetterAggregator,
            )
        if (Flags.catalystMigration26q3()) {
            map[DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS] =
                deviceStateItemProviderAggregator
            map[DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS] =
                deviceStateScreenProviderAggregator
        }
        map
    }

    override fun onCreate() {
        super.onCreate()
        englishContext = createEnglishContext()
    }

    final override fun onExecuteFunction(
        request: ExecuteAppFunctionRequest,
        callingPackage: String,
        callingPackageSigningInfo: SigningInfo,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException>,
    ) {
        val appFunctionType = DeviceStateAppFunctionType.fromId(request.functionIdentifier)
        val targetKeys =
            appFunctionType?.let { extractTargetKeys(it, request.parameters) } ?: emptyList()
        if (appFunctionType == null) {
            metricsLogger.logAppFunctionError(
                callingPackage,
                ERROR_FUNCTION_NOT_FOUND,
                applicationContext,
                null,
                targetKeys,
            )
            callback.onError(
                AppFunctionException(
                    ERROR_FUNCTION_NOT_FOUND,
                    "${request.functionIdentifier} not supported.",
                )
            )
            return
        }

        if (
            shouldCheckForDeviceLock(request.parameters, appFunctionType) &&
                applicationContext.getSystemService(KeyguardManager::class.java).isDeviceLocked
        ) {
            metricsLogger.logAppFunctionError(
                callingPackage,
                ERROR_DENIED,
                applicationContext,
                appFunctionType.toMetricsId(),
                targetKeys,
            )

            // Any code beyond this point will not execute
            callback.onError(
                AppFunctionException(
                    ERROR_DENIED,
                    "Attempting to execute a device state app function while " +
                        "the device is locked.",
                )
            )
            return
        }

        // Use NonCancellable to ensure that once execution starts, it runs to completion
        // even if the service is stopped or its parent scope is cancelled. This guarantees
        // we always release the mutex, log metrics, and invoke the callback (preventing client
        // hangs). Inside, we use a cancellable coroutineScope to still support client-triggered
        // cancellation (via cancellationSignal) and timeouts (via withTimeout).
        backgroundScope.launch(
            NonCancellable +
                SettingsApiCallerSourceContext(
                    SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION
                )
        ) {
            Trace.beginAsyncSection("DeviceStateAppFunction ${request.functionIdentifier}", 0)
            Log.d(TAG, "device state app function ${request.functionIdentifier} called.")
            if (!aggregators.containsKey(appFunctionType)) {
                metricsLogger.logAppFunctionError(
                    callingPackage,
                    ERROR_FUNCTION_NOT_FOUND,
                    applicationContext,
                    appFunctionType.toMetricsId(),
                    targetKeys,
                )
                // Any code beyond this point will not execute
                callback.onError(
                    AppFunctionException(
                        ERROR_FUNCTION_NOT_FOUND,
                        "${request.functionIdentifier} not supported.",
                    )
                )
                return@launch
            }
            try {
                coroutineScope {
                    val currentJob = coroutineContext[Job]
                    cancellationSignal.setOnCancelListener { currentJob?.cancel() }

                    withTimeout(executionTimeoutMs) {
                        executionMutex.withLock {
                            if (cancellationSignal.isCanceled) {
                                throw CancellationException()
                            }

                            val startMs = SystemClock.elapsedRealtime()

                            val responseData =
                                aggregators[appFunctionType]!!.aggregate(
                                    appFunctionType,
                                    request.parameters,
                                    applicationContext.getLocale().toString(),
                                )

                            val response = buildResponse(responseData)

                            val executeDurationMs = SystemClock.elapsedRealtime() - startMs
                            Log.d(TAG, "app function ${request.functionIdentifier} fulfilled.")

                            metricsLogger.logAppFunction(
                                appFunctionType.toMetricsId(),
                                callingPackage,
                                executeDurationMs,
                                applicationContext,
                                targetKeys,
                            )

                            callback.onResult(response)
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                metricsLogger.logAppFunctionError(
                    callingPackage,
                    ERROR_SYSTEM_ERROR,
                    applicationContext,
                    appFunctionType.toMetricsId(),
                    targetKeys,
                )
                Log.e(TAG, "device state app function ${request.functionIdentifier} timed out.")
                callback.onError(AppFunctionException(ERROR_SYSTEM_ERROR, "Request timed out"))
            } catch (e: CancellationException) {
                metricsLogger.logAppFunctionError(
                    callingPackage,
                    ERROR_CANCELLED,
                    applicationContext,
                    appFunctionType.toMetricsId(),
                    targetKeys,
                )
                Log.d(TAG, "device state app function ${request.functionIdentifier} cancelled.")
                callback.onError(AppFunctionException(ERROR_CANCELLED, "Request cancelled"))
            } catch (e: Exception) {
                // TODO(b/491141423): granular exceptions handle
                metricsLogger.logAppFunctionError(
                    callingPackage,
                    ERROR_SYSTEM_ERROR,
                    applicationContext,
                    appFunctionType.toMetricsId(),
                    targetKeys,
                )

                Log.e(TAG, "device state app function ${request.functionIdentifier} failed.", e)

                // Any code beyond this point will not execute
                callback.onError(
                    AppFunctionException(ERROR_SYSTEM_ERROR, e.message ?: e.javaClass.name)
                )
            } finally {
                Trace.endAsyncSection("DeviceStateAppFunction ${request.functionIdentifier}", 0)
            }
        }
    }

    private fun buildResponse(responseData: Any): ExecuteAppFunctionResponse {
        val resultBuilder = GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
        if (responseData is List<*>) {
            val platformDocuments =
                GenericDocumentToPlatformConverter.fromDocumentClassList(responseData)
            resultBuilder.setPropertyDocument(
                ExecuteAppFunctionResponse.PROPERTY_RETURN_VALUE,
                *platformDocuments,
            )
        } else {
            val platformDocument =
                GenericDocumentToPlatformConverter.fromDocumentClass(responseData)
            resultBuilder.setPropertyDocument(
                ExecuteAppFunctionResponse.PROPERTY_RETURN_VALUE,
                platformDocument,
            )
        }
        return ExecuteAppFunctionResponse(resultBuilder.build())
    }

    private fun createEnglishContext(): Context {
        val configuration = Configuration(applicationContext.resources.configuration)
        configuration.setLocale(Locale.US)
        return applicationContext.createConfigurationContext(configuration)
    }

    private fun shouldCheckForDeviceLock(
        params: GenericDocument,
        appFunctionType: DeviceStateAppFunctionType,
    ): Boolean {
        return params
            .getPropertyDocument(appFunctionType.functionId + PARAMS_SUFFIX)
            ?.getPropertyBoolean(PROPERTY_REQUEST_INITIATED_WHILE_UNLOCKED) != true
    }

    @VisibleForTesting
    open fun extractTargetKeys(
        appFunctionType: DeviceStateAppFunctionType,
        params: GenericDocument,
    ): List<String> {
        val paramPropertyName = "${appFunctionType.functionId}$PARAMS_SUFFIX"
        return when (appFunctionType) {
            DeviceStateAppFunctionType.GET_DEVICE_STATE -> {
                val doc = params.getPropertyDocument(paramPropertyName)
                listOfNotNull(doc?.getPropertyString(PROPERTY_KEY))
            }
            DeviceStateAppFunctionType.SET_DEVICE_STATE,
            DeviceStateAppFunctionType.OFFSET_DEVICE_STATE_BY_VALUE,
            DeviceStateAppFunctionType.ADJUST_DEVICE_STATE_BY_PERCENTAGE -> {
                runCatching {
                        listOf(GenericDeviceStateItemSetterParams(appFunctionType, params).getKey())
                    }
                    .getOrDefault(emptyList())
            }
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS -> {
                params.getPropertyDocumentArray(paramPropertyName)?.mapNotNull {
                    it.getPropertyString(PROPERTY_KEY)
                } ?: emptyList()
            }
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS -> {
                params.getPropertyDocumentArray(paramPropertyName)?.mapNotNull {
                    it.getPropertyString(PROPERTY_SCREEN_KEY)
                } ?: emptyList()
            }
            DeviceStateAppFunctionType.GET_METADATA,
            DeviceStateAppFunctionType.GET_UNCATEGORIZED,
            DeviceStateAppFunctionType.GET_STORAGE,
            DeviceStateAppFunctionType.GET_BATTERY,
            DeviceStateAppFunctionType.GET_MOBILE_DATA,
            DeviceStateAppFunctionType.GET_NOTIFICATIONS,
            DeviceStateAppFunctionType.GET_APPS -> emptyList()
        }
    }

    companion object {
        private const val TAG = "AbstractDeviceStateAppFunctionService"
        private const val ERROR_MESSAGE_SERVICE_BUSY = "Service busy"
        private const val DEFAULT_EXECUTION_TIMEOUT_MS = 30000L
        private const val SETTING_EXECUTION_TIMEOUT_MS =
            "com.android.settings.APP_FUNCTION_EXECUTION_TIMEOUT_MS"
        private const val PARAMS_SUFFIX = "Params"
        private const val PROPERTY_KEY = "key"
        private const val PROPERTY_SCREEN_KEY = "screenKey"
        private const val PROPERTY_REQUEST_INITIATED_WHILE_UNLOCKED =
            "requestInitiatedWhileUnlocked"
    }
}
