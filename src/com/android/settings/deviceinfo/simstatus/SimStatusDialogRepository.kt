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

package com.android.settings.deviceinfo.simstatus

import android.content.Context
import android.telephony.CarrierConfigManager
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.settings.network.telephony.CarrierConfigRepository
import com.android.settings.network.telephony.SimSlotRepository
import com.android.settings.network.telephony.displayInfoFlow
import com.android.settings.network.telephony.ims.ImsMmTelRepository
import com.android.settings.network.telephony.ims.ImsMmTelRepositoryImpl
import com.android.settings.network.telephony.serviceStateFlow
import com.android.settings.network.telephony.telephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
// LINT.IfChange
/**
 * Repository for SIM status dialog information.
 *
 * This class is open to allow for inheritance in unit tests.
 */
open class SimStatusDialogRepository
@JvmOverloads
constructor(
    private val context: Context,
    private val simSlotRepository: SimSlotRepository = SimSlotRepository(context),
    private val signalStrengthRepository: SignalStrengthRepository =
        SignalStrengthRepository(context),
    private val imsMmTelRepositoryFactory: (subId: Int) -> ImsMmTelRepository = { subId ->
        ImsMmTelRepositoryImpl(context, subId)
    },
    private val serviceStateFlowFactory: (subId: Int) -> Flow<ServiceState> = { subId ->
        context.serviceStateFlow(subId)
    },
    private val displayInfoFlowFactory: (subId: Int) -> Flow<TelephonyDisplayInfo> = { subId ->
        context.displayInfoFlow(subId)
    },
) {
    private val carrierConfigRepository = CarrierConfigRepository(context)

    data class SimStatusDialogInfo(
        val signalStrength: String? = null,
        val signalStrengthDbm: Int? = null,
        val signalStrengthAsu: Int? = null,
        val imsRegistered: Boolean? = null,
        val serviceState: SimServiceState = SimServiceState.UNKNOWN,
        val voiceNetworkType: SimNetworkType = SimNetworkType.UNKNOWN,
        val dataNetworkType: SimNetworkType = SimNetworkType.UNKNOWN,
        val isRoaming: Boolean = false,
        val iccid: String? = null,
    )

    private data class SimStatusDialogVisibility(
        val signalStrengthShowUp: Boolean,
        val imsRegisteredShowUp: Boolean,
        val iccidShowUp: Boolean,
    )

    /**
     * Returns the current snapshot of SIM status dialog information for the given slot index.
     *
     * This function is open to allow for mocking in unit tests.
     */
    open fun getSimStatusDialogInfo(simSlotIndex: Int): SimStatusDialogInfo {
        val subManager = context.getSystemService(SubscriptionManager::class.java)
        val subInfo = subManager?.getActiveSubscriptionInfoForSimSlotIndex(simSlotIndex)
        val subId = subInfo?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            return SimStatusDialogInfo()
        }
        val visibility = getVisibility(subId)
        val tm = context.telephonyManager(subId)
        val serviceState = tm.serviceState
        val signalStrength = tm.signalStrength
        val dbm = signalStrength?.cellSignalStrengths?.firstOrNull()?.dbm ?: signalStrength?.dbm
        val asu =
            signalStrength?.cellSignalStrengths?.firstOrNull()?.asuLevel ?: signalStrength?.asuLevel
        return SimStatusDialogInfo(
            signalStrength = if (visibility.signalStrengthShowUp) dbm?.let { "$it dBm" } else "0",
            signalStrengthDbm = if (visibility.signalStrengthShowUp) dbm else null,
            signalStrengthAsu = if (visibility.signalStrengthShowUp) asu else null,
            imsRegistered = if (visibility.imsRegisteredShowUp) tm.isImsRegistered(subId) else null,
            serviceState = SimServiceState.fromServiceState(serviceState),
            isRoaming = serviceState?.roaming ?: false,
            dataNetworkType = getDataNetworkType(subId, null),
            voiceNetworkType = getVoiceNetworkType(subId),
            iccid = if (visibility.iccidShowUp) getIccid(subId) else null,
        )
    }

    /**
     * Collects the SIM status dialog information.
     *
     * This function is open to allow for mocking in unit tests.
     */
    open fun collectSimStatusDialogInfo(
        lifecycleOwner: LifecycleOwner,
        simSlotIndex: Int,
        action: (info: SimStatusDialogInfo) -> Unit,
    ) {
        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                simStatusDialogInfoBySlotFlow(simSlotIndex).collect(action)
            }
        }
    }

    /**
     * Returns a flow of SIM status dialog information for the given slot index.
     *
     * This function is open to allow for mocking in unit tests.
     */
    open fun simStatusDialogInfoBySlotFlow(simSlotIndex: Int): Flow<SimStatusDialogInfo> =
        simSlotRepository
            .subIdInSimSlotFlow(simSlotIndex)
            .flatMapLatest { subId ->
                if (SubscriptionManager.isValidSubscriptionId(subId)) {
                    simStatusDialogInfoFlow(subId)
                } else {
                    flowOf(SimStatusDialogInfo())
                }
            }
            .conflate()
            .flowOn(Dispatchers.Default)

    private fun simStatusDialogInfoFlow(subId: Int): Flow<SimStatusDialogInfo> =
        showUpFlow(subId).flatMapLatest { visibility ->
            combine(
                if (visibility.signalStrengthShowUp) {
                    signalStrengthRepository.signalStrengthDisplayFlow(subId)
                } else flowOf(Triple("0", null, null)),
                if (visibility.imsRegisteredShowUp) {
                    imsMmTelRepositoryFactory(subId).imsRegisteredFlow()
                } else flowOf(null),
                serviceStateFlowFactory(subId),
                displayInfoFlowFactory(subId),
            ) { signalStrengthData, imsRegistered, serviceState, displayInfo ->
                SimStatusDialogInfo(
                    signalStrength = signalStrengthData.first,
                    signalStrengthDbm = signalStrengthData.second,
                    signalStrengthAsu = signalStrengthData.third,
                    imsRegistered = imsRegistered,
                    serviceState = SimServiceState.fromServiceState(serviceState),
                    isRoaming = serviceState.roaming,
                    dataNetworkType = getDataNetworkType(subId, displayInfo),
                    voiceNetworkType = getVoiceNetworkType(subId),
                    iccid = if (visibility.iccidShowUp) getIccid(subId) else null,
                )
            }
        }

    private fun getVisibility(subId: Int): SimStatusDialogVisibility =
        carrierConfigRepository.transformConfig(subId) {
            SimStatusDialogVisibility(
                signalStrengthShowUp =
                    getBoolean(CarrierConfigManager.KEY_SHOW_SIGNAL_STRENGTH_IN_SIM_STATUS_BOOL),
                imsRegisteredShowUp =
                    getBoolean(CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL),
                iccidShowUp = getBoolean(CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL),
            )
        }
            ?: SimStatusDialogVisibility(
                signalStrengthShowUp = false,
                imsRegisteredShowUp = false,
                iccidShowUp = false,
            )

    private fun showUpFlow(subId: Int) = flowOf(getVisibility(subId))

    private fun getDataNetworkType(subId: Int, displayInfo: TelephonyDisplayInfo?): SimNetworkType {
        val tm = context.telephonyManager(subId)
        val actualDataNetworkType = tm.dataNetworkType
        val overrideNetworkType =
            displayInfo?.overrideNetworkType ?: TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE

        val isOverrideNwTypeNrAdvancedOrNsa =
            overrideNetworkType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED ||
                overrideNetworkType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
        if (
            actualDataNetworkType == TelephonyManager.NETWORK_TYPE_LTE &&
                isOverrideNwTypeNrAdvancedOrNsa
        ) {
            return SimNetworkType.NR_NSA
        }
        if (
            actualDataNetworkType == TelephonyManager.NETWORK_TYPE_LTE && shouldShow4GForLTE(subId)
        ) {
            return SimNetworkType.LTE_4G
        }
        return SimNetworkType.fromInt(actualDataNetworkType)
    }

    private fun getVoiceNetworkType(subId: Int): SimNetworkType {
        val tm = context.telephonyManager(subId)
        val actualVoiceNetworkType = tm.voiceNetworkType
        if (
            actualVoiceNetworkType == TelephonyManager.NETWORK_TYPE_LTE && shouldShow4GForLTE(subId)
        ) {
            return SimNetworkType.LTE_4G
        }
        return SimNetworkType.fromInt(actualVoiceNetworkType)
    }

    private fun shouldShow4GForLTE(subId: Int): Boolean {
        return carrierConfigRepository.transformConfig(subId) {
            getBoolean(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL)
        } ?: false
    }

    private fun getIccid(subId: Int): String? = context.telephonyManager(subId).simSerialNumber
}
// LINT.ThenChange(SimStatusDialogController.java)
