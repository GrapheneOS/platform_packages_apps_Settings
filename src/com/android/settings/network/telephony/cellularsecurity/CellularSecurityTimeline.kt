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
package com.android.settings.network.telephony.cellularsecurity

import android.annotation.DrawableRes
import android.content.Context
import android.os.Parcelable
import android.telephony.CellularIdentifierDisclosure
import android.telephony.NetworkSecurityEvent
import android.telephony.NetworkSecurityEvent.AlertCategory
import android.telephony.NetworkSecurityEvent.AlertStatus
import android.telephony.SecurityAlgorithmUpdate
import com.android.settings.R

/**
 * A UI wrapper/data-holder class that processes underlying cellular security telemetry data and
 * transforms it into readable strings and icons for the View timeline.
 *
 * This class dynamically processes one of three specific types of [Parcelable] security payloads:
 * - [CellularIdentifierDisclosure] - Handles events where hardware identifiers (IMSI, IMEI, etc.)
 *   are requested.
 * - [SecurityAlgorithmUpdate] - Tracks ciphering/encryption state updates (e.g., transitions to
 *   unencrypted networks).
 * - [NetworkSecurityEvent] - Tracks advanced cellular attacks or anomalies (e.g., cell jamming, 2G
 *   downgrades, tracking).
 *
 * **Note for UX/UI:** Use this class to directly populate timeline list items. Use
 * [getCellularInfo] for the primary display message and [icon] for the status graphic.
 *
 * @property subscriptionId The active SIM/Subscription ID associated with the security event.
 * @property securityInfo The underlying telemetry data. Must be an instance of
 *   [CellularIdentifierDisclosure], [SecurityAlgorithmUpdate], or [NetworkSecurityEvent].
 */
class CellularSecurityTimeline(val subscriptionId: Int, private val securityInfo: Parcelable) {

    /** Returns the event timestamp in milliseconds. */
    val timestampMillis: Long
        get() =
            when (val info = securityInfo) {
                is CellularIdentifierDisclosure -> info.timestampMillis
                is SecurityAlgorithmUpdate -> info.timestampMillis
                is NetworkSecurityEvent -> info.timestampMillis
                else -> 0L
            }

    /** Gets the drawable resource ID associated with this security event. */
    @get:DrawableRes
    val icon: Int
        get() =
            when (val info = securityInfo) {
                is CellularIdentifierDisclosure -> {
                    if (isCellularIdentifierSuspicious(info)) {
                        R.drawable.ic_cellular_identifier_suspicious
                    } else {
                        R.drawable.ic_cellular_identifier_disclosure
                    }
                }

                is SecurityAlgorithmUpdate -> {
                    if (isSecurityAlgorithmEncrypted(info)) {
                        R.drawable.ic_encrypted_network
                    } else {
                        R.drawable.ic_unencrypted_network
                    }
                }

                is NetworkSecurityEvent -> getNetworkSecurityEventIcon(info)
                else -> R.drawable.ic_cellular_identifier_disclosure
            }

    private fun getNetworkSecurityEventIcon(event: NetworkSecurityEvent): Int {
        return when (event.alertCategory) {
            NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE,
            NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_2G,
            NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_3G,
            NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_4G -> R.drawable.ic_network_security
            NetworkSecurityEvent.ALERT_CATEGORY_IMPRISONMENT ->
                R.drawable.ic_cell_tower_lock_security
            NetworkSecurityEvent.ALERT_CATEGORY_DOS_NETWORK -> R.drawable.ic_cellular_block_security
            NetworkSecurityEvent.ALERT_CATEGORY_ATTRACTIVE_CELL ->
                R.drawable.ic_suspicious_cell_tower
            NetworkSecurityEvent.ALERT_CATEGORY_JAMMING ->
                R.drawable.ic_network_interference_security
            NetworkSecurityEvent.ALERT_CATEGORY_LOCATION_TRACKING -> R.drawable.ic_location_security
            NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_SMS -> R.drawable.ic_unverified_sms_security
            NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_EMERGENCY_MSG ->
                R.drawable.ic_unverified_emergency_security
            else -> R.drawable.ic_network_security
        }
    }

    /** Returns the formatted cellular security description string. */
    fun getCellularInfo(context: Context): String {
        return when (val info = securityInfo) {
            is CellularIdentifierDisclosure -> {
                getCellularIdentifierMsg(info, context)
            }
            is SecurityAlgorithmUpdate -> {
                if (isSecurityAlgorithmEncrypted(info)) {
                    getResString(R.string.cellular_security_encrypted_network, context)
                } else {
                    getResString(R.string.cellular_security_unencrypted_network, context)
                }
            }
            is NetworkSecurityEvent -> {
                getNetworkSecurityMsg(info.alertCategory, info.alertStatus, context)
            }
            else -> ""
        }
    }

    private fun getNetworkSecurityMsg(
        @AlertCategory alertCategory: Int,
        @AlertStatus alertStatus: Int,
        context: Context,
    ): String {
        val alertCategoryResId =
            when (alertCategory) {
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE ->
                    R.string.network_security_alert_downgrade
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_2G ->
                    R.string.network_security_alert_downgrade_2g
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_3G ->
                    R.string.network_security_alert_downgrade_3g
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_4G ->
                    R.string.network_security_alert_downgrade_4g
                NetworkSecurityEvent.ALERT_CATEGORY_IMPRISONMENT ->
                    R.string.network_security_alert_imprisonment
                NetworkSecurityEvent.ALERT_CATEGORY_DOS_NETWORK ->
                    R.string.network_security_alert_dos_attack
                NetworkSecurityEvent.ALERT_CATEGORY_ATTRACTIVE_CELL ->
                    R.string.network_security_alert_attractive_cell
                NetworkSecurityEvent.ALERT_CATEGORY_JAMMING ->
                    R.string.network_security_alert_jamming
                NetworkSecurityEvent.ALERT_CATEGORY_LOCATION_TRACKING ->
                    R.string.network_security_alert_location_tracking
                NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_SMS ->
                    R.string.network_security_alert_unauthenticated_sms
                NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_EMERGENCY_MSG ->
                    R.string.network_security_alert_unauthenticated_emergency_msg
                else -> 0
            }

        val alertStatusResId =
            when (alertStatus) {
                NetworkSecurityEvent.ALERT_STATUS_NOT_DETECTED ->
                    R.string.network_security_alert_not_detected
                NetworkSecurityEvent.ALERT_STATUS_DETECTED ->
                    R.string.network_security_alert_detected
                NetworkSecurityEvent.ALERT_STATUS_MITIGATED_CELL_BARRED ->
                    R.string.network_security_alert_detected_blocked
                NetworkSecurityEvent.ALERT_STATUS_MITIGATED_CELL_DEPRIORITIZED ->
                    R.string.network_security_alert_mitigated_cell_deprioritized
                NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED ->
                    R.string.network_security_alert_mitigated_unspecified
                else -> 0
            }

        val categoryText = getResString(alertCategoryResId, context)
        val statusText = getResString(alertStatusResId, context)

        return context.resources.getString(
            R.string.network_security_alert_format,
            categoryText,
            statusText,
        )
    }

    private fun getCellularIdentifierMsg(
        identifier: CellularIdentifierDisclosure,
        context: Context,
    ): String {
        val isSuspicious = isCellularIdentifierSuspicious(identifier)

        val stringResId =
            when (identifier.cellularIdentifier) {
                CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_UNKNOWN ->
                    if (isSuspicious) {
                        R.string.cellular_identifier_suspicious_unknown_recording
                    } else {
                        R.string.cellular_identifier_unknown_recorded
                    }

                CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMSI ->
                    if (isSuspicious) {
                        R.string.cellular_identifier_suspicious_imsi_recording
                    } else {
                        R.string.cellular_identifier_imsi_recorded
                    }

                CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMEI ->
                    if (isSuspicious) {
                        R.string.cellular_identifier_suspicious_imei_recording
                    } else {
                        R.string.cellular_identifier_imei_recorded
                    }

                CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_SUCI ->
                    if (isSuspicious) {
                        R.string.cellular_identifier_suspicious_suci_recording
                    } else {
                        R.string.cellular_identifier_suci_recorded
                    }

                else -> 0
            }
        return getResString(stringResId, context)
    }

    private fun isSecurityAlgorithmEncrypted(update: SecurityAlgorithmUpdate): Boolean {
        return update.securityLevel != SecurityAlgorithmUpdate.SECURITY_LEVEL_INSECURE
    }

    private fun isCellularIdentifierSuspicious(disclosure: CellularIdentifierDisclosure): Boolean {
        return disclosure.nasProtocolMessage ==
            CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE
    }

    private fun getResString(stringResId: Int, context: Context): String {
        if (stringResId == 0) {
            return ""
        }
        return context.resources.getString(stringResId)
    }
}
