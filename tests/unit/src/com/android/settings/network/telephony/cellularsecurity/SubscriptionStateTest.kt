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

import android.telephony.SecurityAlgorithmUpdate
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_GSM
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_5G
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_LTE
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A50
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A51
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA1
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_IMS_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SIP_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UNKNOWN
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.network.telephony.cellularsecurity.SubscriptionState.Companion.NULL_CIPHER_STATE_ENCRYPTED
import com.android.settings.network.telephony.cellularsecurity.SubscriptionState.Companion.NULL_CIPHER_STATE_NOTIFY_ENCRYPTED
import com.android.settings.network.telephony.cellularsecurity.SubscriptionState.Companion.NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubscriptionStateTest {

    private lateinit var subscriptionState: SubscriptionState

    @Before
    fun setUp() {
        subscriptionState = SubscriptionState()
    }

    // =========================================================================
    // Initial State & Transition Tests
    // =========================================================================

    @Test
    fun update_initialSecureEvent_returnsEncrypted() {
        val update =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_AS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA1,
            )

        val result = subscriptionState.update(update)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_ENCRYPTED)
    }

    @Test
    fun update_initialNullCipherEvent_returnsNotifyNonEncrypted() {
        val update =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_AS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA0,
                integrity = SECURITY_ALGORITHM_UNKNOWN,
            )

        val result = subscriptionState.update(update)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED)
    }

    @Test
    fun update_transitionFromNullCipherToEncrypted_returnsNotifyEncrypted() {
        // Step 1: Set state to unencrypted (Null Cipher)
        val nullCipherUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA0,
                integrity = SECURITY_ALGORITHM_UNKNOWN,
            )
        subscriptionState.update(nullCipherUpdate)

        // Step 2: Update same event to secure cipher
        val secureUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA1,
            )
        val result = subscriptionState.update(secureUpdate)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_NOTIFY_ENCRYPTED)
    }

    @Test
    fun update_remainsEncrypted_returnsEncrypted() {
        val secureUpdate1 =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA1,
            )
        val secureUpdate2 =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_AS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA1,
            )

        subscriptionState.update(secureUpdate1)
        val result = subscriptionState.update(secureUpdate2)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_ENCRYPTED)
    }

    // =========================================================================
    // RAT Switch & State Reset Tests
    // =========================================================================

    @Test
    fun update_networkClassSwitch_clearsPreviousNullCipherState() {
        // 2G with Null Cipher
        val gsmUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_CS_SIGNALLING_GSM,
                encryption = SECURITY_ALGORITHM_A51,
                integrity = SECURITY_ALGORITHM_A51,
            )
        subscriptionState.update(gsmUpdate)

        // Switch to 4G with secure cipher -> clears prior 2G state
        val lteUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA1,
            )
        val result = subscriptionState.update(lteUpdate)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_ENCRYPTED)
    }

    @Test
    fun update_unknownNetworkClass_resetsStateAndReturnsEncrypted() {
        val lteNullUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA0,
                integrity = SECURITY_ALGORITHM_UNKNOWN,
            )
        subscriptionState.update(lteNullUpdate)

        val unknownEventUpdate =
            getSecurityAlgorithm(
                connectionEvent = -1,
                encryption = SECURITY_ALGORITHM_UNKNOWN,
                integrity = SECURITY_ALGORITHM_UNKNOWN,
            )
        val result = subscriptionState.update(unknownEventUpdate)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_ENCRYPTED)
    }

    // =========================================================================
    // Partial State Preservation Tests
    // =========================================================================

    @Test
    fun update_partialUpdatePreservesPreviousNullCipher() {
        val initUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA0,
                integrity = SECURITY_ALGORITHM_UNKNOWN,
            )
        subscriptionState.update(initUpdate)

        val partialUpdate =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_UNKNOWN,
                integrity = SECURITY_ALGORITHM_EEA1,
            )
        val result = subscriptionState.update(partialUpdate)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED)
    }

    @Test
    fun update_integrityNullCipher_triggersNotifyNonEncrypted() {
        val update =
            getSecurityAlgorithm(
                connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                encryption = SECURITY_ALGORITHM_EEA1,
                integrity = SECURITY_ALGORITHM_EEA0,
            )

        val result = subscriptionState.update(update)

        assertThat(result).isEqualTo(NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED)
    }

    // =========================================================================
    // Null Cipher Variant Matrix Tests
    // =========================================================================

    @Test
    fun update_allNullCipherAlgorithms_correctlyDetected() {
        val nullCipherAlgorithms =
            listOf(
                SECURITY_ALGORITHM_A50,
                SECURITY_ALGORITHM_GEA0,
                SECURITY_ALGORITHM_UEA0,
                SECURITY_ALGORITHM_EEA0,
                SECURITY_ALGORITHM_NEA0,
                SECURITY_ALGORITHM_IMS_NULL,
                SECURITY_ALGORITHM_SIP_NULL,
                SECURITY_ALGORITHM_SRTP_NULL,
            )

        for (algo in nullCipherAlgorithms) {
            val freshState = SubscriptionState()
            val update =
                getSecurityAlgorithm(
                    connectionEvent = CONNECTION_EVENT_NAS_SIGNALLING_5G,
                    encryption = algo,
                    integrity = SECURITY_ALGORITHM_UNKNOWN,
                )

            val result = freshState.update(update)

            assertWithMessage("Algorithm %s should be classified as null cipher", algo)
                .that(result)
                .isEqualTo(NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED)
        }
    }

    private fun getSecurityAlgorithm(
        connectionEvent: Int = 1,
        encryption: Int = 1,
        integrity: Int = 1,
    ): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(
            connectionEvent,
            encryption,
            integrity,
            false,
            System.currentTimeMillis(),
        )
    }
}
