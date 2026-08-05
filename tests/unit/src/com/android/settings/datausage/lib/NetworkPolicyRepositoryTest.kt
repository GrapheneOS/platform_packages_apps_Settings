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

package com.android.settings.datausage.lib

import android.content.Context
import android.content.res.Resources
import android.net.NetworkPolicy
import android.net.NetworkPolicyManager
import android.net.NetworkTemplate
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.datausage.lib.NetworkPolicyRepository.Companion.DEFAULT_WARNING_MB_RES_ID
import com.google.common.truth.Truth.assertThat
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub

/** Unit tests for {@link NetworkPolicyRepository}. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NetworkPolicyRepositoryTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockTelephonyManager: TelephonyManager

    @Mock private lateinit var mockSubTelephonyManager: TelephonyManager

    @Mock private lateinit var mockNetworkPolicyManager: NetworkPolicyManager

    private lateinit var context: Context
    private lateinit var resources: Resources
    private lateinit var networkPolicy: NetworkPolicy
    private lateinit var repository: NetworkPolicyRepository

    @Before
    fun setUp() {
        context = spy(ApplicationProvider.getApplicationContext<Context>())
        resources = spy(context.resources)
        resources.stub { on { getInteger(DEFAULT_WARNING_MB_RES_ID) } doReturn DEFAULT_WARNING_MB }
        mockSubTelephonyManager.stub { on { subscriberId } doReturn SUBSCRIBER_ID }
        mockTelephonyManager.stub {
            on { createForSubscriptionId(SUB_ID) } doReturn mockSubTelephonyManager
        }
        networkPolicy = createNetworkPolicy(DEFAULT_WARNING_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }
        context.stub {
            on { applicationContext } doReturn context
            on { resources } doReturn resources
            on { getSystemService(TelephonyManager::class.java) } doReturn mockTelephonyManager
            on { getSystemService(NetworkPolicyManager::class.java) } doReturn
                mockNetworkPolicyManager
        }

        repository = NetworkPolicyRepository(context)
    }

    @Test
    fun isDataWarningEnabled_warningBytesPositive_returnsTrue() = runTest {
        networkPolicy = createNetworkPolicy(DEFAULT_WARNING_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        val isEnabled = repository.isDataWarningEnabled(SUB_ID)

        assertThat(isEnabled).isTrue()
    }

    @Test
    fun isDataWarningEnabled_warningBytesNegative_returnsFalse() = runTest {
        networkPolicy = createNetworkPolicy(NetworkPolicy.WARNING_DISABLED)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        val isEnabled = repository.isDataWarningEnabled(SUB_ID)

        assertThat(isEnabled).isFalse()
    }

    @Test
    fun isDataWarningEnabled_invalidSubId_returnsFalseAndBypasses() = runTest {
        val isEnabled = repository.isDataWarningEnabled(SubscriptionManager.INVALID_SUBSCRIPTION_ID)

        assertThat(isEnabled).isFalse()
    }

    @Test
    fun setDataWarningEnabled_toTrue_setsDefaultBytes() = runTest {
        networkPolicy = createNetworkPolicy(NetworkPolicy.WARNING_DISABLED)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        repository.setDataWarningEnabled(SUB_ID, true)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.warningBytes).isEqualTo(DEFAULT_WARNING_BYTES)
    }

    @Test
    fun setDataWarningEnabled_toFalse_setsWarningDisabled() = runTest {
        networkPolicy = createNetworkPolicy(DEFAULT_WARNING_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        repository.setDataWarningEnabled(SUB_ID, false)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.warningBytes).isEqualTo(NetworkPolicy.WARNING_DISABLED)
    }

    @Test
    fun getPolicyWarningBytes_noPolicyFound_returnsWarningDisabled() = runTest {
        mockNetworkPolicyManager.stub {
            on { networkPolicies } doReturn emptyArray<NetworkPolicy>()
        }

        val warningBytes = repository.getPolicyWarningBytes(SUB_ID)

        assertThat(warningBytes).isEqualTo(NetworkPolicy.WARNING_DISABLED)
    }

    @Test
    fun setPolicyWarningBytes_positiveValue_setsWarningBytes() = runTest {
        repository.setPolicyWarningBytes(SUB_ID, DEFAULT_WARNING_BYTES)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.warningBytes).isEqualTo(DEFAULT_WARNING_BYTES)
    }

    @Test
    fun setPolicyWarningBytes_negativeValue_setsWarningDisabled() = runTest {
        repository.setPolicyWarningBytes(SUB_ID, -1L)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.warningBytes).isEqualTo(NetworkPolicy.WARNING_DISABLED)
    }

    @Test
    fun defaultWarningBytes_isLazyAndCached() {
        val firstValue = repository.defaultWarningBytes
        val secondValue = repository.defaultWarningBytes

        assertThat(firstValue).isEqualTo(DEFAULT_WARNING_BYTES)
        assertThat(secondValue).isEqualTo(firstValue)
        verify(resources).getInteger(DEFAULT_WARNING_MB_RES_ID)
    }

    @Test
    fun isDataLimitEnabled_limitBytesPositive_returnsTrue() = runTest {
        networkPolicy = createNetworkPolicy(limitBytes = DEFAULT_LIMIT_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        val isEnabled = repository.isDataLimitEnabled(SUB_ID)

        assertThat(isEnabled).isTrue()
    }

    @Test
    fun isDataLimitEnabled_limitBytesNegative_returnsFalse() = runTest {
        networkPolicy = createNetworkPolicy(limitBytes = NetworkPolicy.LIMIT_DISABLED)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        val isEnabled = repository.isDataLimitEnabled(SUB_ID)

        assertThat(isEnabled).isFalse()
    }

    @Test
    fun isDataLimitEnabled_invalidSubId_returnsFalseAndBypasses() = runTest {
        val isEnabled = repository.isDataLimitEnabled(SubscriptionManager.INVALID_SUBSCRIPTION_ID)

        assertThat(isEnabled).isFalse()
    }

    @Test
    fun setDataLimitEnabled_toTrue_setsDefaultBytes() = runTest {
        networkPolicy = createNetworkPolicy(limitBytes = NetworkPolicy.LIMIT_DISABLED)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        repository.setDataLimitEnabled(SUB_ID, true)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.limitBytes).isEqualTo(DEFAULT_LIMIT_BYTES)
    }

    @Test
    fun setDataLimitEnabled_toFalse_setsLimitDisabled() = runTest {
        networkPolicy = createNetworkPolicy(limitBytes = DEFAULT_LIMIT_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        repository.setDataLimitEnabled(SUB_ID, false)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.limitBytes).isEqualTo(NetworkPolicy.LIMIT_DISABLED)
    }

    @Test
    fun getPolicyLimitBytes_noPolicyFound_returnsLimitDisabled() = runTest {
        mockNetworkPolicyManager.stub {
            on { networkPolicies } doReturn emptyArray<NetworkPolicy>()
        }

        val limitBytes = repository.getPolicyLimitBytes(SUB_ID)

        assertThat(limitBytes).isEqualTo(NetworkPolicy.LIMIT_DISABLED)
    }

    @Test
    fun getPolicyLimitBytes_validPolicy_returnsLimitBytes() = runTest {
        networkPolicy = createNetworkPolicy(limitBytes = DEFAULT_LIMIT_BYTES)
        mockNetworkPolicyManager.stub { on { networkPolicies } doReturn arrayOf(networkPolicy) }

        val limitBytes = repository.getPolicyLimitBytes(SUB_ID)

        assertThat(limitBytes).isEqualTo(DEFAULT_LIMIT_BYTES)
    }

    @Test
    fun setPolicyLimitBytes_positiveValue_setsLimitBytes() = runTest {
        repository.setPolicyLimitBytes(SUB_ID, DEFAULT_LIMIT_BYTES)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.limitBytes).isEqualTo(DEFAULT_LIMIT_BYTES)
    }

    @Test
    fun setPolicyLimitBytes_negativeValue_setsLimitDisabled() = runTest {
        repository.setPolicyLimitBytes(SUB_ID, -1L)

        verify(mockNetworkPolicyManager).networkPolicies = arrayOf(networkPolicy)
        assertThat(networkPolicy.limitBytes).isEqualTo(NetworkPolicy.LIMIT_DISABLED)
    }

    companion object {
        private const val SUB_ID = 1
        private const val SUBSCRIBER_ID = "mcc_mnc"
        private const val DEFAULT_WARNING_MB = 2048
        private const val DEFAULT_WARNING_BYTES = DEFAULT_WARNING_MB * 1024L * 1024L
        private const val DEFAULT_LIMIT_BYTES = 5 * 1024L * 1024L * 1024L

        private fun createNetworkPolicy(
            warningBytes: Long = DEFAULT_WARNING_BYTES,
            limitBytes: Long = DEFAULT_LIMIT_BYTES,
        ): NetworkPolicy {
            val networkTemplate =
                NetworkTemplate.Builder(NetworkTemplate.MATCH_MOBILE)
                    .setSubscriberIds(setOf(SUBSCRIBER_ID))
                    .build()
            val recurrenceRule = NetworkPolicy.buildRule(1, ZoneId.systemDefault())
            return NetworkPolicy(
                networkTemplate,
                recurrenceRule,
                warningBytes,
                limitBytes,
                NetworkPolicy.SNOOZE_NEVER,
                NetworkPolicy.SNOOZE_NEVER,
                true,
                true,
            )
        }
    }
}
