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
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_5G
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_3G
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_GSM
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_5G
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_LTE
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_PS_SIGNALLING_3G
import android.telephony.SecurityAlgorithmUpdate.CONNECTION_EVENT_PS_SIGNALLING_GPRS
import android.telephony.SecurityAlgorithmUpdate.ConnectionEvent
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A50
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_IMS_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SIP_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_NULL
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA0
import android.telephony.SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UNKNOWN
import android.telephony.SecurityAlgorithmUpdate.SecurityAlgorithm
import androidx.annotation.IntDef

/** The state of network connections for a subscription. */
class SubscriptionState {
    @NetworkClass private var activeNetworkClass: Int = NETWORK_CLASS_UNKNOWN
    private val state = mutableMapOf<Int, ConnectionState>()

    @NullCipherState
    fun update(update: SecurityAlgorithmUpdate): Int {
        val fromNullCipherState = hasNullCipher()

        val networkClass = getNetworkClass(update.connectionEvent)
        if (networkClass != activeNetworkClass || networkClass == NETWORK_CLASS_UNKNOWN) {
            state.clear()
            activeNetworkClass = networkClass
        }

        val fromState = state.getOrDefault(update.connectionEvent, ConnectionState.UNKNOWN)
        val toState =
            ConnectionState(
                if (update.encryption == SECURITY_ALGORITHM_UNKNOWN) fromState.encryption
                else update.encryption,
                if (update.integrity == SECURITY_ALGORITHM_UNKNOWN) fromState.integrity
                else update.integrity,
            )
        state[update.connectionEvent] = toState

        return when {
            hasNullCipher() -> NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED
            !fromNullCipherState || activeNetworkClass == NETWORK_CLASS_UNKNOWN ->
                NULL_CIPHER_STATE_ENCRYPTED
            else -> NULL_CIPHER_STATE_NOTIFY_ENCRYPTED
        }
    }

    private fun hasNullCipher(): Boolean = state.values.any { it.hasNullCipher() }

    companion object {
        const val NULL_CIPHER_STATE_ENCRYPTED = 0
        const val NULL_CIPHER_STATE_NOTIFY_ENCRYPTED = 1
        const val NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED = 2

        private const val NETWORK_CLASS_UNKNOWN = 0
        private const val NETWORK_CLASS_2G = 2
        private const val NETWORK_CLASS_3G = 3
        private const val NETWORK_CLASS_4G = 4
        private const val NETWORK_CLASS_5G = 5

        @Retention(AnnotationRetention.SOURCE)
        @IntDef(
            NETWORK_CLASS_UNKNOWN,
            NETWORK_CLASS_2G,
            NETWORK_CLASS_3G,
            NETWORK_CLASS_4G,
            NETWORK_CLASS_5G,
        )
        private annotation class NetworkClass

        @Retention(AnnotationRetention.SOURCE)
        @IntDef(
            NULL_CIPHER_STATE_ENCRYPTED,
            NULL_CIPHER_STATE_NOTIFY_ENCRYPTED,
            NULL_CIPHER_STATE_NOTIFY_NON_ENCRYPTED,
        )
        annotation class NullCipherState

        @NetworkClass
        private fun getNetworkClass(@ConnectionEvent connectionEvent: Int): Int =
            when (connectionEvent) {
                CONNECTION_EVENT_CS_SIGNALLING_GSM,
                CONNECTION_EVENT_PS_SIGNALLING_GPRS -> NETWORK_CLASS_2G

                CONNECTION_EVENT_CS_SIGNALLING_3G,
                CONNECTION_EVENT_PS_SIGNALLING_3G -> NETWORK_CLASS_3G

                CONNECTION_EVENT_NAS_SIGNALLING_LTE,
                CONNECTION_EVENT_AS_SIGNALLING_LTE -> NETWORK_CLASS_4G

                CONNECTION_EVENT_NAS_SIGNALLING_5G,
                CONNECTION_EVENT_AS_SIGNALLING_5G -> NETWORK_CLASS_5G

                else -> NETWORK_CLASS_UNKNOWN
            }
    }

    /** The state of security algorithms for a network connection. */
    private data class ConnectionState(
        @SecurityAlgorithm val encryption: Int,
        @SecurityAlgorithm val integrity: Int,
    ) {
        fun hasNullCipher(): Boolean = isNullCipher(encryption) || isNullCipher(integrity)

        /**
         * Determines whether an algorithm does not attempt to implement any encryption and is
         * therefore considered a null cipher.
         *
         * <p>Only the algorithms known to be null ciphers are classified as such. Explicitly
         * unknown algorithms, or algorithms that are unknown by means of values added to newer
         * HALs, are assumed not to be null ciphers.
         */
        private fun isNullCipher(@SecurityAlgorithm algorithm: Int): Boolean =
            when (algorithm) {
                SECURITY_ALGORITHM_A50,
                SECURITY_ALGORITHM_GEA0,
                SECURITY_ALGORITHM_UEA0,
                SECURITY_ALGORITHM_EEA0,
                SECURITY_ALGORITHM_NEA0,
                SECURITY_ALGORITHM_IMS_NULL,
                SECURITY_ALGORITHM_SIP_NULL,
                SECURITY_ALGORITHM_SRTP_NULL -> true
                else -> false
            }

        companion object {
            val UNKNOWN =
                ConnectionState(
                    encryption = SECURITY_ALGORITHM_UNKNOWN,
                    integrity = SECURITY_ALGORITHM_UNKNOWN,
                )
        }
    }
}
