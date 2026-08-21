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

package com.android.settings.network.telephony

import android.content.Context
import android.telephony.AccessNetworkConstants
import android.telephony.CarrierConfigManager
import android.telephony.CellIdentity
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.telephony.satellite.SatelliteManager
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class NetworkSelectRepository(private val context: Context, private val subId: Int) {
    private val telephonyManager =
        context.getSystemService(TelephonyManager::class.java)!!.createForSubscriptionId(subId)
    private val satelliteManager = context.getSystemService(SatelliteManager::class.java)
    private val carrierConfigManager = context.getSystemService(CarrierConfigManager::class.java)

    data class NetworkRegistrationAndForbiddenInfo(
        val networkList: List<NetworkRegistrationInfo>,
        val forbiddenPlmns: List<String>,
    )

    /** TODO: Move this to UI layer, when UI layer migrated to Kotlin. */
    open fun launchUpdateNetworkRegistrationInfo(
        lifecycleOwner: LifecycleOwner,
        action: (NetworkRegistrationAndForbiddenInfo) -> Unit,
    ) {
        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                withContext(Dispatchers.Default) { getNetworkRegistrationInfo() }?.let(action)
            }
        }
    }

    private sealed interface RegistrationChangeEvent {
        data class StateChanged(val serviceState: ServiceState) : RegistrationChangeEvent

        data class RegistrationFailed(val plmn: String, val causeCode: Int) :
            RegistrationChangeEvent
    }

    private fun registrationChangeFlow(): Flow<RegistrationChangeEvent> =
        context.telephonyCallbackFlow(subId) {
            object :
                TelephonyCallback(),
                TelephonyCallback.ServiceStateListener,
                TelephonyCallback.RegistrationFailedListener {
                override fun onServiceStateChanged(serviceState: ServiceState) {
                    trySend(RegistrationChangeEvent.StateChanged(serviceState))
                }

                override fun onRegistrationFailed(
                    cellIdentity: CellIdentity,
                    chosenPlmn: String,
                    domain: Int,
                    causeCode: Int,
                    additionalCauseCode: Int,
                ) {
                    trySend(RegistrationChangeEvent.RegistrationFailed(chosenPlmn, causeCode))
                }
            }
        }

    /**
     * Launches a coroutine to monitor and wait for a target PLMN registration change to complete.
     *
     * This monitor filters and tracks unsolicited platform ServiceState broadcasts and verifies
     * cellular camping outcomes exclusively on the WWAN transport type (cellular network).
     *
     * @param lifecycleOwner The [LifecycleOwner] to scope the coroutine.
     * @param expectedPlmn The PLMN of the network being selected.
     * @param action The action to be executed on the main thread once a terminal state is reached.
     *   The boolean parameter is true if the selection was successful, false otherwise.
     * @return A [Job] representing the launched coroutine. The caller is responsible for setting up
     *   a timeout that will eventually cancel this [Job] in case a terminal state is never reached.
     */
    open fun launchWaitForRegistrationChange(
        lifecycleOwner: LifecycleOwner,
        expectedPlmn: String,
        action: (Boolean) -> Unit,
    ): Job {
        return lifecycleOwner.lifecycleScope.launch(Dispatchers.Main.immediate) {
            try {
                registrationChangeFlow().first { event ->
                    when (event) {
                        is RegistrationChangeEvent.StateChanged -> {
                            val serviceState = event.serviceState
                            serviceState.isManualSelection &&
                                serviceState
                                    .getNetworkRegistrationInfoListForTransportType(
                                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                                    )
                                    .any { nri ->
                                        nri.isNetworkRegistered &&
                                            nri.registeredPlmn == expectedPlmn
                                    }
                        }
                        is RegistrationChangeEvent.RegistrationFailed -> {
                            if (
                                event.plmn == expectedPlmn &&
                                    FATAL_REGISTRATION_REJECT_CAUSES.contains(event.causeCode)
                            ) {
                                throw RegistrationFailedException()
                            }
                            false
                        }
                    }
                }
                action(true)
            } catch (e: RegistrationFailedException) {
                action(false)
            }
        }
    }

    private class RegistrationFailedException : Exception()

    open fun getNetworkRegistrationInfo(): NetworkRegistrationAndForbiddenInfo? {
        if (telephonyManager.dataState != TelephonyManager.DATA_CONNECTED) return null
        // Try to get the network registration states
        val serviceState = telephonyManager.serviceState ?: return null
        var networkList =
            serviceState.getNetworkRegistrationInfoListForTransportType(
                AccessNetworkConstants.TRANSPORT_TYPE_WWAN
            )
        if (networkList.isEmpty()) return null

        val satellitePlmn = getSatellitePlmns()
        // If connected network is Satellite, filter out
        if (satellitePlmn.isNotEmpty()) {
            val filteredNetworkList =
                networkList.filter {
                    val cellIdentity = it.cellIdentity
                    val plmn = cellIdentity?.plmn
                    plmn != null && !satellitePlmn.contains(plmn)
                }
            networkList = filteredNetworkList
        }
        // Due to the aggregation of cell between carriers, it's possible to get CellIdentity
        // containing forbidden PLMN.
        // Getting current network from ServiceState is no longer a good idea.
        // Add an additional rule to avoid from showing forbidden PLMN to the user.
        return NetworkRegistrationAndForbiddenInfo(networkList, getForbiddenPlmns())
    }

    /** Update forbidden PLMNs from the USIM App */
    private fun getForbiddenPlmns(): List<String> {
        return telephonyManager.forbiddenPlmns?.toList() ?: emptyList()
    }

    /** Update satellite PLMNs from the satellite framework. */
    private fun getSatellitePlmns(): List<String> {
        if (satelliteManager == null) {
            Log.d(TAG, "SatelliteManager is null")
            return emptyList()
        }

        if (carrierConfigManager == null) {
            Log.d(TAG, "carrierConfigManager is null")
            return emptyList()
        }

        val config =
            carrierConfigManager.getConfigForSubId(
                subId,
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
            )

        val shouldFilter =
            config.getBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
                true,
            )

        return if (shouldFilter) {
            satelliteManager.getAllSatellitePlmns()
        } else {
            emptyList()
        }
    }

    private companion object {
        private const val TAG = "NetworkSelectRepository"

        /**
         * A list of known permanent registration failure cause codes from 3GPP. See 3GPP TS 24.301
         * Annex A and TS 24.008 Annex G for EMM and MM cause codes. Note that this list may not be
         * exhaustive.
         */
        val FATAL_REGISTRATION_REJECT_CAUSES =
            setOf(
                2, // IMSI unknown in HSS / HLR
                3, // Illegal UE / MS
                6, // Illegal ME
                7, // EPS / GPRS services not allowed
                8, // EPS / GPRS & non-EPS / non-GPRS services not allowed
                11, // PLMN not allowed
                12, // Location Area not allowed
                13, // Roaming not allowed in this Location / Tracking Area
                14, // EPS / GPRS services not allowed in this PLMN
                15, // No suitable cells in Location / Tracking Area
            )
    }
}
