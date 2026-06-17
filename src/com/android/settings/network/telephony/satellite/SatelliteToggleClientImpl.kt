/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.network.telephony.satellite

import android.content.Context
import android.os.OutcomeReceiver
import android.telephony.satellite.EnableRequestAttributes
import android.telephony.satellite.EnableResponse
import android.telephony.satellite.SatelliteManager
import android.util.Log
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

open class SatelliteToggleClientImpl(private val context: Context, private val subId: Int) :
    SatelliteToggleClient {
    private val appContext = context.applicationContext
    private val satelliteManager = appContext.getSystemService(SatelliteManager::class.java)

    override suspend open fun requestIsEnabled(connectType: Int): Boolean? =
        suspendCancellableCoroutine { continuation ->
            if (satelliteManager == null) {
                Log.e(TAG, "SatelliteManager is null")
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            satelliteManager.requestIsEnabled(
                subId,
                connectType,
                appContext.mainExecutor,
                object : OutcomeReceiver<EnableResponse, SatelliteManager.SatelliteException> {
                    override fun onResult(result: EnableResponse) {
                        if (continuation.isActive) {
                            continuation.resume(result.isEnabled())
                        }
                    }

                    override fun onError(error: SatelliteManager.SatelliteException) {
                        Log.e(TAG, "Request isEnabled failed", error)
                        if (continuation.isActive) {
                            continuation.resume(null)
                        }
                    }
                },
            )
        }

    override suspend open fun requestEnabled(isEnabled: Boolean, connectType: Int): Boolean =
        suspendCancellableCoroutine { continuation ->
            if (satelliteManager == null) {
                Log.e(TAG, "SatelliteManager is null")
                continuation.resume(false)
                return@suspendCancellableCoroutine
            }

            val requestAttributes = try {
                createEnableRequestAttributes(isEnabled, connectType)
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Failed to build EnableRequestAttributes", e)
                continuation.resume(false)
                return@suspendCancellableCoroutine
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "Failed to build EnableRequestAttributes", e)
                continuation.resume(false)
                return@suspendCancellableCoroutine
            }

            satelliteManager.requestEnabled(subId, requestAttributes, appContext.mainExecutor) {
                result ->
                if (continuation.isActive) {
                    continuation.resume(result == SatelliteManager.SATELLITE_RESULT_SUCCESS)
                    if (result != SatelliteManager.SATELLITE_RESULT_SUCCESS) {
                        Log.e(TAG, "Request enabled failed with result: $result")
                    }
                }
            }
        }

    open fun createEnableRequestAttributes(
        isEnabled: Boolean,
        connectType: Int
    ): EnableRequestAttributes {
        return EnableRequestAttributes.Builder(isEnabled)
            .setSatelliteEnablementRequestReason(
                SatelliteManager.SATELLITE_ENABLEMENT_REQUEST_REASON_USER
            )
            .setConnectType(connectType)
            .build()
    }

    companion object {
        private const val TAG = "SatelliteToggleClient"
    }
}
