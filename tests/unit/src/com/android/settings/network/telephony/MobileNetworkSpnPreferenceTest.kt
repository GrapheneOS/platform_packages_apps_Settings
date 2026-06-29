/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.content.ContextWrapper
import android.os.UserManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.network.SubscriptionUtil
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

class MobileNetworkSpnPreferenceTest {
    private val mockUserManager = mock<UserManager>()
    private val mockTelephonyManager = mock<TelephonyManager>()

    private val mockSubscriptionManager = mock<SubscriptionManager>()

    private val context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getApplicationContext() = this

            override fun getSystemService(name: String): Any? =
                when (name) {
                    getSystemServiceName(UserManager::class.java) -> mockUserManager
                    getSystemServiceName(TelephonyManager::class.java) -> mockTelephonyManager
                    getSystemServiceName(SubscriptionManager::class.java) -> mockSubscriptionManager
                    else -> super.getSystemService(name)
                }
        }

    private lateinit var preference: MobileNetworkSpnPreference

    @Before
    fun setUp() {
        mockUserManager.stub { on { isAdminUser } doReturn true }
        mockTelephonyManager.stub {
            on { isDataCapable } doReturn true
            on { isDeviceVoiceCapable } doReturn true
        }
        preference = MobileNetworkSpnPreference(context, SUB_ID)
    }

    @After
    fun tearDown() {
        SubscriptionUtil.setActiveSubscriptionsForTesting(null)
    }

    @Test
    fun isAvailable_byDefault_returnTrue() {
        assertThat(preference.isAvailable(context)).isTrue()
    }

    @Test
    fun isAvailable_isNotAdminUser_returnFalse() {
        mockUserManager.stub { on { isAdminUser } doReturn false }

        preference = MobileNetworkSpnPreference(context, SUB_ID)

        assertThat(preference.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_noDataNorVoiceCapable_returnFalse() {
        mockTelephonyManager.stub {
            on { isDataCapable } doReturn false
            on { isDeviceVoiceCapable } doReturn false
        }

        preference = MobileNetworkSpnPreference(context, SUB_ID)

        assertThat(preference.isAvailable(context)).isFalse()
    }

    @Test
    fun getSummary_returnsCarrierName() {
        val subInfo =
            SubscriptionInfo.Builder()
                .apply {
                    setId(SUB_ID)
                    setCarrierName(CARRIER_NAME)
                }
                .build()
        SubscriptionUtil.setActiveSubscriptionsForTesting(listOf(subInfo))

        preference = MobileNetworkSpnPreference(context, SUB_ID)

        assertThat(preference.getSummary(context)).isEqualTo(CARRIER_NAME)
    }

    @Test
    fun onStart_subscriptionChanged_notifiesChange() = runBlocking {
        val subInfo1 =
            SubscriptionInfo.Builder()
                .apply {
                    setId(SUB_ID)
                    setCarrierName(CARRIER_NAME)
                }
                .build()
        val subInfo2 =
            SubscriptionInfo.Builder()
                .apply {
                    setId(SUB_ID)
                    setCarrierName(NEW_CARRIER_NAME)
                }
                .build()

        // Initial state
        SubscriptionUtil.setActiveSubscriptionsForTesting(listOf(subInfo1))

        preference = MobileNetworkSpnPreference(context, SUB_ID)
        assertThat(preference.getSummary(context)).isEqualTo(CARRIER_NAME)

        val testScope = this
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> { on { lifecycleScope } doReturn testScope }

        // Capture the listener
        val listenerCaptor = argumentCaptor<SubscriptionManager.OnSubscriptionsChangedListener>()
        verify(mockSubscriptionManager)
            .addOnSubscriptionsChangedListener(any(), listenerCaptor.capture())

        // Start the preference
        preference.onStart(mockLifecycleContext)

        // Change the active subscriptions
        SubscriptionUtil.setActiveSubscriptionsForTesting(listOf(subInfo2))

        // Trigger the listener
        listenerCaptor.firstValue.onSubscriptionsChanged()

        // Wait for the flow to collect and process
        delay(100)

        assertThat(preference.getSummary(context)).isEqualTo(NEW_CARRIER_NAME)
        verify(mockLifecycleContext).notifyPreferenceChange(MobileNetworkSpnPreference.KEY)

        preference.onStop(mockLifecycleContext)
    }

    private companion object {
        const val SUB_ID = 1
        const val CARRIER_NAME = "Test Carrier"
        const val NEW_CARRIER_NAME = "New Test Carrier"
    }
}
