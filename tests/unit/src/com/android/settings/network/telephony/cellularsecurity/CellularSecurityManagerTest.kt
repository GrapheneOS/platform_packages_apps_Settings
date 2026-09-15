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
import android.telephony.CellularIdentifierDisclosure
import android.telephony.NetworkSecurityEvent
import android.telephony.NetworkSecurityEvent.ALERT_CATEGORY_AUTH_PASSED
import android.telephony.NetworkSecurityEvent.ALERT_CATEGORY_UNSPECIFIED
import android.telephony.NetworkSecurityEvent.ALERT_STATUS_UNSPECIFIED
import android.telephony.SecurityAlgorithmUpdate
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import android.telephony.SubscriptionManager.OnSubscriptionsChangedListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyCallback.CellularIdentifierDisclosedListener
import android.telephony.TelephonyCallback.NetworkSecurityEventsListener
import android.telephony.TelephonyCallback.SecurityAlgorithmsListener
import android.telephony.TelephonyManager
import android.util.SparseArray
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.ExecutorService
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class CellularSecurityManagerTest {
    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mTelephonyManager: TelephonyManager

    @Mock private lateinit var mSubscriptionInfo: SubscriptionInfo

    private lateinit var mSecurityManager: CellularSecurityManager
    private val mSecurityUpdate1 = getSecurityAlgorithm()
    private val mSecurityUpdate2 = getSecurityAlgorithm()

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        resetSingletonInstance()

        whenever(mContext.applicationContext).thenReturn(mContext)
        whenever(mContext.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mSubscriptionManager)
        whenever(mContext.getSystemService(TelephonyManager::class.java))
            .thenReturn(mTelephonyManager)
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo))
        whenever(mSubscriptionInfo.subscriptionId).thenReturn(SUB_ID_1)
        whenever(mTelephonyManager.createForSubscriptionId(SUB_ID_1)).thenReturn(mTelephonyManager)

        mSecurityManager = CellularSecurityManager.getInstance(mContext)
        mSecurityManager.clear()
    }

    private fun resetSingletonInstance() {
        try {
            val instanceField = CellularSecurityManager::class.java.getDeclaredField("instance")
            instanceField.isAccessible = true
            instanceField.set(null, null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @After
    fun tearDown() {
        mSecurityManager.clear()
    }

    @Test
    fun getInstance_returnsSameSingletonInstance() {
        val instance1 = CellularSecurityManager.getInstance(mContext)
        val instance2 = CellularSecurityManager.getInstance(mContext)

        assertThat(instance1).isSameInstanceAs(instance2)
    }

    @Test
    fun getSecurityAlgorithmUpdates_whenEmpty_returnsEmptyList() {
        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)

        assertThat(updates).isEmpty()
    }

    @Test
    fun setSecurityAlgorithmUpdates_addsUpdateAndCanBeRetrieved() {
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate1)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)

        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(mSecurityUpdate1)
    }

    @Test
    fun getCellularSecurityTimelines_forSpecificSubId_returnsOnlySubIdEvents() {
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate1)
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_2, mSecurityUpdate2)

        val timelineSub1 = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        val timelineSub2 = mSecurityManager.getCellularSecurityTimelines(SUB_ID_2)

        assertThat(timelineSub1).hasSize(1)
        assertThat(timelineSub1[0].subscriptionId).isEqualTo(SUB_ID_1)

        assertThat(timelineSub2).hasSize(1)
        assertThat(timelineSub2[0].subscriptionId).isEqualTo(SUB_ID_2)
    }

    @Test
    fun getCellularSecurityTimelines_forInvalidSubId_returnsFlattenedAllEvents() {
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate1)
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_2, mSecurityUpdate2)

        val allTimelines = mSecurityManager.getCellularSecurityTimelines(INVALID_SUBSCRIPTION_ID)

        assertThat(allTimelines).hasSize(2)
    }

    @Test
    fun clear_removesAllStoredAlgorithmUpdatesAndTimelines() {
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate1)

        assertThat(mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)).isNotEmpty()
        assertThat(mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)).isNotEmpty()

        // validation the events have been removed.
        mSecurityManager.clear()

        assertThat(mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)).isEmpty()
        assertThat(mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)).isEmpty()
        assertThat(mSecurityManager.getCellularSecurityTimelines(INVALID_SUBSCRIPTION_ID)).isEmpty()
    }

    @Test
    fun updateSecurityAlgorithmUpdate_overwritesSameConnectionEvent() {
        val initialUpdate = mSecurityUpdate1
        val newUpdate = mSecurityUpdate2

        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, initialUpdate)
        mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, newUpdate)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)

        // SparseArray stores key by connectionEvent, so size stays 1 and replaces previous value
        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(newUpdate)

        // But timeline tracks both as chronological history events
        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(2)
    }

    @Test
    fun timelineEviction_exceedingMaxEvents_evictsOldestEvent() {
        val maxEvents = 100
        for (i in 0 until maxEvents + 5) {
            val update = mSecurityUpdate1
            mSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, update)
        }
        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)

        assertThat(timelines).hasSize(maxEvents)
    }

    @Test
    fun sparseArray_getOrPutExtension_returnsExistingOrCreatesNew() {
        val sparseArray = mock(SparseArray::class.java) as SparseArray<String>

        var value: String? = null
        whenever(sparseArray.get(1)).thenAnswer { value }
        whenever(
                sparseArray.put(
                    org.mockito.ArgumentMatchers.anyInt(),
                    org.mockito.ArgumentMatchers.anyString(),
                )
            )
            .thenAnswer { invocation ->
                value = invocation.getArgument(1)
                null
            }

        val result1 = mSecurityManager.run { sparseArray.getOrPut(1) { "Initial" } }
        val result2 = mSecurityManager.run { sparseArray.getOrPut(1) { "Updated" } }

        assertThat(result1).isEqualTo("Initial")
        assertThat(result2).isEqualTo("Initial")
    }

    @Test
    fun securityTelephonyCallback_onSecurityAlgorithmsChanged_unprotectedEmergencyTimeline() {
        val listener: SecurityAlgorithmsListener = getCallback() as SecurityAlgorithmsListener
        val securityAlgorithm = getSecurityAlgorithm(isUnprotectedEmergency = true)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)
        // SparseArray stores key by connectionEvent, so size stays 1 and replaces previous value
        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(securityAlgorithm)

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)
    }

    @Test
    fun securityTelephonyCallback_onSecurityAlgorithmsChanged_shouldIgnoreTimelineUpdate() {
        val listener: SecurityAlgorithmsListener = getCallback() as SecurityAlgorithmsListener
        var securityAlgorithm =
            getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_SIP)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        var timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        securityAlgorithm = getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_RTP)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        securityAlgorithm = getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_SIP)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        securityAlgorithm = getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_RTP)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        securityAlgorithm =
            getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE_DRB)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        securityAlgorithm =
            getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_5G_DRB)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)
        assertThat(updates).hasSize(6)
    }

    @Test
    fun securityTelephonyCallback_onSecurityAlgorithmsChanged_subscriptionStateNotNotify() {
        val listener: SecurityAlgorithmsListener = getCallback() as SecurityAlgorithmsListener
        val securityAlgorithm =
            getSecurityAlgorithm(
                SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE,
                SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA1,
                SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA1,
            )

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)
        // SparseArray stores key by connectionEvent, so size stays 1 and replaces previous value
        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(securityAlgorithm)

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)
    }

    @Test
    fun securityTelephonyCallback_onSecurityAlgorithmsChanged_subscriptionStateNotify() {
        val listener: SecurityAlgorithmsListener = getCallback() as SecurityAlgorithmsListener
        val currentTimeMillis = System.currentTimeMillis()
        val securityAlgorithm = getSecurityAlgorithm(timeMillis = currentTimeMillis)

        listener.onSecurityAlgorithmsChanged(securityAlgorithm)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)
        // SparseArray stores key by connectionEvent, so size stays 1 and replaces previous value
        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(securityAlgorithm)

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(1)
        assertThat(timelines[0].subscriptionId).isEqualTo(SUB_ID_1)
        assertThat(timelines[0].timestampMillis).isEqualTo(currentTimeMillis)
    }

    @Test
    fun securityTelephonyCallback_onSecurityAlgorithmsChanged_updatesStateAndTimeline() {
        val listener: SecurityAlgorithmsListener = getCallback() as SecurityAlgorithmsListener

        listener.onSecurityAlgorithmsChanged(mSecurityUpdate1)

        val updates = mSecurityManager.getSecurityAlgorithmUpdates(SUB_ID_1)

        // SparseArray stores key by connectionEvent, so size stays 1 and replaces previous value
        assertThat(updates).hasSize(1)
        assertThat(updates[0]).isEqualTo(mSecurityUpdate1)
    }

    @Test
    fun securityTelephonyCallback_onCellularIdentifierDisclosedChanged_identifierUnknown() {
        val listener = getCallback() as CellularIdentifierDisclosedListener

        listener.onCellularIdentifierDisclosedChanged(
            getIdentifier(CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_UNKNOWN)
        )

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)
    }

    @Test
    fun securityTelephonyCallback_onCellularIdentifierDisclosedChanged_emergencyIdentifier() {
        val listener = getCallback() as CellularIdentifierDisclosedListener

        listener.onCellularIdentifierDisclosedChanged(getIdentifier(isEmergency = true))

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(0)
    }

    @Test
    fun securityTelephonyCallback_onCellularIdentifierDisclosedChanged_addsToTimeline() {
        val listener = getCallback() as CellularIdentifierDisclosedListener

        listener.onCellularIdentifierDisclosedChanged(getIdentifier())

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)
        assertThat(timelines).hasSize(1)
        assertThat(timelines[0].subscriptionId).isEqualTo(SUB_ID_1)
    }

    @Test
    fun securityTelephonyCallback_onNetworkSecurityEvents_validEvent_addsToTimeline() {
        val listener = getCallback() as NetworkSecurityEventsListener

        listener.onNetworkSecurityEvents(setOf(getNetworkSecurity()))

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)

        assertThat(timelines).hasSize(1)
        assertThat(timelines[0].subscriptionId).isEqualTo(SUB_ID_1)
    }

    @Test
    fun securityTelephonyCallback_onNetworkSecurityEvents_ignoredEvents_filteredOut() {
        val listener = getCallback() as NetworkSecurityEventsListener

        listener.onNetworkSecurityEvents(
            setOf(
                getNetworkSecurity(ALERT_CATEGORY_UNSPECIFIED),
                getNetworkSecurity(ALERT_CATEGORY_AUTH_PASSED),
                getNetworkSecurity(1, ALERT_STATUS_UNSPECIFIED),
            )
        )

        val timelines = mSecurityManager.getCellularSecurityTimelines(SUB_ID_1)

        // All 3 invalid events should be filtered out
        assertThat(timelines).isEmpty()
    }

    private fun getSecurityAlgorithm(
        connectionEvent: Int = 1,
        encryption: Int = 41,
        integrity: Int = 113,
        isUnprotectedEmergency: Boolean = false,
        timeMillis: Long = System.currentTimeMillis(),
    ): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(
            connectionEvent,
            encryption,
            integrity,
            isUnprotectedEmergency,
            timeMillis,
        )
    }

    private fun getIdentifier(
        cellularIdentifier: Int = 1,
        isEmergency: Boolean = false,
    ): CellularIdentifierDisclosure {
        return CellularIdentifierDisclosure(
            1,
            cellularIdentifier,
            "001001",
            isEmergency,
            System.currentTimeMillis(),
        )
    }

    private fun getNetworkSecurity(
        alertCategory: Int = 1,
        alertStatus: Int = 1,
    ): NetworkSecurityEvent {
        return NetworkSecurityEvent(
            alertCategory,
            alertStatus,
            intArrayOf(1),
            123L,
            456,
            789,
            "101112",
            1,
            false,
            System.currentTimeMillis(),
        )
    }

    private fun getCallback(): TelephonyCallback {
        val captorListener = argumentCaptor<OnSubscriptionsChangedListener>()
        verify(mSubscriptionManager)
            .addOnSubscriptionsChangedListener(any<ExecutorService>(), captorListener.capture())

        val listener = captorListener.firstValue
        listener.onSubscriptionsChanged()

        val captor = argumentCaptor<TelephonyCallback>()
        verify(mTelephonyManager)
            .registerTelephonyCallback(any<ExecutorService>(), captor.capture())

        return captor.firstValue
    }

    companion object {
        private const val SUB_ID_1 = 1
        private const val SUB_ID_2 = 2
    }
}
