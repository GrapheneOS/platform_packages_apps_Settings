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

import android.content.Context
import android.os.Looper
import android.telephony.CellularIdentifierDisclosure
import android.telephony.NetworkSecurityEvent
import android.telephony.SecurityAlgorithmUpdate
import android.telephony.ServiceState
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CellularSecurityTimelineTest {

    private val timestamp = System.currentTimeMillis()

    @Spy private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        if (Looper.myLooper() == null) {
            Looper.prepare()
        }
        MockitoAnnotations.initMocks(this)
    }

    @Test
    fun testCellularSecurityTimeline_CellularIdentifierDisclosure() {
        // Validating CellularIdentifierDisclosure object with IMSI identifier.
        val identifierImsiTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMSI),
            )

        assertEquals(SUB_ID, identifierImsiTimeline.subscriptionId)
        assertEquals(timestamp, identifierImsiTimeline.timestampMillis)
        assertEquals(
            identifierImsiTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_imsi_recorded),
        )

        // Validating CellularIdentifierDisclosure object with unknown identifier.
        val identifierUnknownTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_UNKNOWN),
            )

        assertEquals(
            identifierUnknownTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_unknown_recorded),
        )

        // Validating CellularIdentifierDisclosure object with IMEI identifier.
        val identifierImeiTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMEI),
            )

        assertEquals(
            identifierImeiTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_imei_recorded),
        )

        // Validating CellularIdentifierDisclosure object with SUCI identifier.
        val identifierSuciTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_SUCI),
            )

        assertEquals(
            identifierSuciTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_suci_recorded),
        )
    }

    @Test
    fun testCellularSecurityTimeline_CellularIdentifierDisclosureSuspicious() {
        // Validating CellularIdentifierDisclosure object with IMSI identifier.
        val identifierImsiTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(
                    CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMSI,
                    CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE,
                ),
            )

        assertEquals(SUB_ID, identifierImsiTimeline.subscriptionId)
        assertEquals(timestamp, identifierImsiTimeline.timestampMillis)
        assertEquals(
            identifierImsiTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_suspicious_imsi_recording),
        )

        // Validating CellularIdentifierDisclosure object with unknown identifier.
        val identifierUnknownTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(
                    CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_UNKNOWN,
                    CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE,
                ),
            )

        assertEquals(
            identifierUnknownTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_suspicious_unknown_recording),
        )

        // Validating CellularIdentifierDisclosure object with IMEI identifier.
        val identifierImeiTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(
                    CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMEI,
                    CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE,
                ),
            )

        assertEquals(
            identifierImeiTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_suspicious_imei_recording),
        )

        // Validating CellularIdentifierDisclosure object with SUCI identifier.
        val identifierSuciTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(
                    CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_SUCI,
                    CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE,
                ),
            )

        assertEquals(
            identifierSuciTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_identifier_suspicious_suci_recording),
        )
    }

    @Test
    fun testCellularSecurityTimeline_SecurityAlgorithmUpdate() {
        // Validating SecurityAlgorithmUpdate object with security encrypted.
        val securityEncryptedTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getSecurityAlgorithm(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_RTP),
            )

        assertEquals(SUB_ID, securityEncryptedTimeline.subscriptionId)
        assertEquals(timestamp, securityEncryptedTimeline.timestampMillis)
        assertEquals(
            securityEncryptedTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_security_encrypted_network),
        )

        // Validating SecurityAlgorithmUpdate object with security unencrypted.
        val securityUnencryptedTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getSecurityAlgorithm(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A50),
            )

        assertEquals(
            securityUnencryptedTimeline.getCellularInfo(context),
            context.resources.getString(R.string.cellular_security_unencrypted_network),
        )
    }

    @Test
    fun testCellularSecurityTimeline_NetworkSecurityEvent() {
        // Validating NetworkSecurityEvent object with alert category downgrade and alert status not
        // detected.
        var networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE,
                    NetworkSecurityEvent.ALERT_STATUS_NOT_DETECTED,
                ),
            )

        assertEquals(SUB_ID, networkSecurityTimeline.subscriptionId)
        assertEquals(timestamp, networkSecurityTimeline.timestampMillis)
        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_downgrade)
                } ${context.resources.getString(R.string.network_security_alert_not_detected)}",
        )

        // Validating NetworkSecurityEvent object with alert category downgrade 2G and alert status
        // detected.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_2G,
                    NetworkSecurityEvent.ALERT_STATUS_DETECTED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_downgrade_2g)
                } ${context.resources.getString(R.string.network_security_alert_detected)}",
        )

        // Validating NetworkSecurityEvent object with alert category downgrade 3G and alert status
        // mitigated cell barred.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_3G,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_CELL_BARRED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_downgrade_3g)
                } ${context.resources.getString(R.string.network_security_alert_detected_blocked)}",
        )

        // Validating NetworkSecurityEvent object with alert category downgrade 4G and alert status
        // mitigated cell deprioritized.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_4G,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_CELL_DEPRIORITIZED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_downgrade_4g)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_cell_deprioritized)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category imprisonment and alert status
        // mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_IMPRISONMENT,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_imprisonment)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category dos network and alert status
        // mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_DOS_NETWORK,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_dos_attack)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category attractive cell and alert
        // status mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_ATTRACTIVE_CELL,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_attractive_cell)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category jamming and alert status
        // mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_JAMMING,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_jamming)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category location tracking and alert
        // status mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_LOCATION_TRACKING,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_location_tracking)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category unauth sms and alert status
        // mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_SMS,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(R.string.network_security_alert_unauthenticated_sms)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )

        // Validating NetworkSecurityEvent object with alert category unauth emergency msg and alert
        // status mitigated unspecified.
        networkSecurityTimeline =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(
                    NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_EMERGENCY_MSG,
                    NetworkSecurityEvent.ALERT_STATUS_MITIGATED_UNSPECIFIED,
                ),
            )

        assertEquals(
            networkSecurityTimeline.getCellularInfo(context),
            "${
                    context.resources.getString(
                            R.string.network_security_alert_unauthenticated_emergency_msg)
                } ${
                    context.resources.getString(
                            R.string.network_security_alert_mitigated_unspecified)
                }",
        )
    }

    @Test
    fun icon_cellularIdentifierDisclosure_whenSuspicious_returnsSuspiciousDrawable() {

        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(
                    CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMSI,
                    CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_THREAT_IDENTIFIER_TRUE,
                ),
            )

        val drawableRes = event.icon

        assertEquals(R.drawable.ic_cellular_identifier_suspicious, drawableRes)
    }

    @Test
    fun icon_cellularIdentifierDisclosure_whenNotSuspicious_returnsDisclosureDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_IMSI),
            )

        val drawableRes = event.icon

        assertEquals(R.drawable.ic_cellular_identifier_disclosure, drawableRes)
    }

    @Test
    fun icon_securityAlgorithmUpdate_whenEncrypted_returnsEncryptedDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getSecurityAlgorithm(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_RTP),
            )

        val drawableRes = event.icon

        assertEquals(R.drawable.ic_encrypted_network, drawableRes)
    }

    @Test
    fun icon_securityAlgorithmUpdate_whenNotEncrypted_returnsUnencryptedDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getSecurityAlgorithm(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A50),
            )

        val drawableRes = event.icon

        assertEquals(R.drawable.ic_unencrypted_network, drawableRes)
    }

    @Test
    fun icon_networkSecurityEvent_downgradeCategories_returnsNetworkSecurityDrawable() {
        val downgradeCategories =
            listOf(
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE,
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_2G,
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_3G,
                NetworkSecurityEvent.ALERT_CATEGORY_DOWNGRADE_4G,
            )

        for (alertCategory in downgradeCategories) {
            val event = CellularSecurityTimeline(SUB_ID, getNetworkSecurity(alertCategory))
            val drawableRes = event.icon

            assertEquals(
                "Failed for alert category: $alertCategory",
                R.drawable.ic_network_security,
                drawableRes,
            )
        }
    }

    @Test
    fun icon_networkSecurityEvent_imprisonment_returnsCellTowerLockDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_IMPRISONMENT),
            )

        assertEquals(R.drawable.ic_cell_tower_lock_security, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_dosNetwork_returnsCellularBlockDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_DOS_NETWORK),
            )

        assertEquals(R.drawable.ic_cellular_block_security, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_attractiveCell_returnsSuspiciousCellTowerDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_ATTRACTIVE_CELL),
            )

        assertEquals(R.drawable.ic_suspicious_cell_tower, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_jamming_returnsNetworkInterferenceDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_JAMMING),
            )

        assertEquals(R.drawable.ic_network_interference_security, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_locationTracking_returnsLocationSecurityDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_LOCATION_TRACKING),
            )

        assertEquals(R.drawable.ic_location_security, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_unauthSms_returnsUnverifiedSmsDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_SMS),
            )

        assertEquals(R.drawable.ic_unverified_sms_security, event.icon)
    }

    @Test
    fun icon_networkSecurityEvent_unauthEmergencyMsg_returnsUnverifiedEmergencyDrawable() {
        val event =
            CellularSecurityTimeline(
                SUB_ID,
                getNetworkSecurity(NetworkSecurityEvent.ALERT_CATEGORY_UNAUTH_EMERGENCY_MSG),
            )

        assertEquals(R.drawable.ic_unverified_emergency_security, event.icon)
    }

    private fun getIdentifier(
        cellularIdentifier: Int,
        protocolMessage: Int = CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_ATTACH_REQUEST,
    ): CellularIdentifierDisclosure {
        return CellularIdentifierDisclosure(
            protocolMessage,
            cellularIdentifier,
            "001001",
            false,
            timestamp,
        )
    }

    private fun getSecurityAlgorithm(encryption: Int): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(
            SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_GSM,
            encryption,
            SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA1,
            false,
            timestamp,
        )
    }

    private fun getNetworkSecurity(
        alertCategory: Int,
        alertStatus: Int = NetworkSecurityEvent.ALERT_STATUS_NOT_DETECTED,
    ): NetworkSecurityEvent {
        return NetworkSecurityEvent(
            alertCategory,
            alertStatus,
            intArrayOf(NetworkSecurityEvent.REASON_CODE_DOWNGRADE_FORCED_HANDOVER),
            123L,
            456,
            789,
            "101112",
            ServiceState.RIL_RADIO_TECHNOLOGY_LTE,
            false,
            timestamp,
        )
    }

    companion object {
        private const val SUB_ID = 1
    }
}
