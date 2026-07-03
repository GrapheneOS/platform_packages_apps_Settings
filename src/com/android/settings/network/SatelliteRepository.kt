/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.network

import android.content.Context
import android.os.OutcomeReceiver
import android.telephony.NetworkRegistrationInfo
import android.telephony.TelephonyCallback
import android.telephony.TelephonyCallback.CarrierRoamingNtnListener
import android.telephony.TelephonyManager
import android.telephony.satellite.SatelliteAccessConfiguration
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteManager.SatelliteException
import android.telephony.satellite.SatelliteModemStateCallback
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.concurrent.futures.CallbackToFutureAdapter
import com.android.internal.telephony.flags.Flags
import com.android.settings.network.telephony.satellite.SatelliteCarrierSettingUtils
import com.android.settings.network.telephony.telephonyCallbackFlow
import com.google.common.util.concurrent.Futures.immediateFuture
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

/** A repository class for interacting with the SatelliteManager API. */
open class SatelliteRepository(private val context: Context) {

    /**
     * Checks if the satellite modem is enabled.
     *
     * @param executor The executor to run the asynchronous operation on
     * @return A ListenableFuture that will resolve to `true` if the satellite modem enabled,
     *   `false` otherwise.
     */
    fun requestIsEnabled(executor: Executor): ListenableFuture<Boolean> {
        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.w(TAG, "SatelliteManager is null")
            return immediateFuture(false)
        }

        return CallbackToFutureAdapter.getFuture { completer ->
            try {
                satelliteManager.requestIsEnabled(
                    executor,
                    object : OutcomeReceiver<Boolean, SatelliteException> {
                        override fun onResult(result: Boolean) {
                            Log.i(TAG, "Satellite modem enabled status: $result")
                            completer.set(result)
                        }

                        override fun onError(error: SatelliteException) {
                            super.onError(error)
                            Log.w(TAG, "Can't get satellite modem enabled status", error)
                            completer.set(false)
                        }
                    },
                )
                "requestIsEnabled"
            } catch (e: IllegalStateException) {
                Log.w(TAG, "IllegalStateException $e")
                completer.set(false)
            }
        }
    }

    /**
     * Checks if a satellite session has started.
     *
     * @param executor The executor to run the asynchronous operation on
     * @return A ListenableFuture that will resolve to `true` if a satellite session has started,
     *   `false` otherwise.
     */
    fun requestIsSessionStarted(executor: Executor): ListenableFuture<Boolean> {
        Log.d(TAG, "requestIsSessionStarted: isSessionStarted=$isSessionStarted")
        isSessionStarted?.let {
            return immediateFuture(it)
        }

        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.w(TAG, "SatelliteManager is null")
            return immediateFuture(false)
        }

        return CallbackToFutureAdapter.getFuture { completer ->
            val callback =
                object : SatelliteModemStateCallback {
                    override fun onSatelliteModemStateChanged(state: Int) {
                        val isSessionStarted = isSatelliteSessionStarted(state)
                        Log.i(
                            TAG,
                            "Satellite modem state changed: state=$state" +
                                ", isSessionStarted=$isSessionStarted",
                        )
                        completer.set(isSessionStarted)
                        try {
                            satelliteManager.unregisterForModemStateChanged(this)
                        } catch (e: IllegalStateException) {
                            Log.w(TAG, "IllegalStateException $e")
                        }
                    }
                }

            completer.addCancellationListener({
                try {
                    satelliteManager.unregisterForModemStateChanged(callback)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Error unregistering callback on cancellation: $e")
                }
            }, executor)

            var registered = false
            try {
                val registerResult = satelliteManager.registerForModemStateChanged(executor, callback)
                if (registerResult == SatelliteManager.SATELLITE_RESULT_SUCCESS) {
                    registered = true
                } else {
                    Log.w(TAG, "Failed to register callback: $registerResult")
                    completer.set(false)
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "IllegalStateException $e")
                completer.set(false)
            } finally {
                if (!registered) {
                    try {
                        satelliteManager.unregisterForModemStateChanged(callback)
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "Error cleaning up callback registration: $e")
                    }
                }
            }
            "requestIsSessionStarted"
        }
    }

    /**
     * Provides a Flow that emits the session state of the satellite modem. Updates are triggered
     * when the modem state changes.
     *
     * @param defaultDispatcher The CoroutineDispatcher to use (Defaults to `Dispatchers.Default`).
     * @return A Flow emitting `true` when the session is started and `false` otherwise.
     */
    fun getIsSessionStartedFlow(
        defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    ): Flow<Boolean> {
        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.w(TAG, "SatelliteManager is null")
            return flowOf(false)
        }

        return callbackFlow {
                val callback = SatelliteModemStateCallback { state ->
                    val isSessionStarted = isSatelliteSessionStarted(state)
                    Log.i(
                        TAG,
                        "Satellite modem state changed: state=$state" +
                            ", isSessionStarted=$isSessionStarted",
                    )
                    trySend(isSessionStarted)
                }
                var registerResult: Int = SatelliteManager.SATELLITE_RESULT_ERROR
                try {
                    registerResult =
                        satelliteManager.registerForModemStateChanged(
                            defaultDispatcher.asExecutor(),
                            callback,
                        )
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "IllegalStateException $e")
                }

                if (registerResult != SatelliteManager.SATELLITE_RESULT_SUCCESS) {
                    // If the registration failed (e.g., device doesn't support satellite),
                    // SatelliteManager will not emit the current state by callback.
                    // We send `false` value by ourself to make sure the flow has initial value.
                    Log.w(
                        TAG,
                        "Failed to register for satellite modem state change: $registerResult",
                    )
                    trySend(false)
                }

                awaitClose {
                    try {
                        satelliteManager.unregisterForModemStateChanged(callback)
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "IllegalStateException $e")
                    }
                }
            }
            .flowOn(Dispatchers.Default)
    }

    /**
     * Check if the modem is in a satellite session.
     *
     * @param state The SatelliteModemState provided by the SatelliteManager.
     * @return `true` if the modem is in a satellite session, `false` otherwise.
     */
    fun isSatelliteSessionStarted(@SatelliteManager.SatelliteModemState state: Int): Boolean {
        return when (state) {
            SatelliteManager.SATELLITE_MODEM_STATE_OFF,
            SatelliteManager.SATELLITE_MODEM_STATE_UNAVAILABLE,
            SatelliteManager.SATELLITE_MODEM_STATE_UNKNOWN -> false

            else -> true
        }
    }

    /**
     * @return A list with application package names which support Satellite service. e.g.
     *   "com.android.settings"
     */
    open fun getSatelliteDataOptimizedApps(): List<String> {
        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.d(TAG, "SatelliteManager is null")
            return emptyList()
        }
        try {
            return satelliteManager.getSatelliteDataOptimizedApps()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "IllegalStateException $e")
        }
        return emptyList()
    }

    /** Gets result of [CarrierRoamingNtnListener.onCarrierRoamingNtnAvailableServicesChanged]. */
    open fun carrierRoamingNtnAvailableServicesChangedFlow(subId: Int): Flow<Boolean> =
        context.telephonyCallbackFlow(subId) {
            object : TelephonyCallback(), CarrierRoamingNtnListener {
                override fun onCarrierRoamingNtnAvailableServicesChanged(
                    availableServices: IntArray
                ) {
                    val isSmsAvailable: Boolean =
                        availableServices.any { it ->
                            Log.d(TAG, "availableServices : $it")
                            it == NetworkRegistrationInfo.SERVICE_TYPE_SMS
                        }
                    Log.d(TAG, "isSmsAvailable : $isSmsAvailable")
                    trySend(isSmsAvailable)
                }

                override fun onCarrierRoamingNtnModeChanged(active: Boolean) {}
            }
        }

    /** Gets result of [SatelliteManager.requestIsSupported]. */
    open fun requestIsSupportedFlow(): Flow<Boolean> {
        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.w(TAG, "SatelliteManager is null")
            return flowOf(false)
        }
        return callbackFlow {
                val callback =
                    object : OutcomeReceiver<Boolean, SatelliteException> {
                        override fun onError(error: SatelliteException) {
                            super.onError(error)
                            trySend(false)
                        }

                        override fun onResult(result: Boolean) {
                            Log.w(TAG, "requestIsSupported : Result is $result")
                            trySend(result)
                        }
                    }

                satelliteManager.requestIsSupported(Dispatchers.Default.asExecutor(), callback)

                awaitClose {}
            }
            .flowOn(Dispatchers.Default)
    }

    /** Gets result of [SatelliteManager.requestIsSupported]. */
    open fun isSatelliteAccessConfigurationForCurrentLocationFlow(subid: Int): Flow<Boolean> {
        val satelliteManager: SatelliteManager? =
            context.getSystemService(SatelliteManager::class.java)
        if (satelliteManager == null) {
            Log.w(TAG, "SatelliteManager is null")
            return flowOf(false)
        }
        var carrierId =
            context.getSystemService(TelephonyManager::class.java).let {
                it.createForSubscriptionId(subid).let { it.simCarrierId }
            }
        return callbackFlow {
                val callback =
                    object : OutcomeReceiver<SatelliteAccessConfiguration, SatelliteException> {
                        override fun onError(error: SatelliteException) {
                            super.onError(error)
                            Log.d(
                                TAG,
                                "requestSatelliteAccessConfigurationForCurrentLocation SatelliteException : Exception is $error",
                            )
                            trySend(true)
                        }

                        override fun onResult(result: SatelliteAccessConfiguration) {
                            Log.d(
                                TAG,
                                "requestSatelliteAccessConfigurationForCurrentLocation result : $result",
                            )
                            trySend(
                                if (Flags.supportCarrierIdsInGeofence()) {
                                    SatelliteCarrierSettingUtils
                                        .isSatelliteRegionSupportedForSpecificCarrier(
                                            result,
                                            carrierId,
                                        )
                                } else {
                                    SatelliteCarrierSettingUtils.isCarrierSatelliteRegionSupported(
                                        context,
                                        result.tagIds,
                                        carrierId,
                                    )
                                }
                            )
                        }
                    }

                satelliteManager.requestSatelliteAccessConfigurationForCurrentLocation(
                    Dispatchers.Default.asExecutor(),
                    callback,
                )

                awaitClose {}
            }
            .flowOn(Dispatchers.Default)
    }

    companion object {
        private const val TAG: String = "SatelliteRepository"

        private var isSessionStarted: Boolean? = null

        @VisibleForTesting
        fun setIsSessionStartedForTesting(isEnabled: Boolean) {
            this.isSessionStarted = isEnabled
        }

        fun isSatelliteOn(context: Context, timeoutMs: Long = 2000): Boolean {
            val repository = SatelliteRepository(context)
            val executor = Executors.newSingleThreadExecutor()
            val future = repository.requestIsSessionStarted(executor)
            return try {
                future.get(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (e: Exception) {
                Log.e(TAG, "Error to get satellite status : $e")
                future.cancel(true)
                false
            } finally {
                executor.shutdown()
            }
        }
    }
}
