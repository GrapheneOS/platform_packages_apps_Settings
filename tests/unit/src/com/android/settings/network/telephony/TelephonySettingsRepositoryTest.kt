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

package com.android.settings.network.telephony

import android.content.Context
import android.os.PersistableBundle
import android.telecom.TelecomManager
import android.telephony.CarrierConfigManager
import android.telephony.RadioAccessFamily
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class TelephonySettingsRepositoryTest {

    private val context = mock<Context>()
    private val mockTelephonyManager = mock<TelephonyManager>()
    private val mockTelephonyManagerForSub = mock<TelephonyManager>()
    private val mockCarrierConfigManager = mock<CarrierConfigManager>()
    private val mockTelecomManager = mock<TelecomManager>()
    private val mockSubscriptionManager = mock<SubscriptionManager>()

    private lateinit var repository: TelephonySettingsRepository

    @Before
    fun setUp() {
        context.stub {
            on { getSystemService(TelephonyManager::class.java) } doReturn mockTelephonyManager
            on { getSystemService(CarrierConfigManager::class.java) } doReturn
                mockCarrierConfigManager
            on { getSystemService(TelecomManager::class.java) } doReturn mockTelecomManager
            on { getSystemService(SubscriptionManager::class.java) } doReturn
                mockSubscriptionManager
        }
        mockTelephonyManager.stub {
            on { createForSubscriptionId(SUB_ID) } doReturn mockTelephonyManagerForSub
        }

        repository = TelephonySettingsRepository(context)
    }

    // --- 2G Network Protection Tests ---

    @Test
    fun is2gProtectionEnabled_2gBitmaskDisabled_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G
                )
            } doReturn 0L
        }

        assertThat(repository.is2gProtectionEnabled(SUB_ID)).isTrue()
    }

    @Test
    fun is2gProtectionEnabled_2gBitmaskAllowed_returnsFalse() {
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G
                )
            } doReturn TelephonyManager.NETWORK_CLASS_BITMASK_2G
        }

        assertThat(repository.is2gProtectionEnabled(SUB_ID)).isFalse()
    }

    @Test
    fun set2gProtectionEnabled_enable_removes2gBitmask() {
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G
                )
            } doReturn
                (TelephonyManager.NETWORK_CLASS_BITMASK_2G or
                    TelephonyManager.NETWORK_CLASS_BITMASK_4G)
        }

        repository.set2gProtectionEnabled(SUB_ID, true)

        verify(mockTelephonyManagerForSub)
            .setAllowedNetworkTypesForReason(
                TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G,
                TelephonyManager.NETWORK_CLASS_BITMASK_4G,
            )
    }

    @Test
    fun set2gProtectionEnabled_disable_adds2gBitmask() {
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G
                )
            } doReturn TelephonyManager.NETWORK_CLASS_BITMASK_4G
        }

        repository.set2gProtectionEnabled(SUB_ID, false)

        verify(mockTelephonyManagerForSub)
            .setAllowedNetworkTypesForReason(
                TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G,
                TelephonyManager.NETWORK_CLASS_BITMASK_4G or
                    TelephonyManager.NETWORK_CLASS_BITMASK_2G,
            )
    }

    @Test
    fun is2gSupportedOnDevice_supported_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { supportedRadioAccessFamily } doReturn TelephonyManager.NETWORK_CLASS_BITMASK_2G
            on {
                isRadioInterfaceCapabilitySupported(
                    TelephonyManager.CAPABILITY_USES_ALLOWED_NETWORK_TYPES_BITMASK
                )
            } doReturn true
        }

        assertThat(repository.is2gSupportedOnDevice(SUB_ID)).isTrue()
    }

    @Test
    fun is2gSupportedOnDevice_unsupportedRaf_returnsFalse() {
        mockTelephonyManagerForSub.stub { on { supportedRadioAccessFamily } doReturn 0L }

        assertThat(repository.is2gSupportedOnDevice(SUB_ID)).isFalse()
    }

    @Test
    fun is2gSupportedOnDevice_unsupportedCapability_returnsFalse() {
        mockTelephonyManagerForSub.stub {
            on { supportedRadioAccessFamily } doReturn TelephonyManager.NETWORK_CLASS_BITMASK_2G
            on {
                isRadioInterfaceCapabilitySupported(
                    TelephonyManager.CAPABILITY_USES_ALLOWED_NETWORK_TYPES_BITMASK
                )
            } doReturn false
        }

        assertThat(repository.is2gSupportedOnDevice(SUB_ID)).isFalse()
    }

    @Test
    fun is2gAvailable_supportedAndUsableSubId_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { supportedRadioAccessFamily } doReturn TelephonyManager.NETWORK_CLASS_BITMASK_2G
            on {
                isRadioInterfaceCapabilitySupported(
                    TelephonyManager.CAPABILITY_USES_ALLOWED_NETWORK_TYPES_BITMASK
                )
            } doReturn true
        }

        assertThat(repository.is2gAvailable(SUB_ID)).isTrue()
    }

    @Test
    fun is2gAvailable_invalidSubId_returnsFalse() {
        assertThat(repository.is2gAvailable(SubscriptionManager.INVALID_SUBSCRIPTION_ID)).isFalse()
    }

    @Test
    fun is2gOnlyPreferredNetworkMode_gsmOnly_returnsTrue() {
        val gsmRaf = RadioAccessFamily.getRafFromNetworkType(TelephonyManager.NETWORK_MODE_GSM_ONLY)
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER)
            } doReturn gsmRaf.toLong()
        }

        assertThat(repository.is2gOnlyPreferredNetworkMode(SUB_ID)).isTrue()
    }

    @Test
    fun is2gOnlyPreferredNetworkMode_lteGsm_returnsFalse() {
        val lteGsmRaf =
            RadioAccessFamily.getRafFromNetworkType(TelephonyManager.NETWORK_MODE_LTE_GSM_WCDMA)
        mockTelephonyManagerForSub.stub {
            on {
                getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER)
            } doReturn lteGsmRaf.toLong()
        }

        assertThat(repository.is2gOnlyPreferredNetworkMode(SUB_ID)).isFalse()
    }

    // --- Cellular Encryption Tests ---

    @Test
    fun isCellularEncryptionRequired_nullCipherDisabled_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { isNullCipherAndIntegrityPreferenceEnabled } doReturn false
        }

        assertThat(repository.isCellularEncryptionRequired(SUB_ID)).isTrue()
    }

    @Test
    fun isCellularEncryptionRequired_nullCipherEnabled_returnsFalse() {
        mockTelephonyManagerForSub.stub {
            on { isNullCipherAndIntegrityPreferenceEnabled } doReturn true
        }

        assertThat(repository.isCellularEncryptionRequired(SUB_ID)).isFalse()
    }

    @Test
    fun isCellularEncryptionRequired_exceptionThrown_returnsTrueFallback() {
        mockTelephonyManagerForSub.stub {
            on { isNullCipherAndIntegrityPreferenceEnabled } doThrow RuntimeException("Modem error")
        }

        assertThat(repository.isCellularEncryptionRequired(SUB_ID)).isTrue()
    }

    @Test
    fun setCellularEncryptionRequired_require_disablesNullCipher() {
        repository.setCellularEncryptionRequired(SUB_ID, true)

        verify(mockTelephonyManagerForSub).setNullCipherAndIntegrityEnabled(false)
    }

    @Test
    fun setCellularEncryptionRequired_notRequired_enablesNullCipher() {
        repository.setCellularEncryptionRequired(SUB_ID, false)

        verify(mockTelephonyManagerForSub).setNullCipherAndIntegrityEnabled(true)
    }

    @Test
    fun isCellularEncryptionSupportedOnDevice_supported_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { isNullCipherAndIntegrityPreferenceEnabled } doReturn false
        }

        assertThat(repository.isCellularEncryptionSupportedOnDevice(SUB_ID)).isTrue()
    }

    @Test
    fun isCellularEncryptionSupportedOnDevice_unsupportedOperation_returnsFalse() {
        mockTelephonyManagerForSub.stub {
            on { isNullCipherAndIntegrityPreferenceEnabled } doThrow
                UnsupportedOperationException("Unsupported")
        }

        assertThat(repository.isCellularEncryptionSupportedOnDevice(SUB_ID)).isFalse()
    }

    // --- Voice over 5G Tests ---

    @Test
    fun isVo5gSupportedOnDevice_hasNrBitmask_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { supportedRadioAccessFamily } doReturn TelephonyManager.NETWORK_TYPE_BITMASK_NR
        }

        assertThat(repository.isVo5gSupportedOnDevice(SUB_ID)).isTrue()
    }

    @Test
    fun isVo5gSupportedOnDevice_noNrBitmask_returnsFalse() {
        mockTelephonyManagerForSub.stub { on { supportedRadioAccessFamily } doReturn 0L }

        assertThat(repository.isVo5gSupportedOnDevice(SUB_ID)).isFalse()
    }

    @Test
    fun isVo5gAvailable_supportedAndConfigEnabled_returnsTrue() {
        mockTelephonyManagerForSub.stub {
            on { supportedRadioAccessFamily } doReturn TelephonyManager.NETWORK_TYPE_BITMASK_NR
        }

        val bundle =
            PersistableBundle().apply {
                putIntArray(
                    CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY,
                    intArrayOf(1),
                )
                putBoolean(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, true)
                putBoolean(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL, true)
            }
        mockCarrierConfigManager.stub {
            on {
                getConfigForSubId(
                    eq(SUB_ID),
                    eq(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY),
                    eq(CarrierConfigManager.KEY_VONR_ENABLED_BOOL),
                    eq(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL),
                )
            } doReturn bundle
        }

        assertThat(repository.isVo5gAvailable(SUB_ID)).isTrue()
    }

    @Test
    fun isVo5gAvailable_unsupportedOnDevice_returnsFalse() {
        mockTelephonyManagerForSub.stub { on { supportedRadioAccessFamily } doReturn 0L }

        assertThat(repository.isVo5gAvailable(SUB_ID)).isFalse()
    }

    @Test
    fun isVo5gAvailable_invalidSubId_returnsFalse() {
        assertThat(repository.isVo5gAvailable(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
            .isFalse()
    }

    @Test
    fun isVo5gEnabled_returnsTrue() {
        mockTelephonyManagerForSub.stub { on { isVoNrEnabled } doReturn true }

        assertThat(repository.isVo5gEnabled(SUB_ID)).isTrue()
    }

    @Test
    fun isVo5gEnabled_returnsFalse() {
        mockTelephonyManagerForSub.stub { on { isVoNrEnabled } doReturn false }

        assertThat(repository.isVo5gEnabled(SUB_ID)).isFalse()
    }

    @Test
    fun setVo5gEnabled_callsTelephonyManager() {
        repository.setVo5gEnabled(SUB_ID, true)

        verify(mockTelephonyManagerForSub).setVoNrEnabled(true)
    }

    @Test
    fun isInCall_telecomInCallTrue_returnsTrue() {
        mockTelecomManager.stub { on { isInCall } doReturn true }

        assertThat(repository.isInCall).isTrue()
    }

    @Test
    fun isInCall_telecomInCallFalse_returnsFalse() {
        mockTelecomManager.stub { on { isInCall } doReturn false }

        assertThat(repository.isInCall).isFalse()
    }

    // --- App Data Usage Tests ---

    @Test
    fun isDataUsageAvailable_invalidSubId_returnsFalse() {
        assertThat(repository.isDataUsageAvailable(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
            .isFalse()
    }

    @Test
    fun getAppDataUsage_unavailable_returnsEmptyMap() {
        assertThat(repository.getAppDataUsage(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
            .isEmpty()
    }

    private companion object {
        const val SUB_ID = 1
    }
}
