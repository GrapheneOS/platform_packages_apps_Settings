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
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import android.telephony.SubscriptionManager.OnSubscriptionsChangedListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.util.SparseArray
import androidx.annotation.VisibleForTesting
import androidx.core.util.valueIterator
import com.google.common.collect.EvictingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Stores cellular Security Algorithm information.
 *
 * This is a temporary solution to hold static data for the UI presentation.
 */
class CellularSecurityManager private constructor(context: Context) {

    private val securityAlgorithmSparseArray = SparseArray<SparseArray<SecurityAlgorithmUpdate>>()
    private val securityTimelineSparseArray = SparseArray<EvictingQueue<CellularSecurityTimeline>>()
    private val mExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mSubscriptionManager = context.getSystemService(SubscriptionManager::class.java)
    private val mTelephonyManager = context.getSystemService(TelephonyManager::class.java)
    private val mListenerList = mutableListOf<SecurityTelephonyCallback>()
    private val mSubscriptionState = mutableMapOf<Int, SubscriptionState>()
    private val mLock = Any()

    init {
        mSubscriptionManager.addOnSubscriptionsChangedListener(
            mExecutor,
            object : OnSubscriptionsChangedListener() {
                public override fun onSubscriptionsChanged() {
                    updateTelephonyListeners()
                }

                public override fun onAddListenerFailed() {}
            },
        )
    }

    /**
     * Retrieves the list of cellular security timeline events for a given subscription ID.
     *
     * If a valid [subscriptionId] is provided, it returns the timeline events associated with that
     * specific subscription. If [INVALID_SUBSCRIPTION_ID] is passed, it flattens and returns all
     * timeline events across all subscriptions from the underlying [securityTimelineSparseArray].
     *
     * @param subscriptionId The subscription ID to fetch timeline events for, or
     *   [INVALID_SUBSCRIPTION_ID] to retrieve events for all subscriptions.
     * @return A list of [CellularSecurityTimeline] events for the specified subscription, or an
     *   empty list if no events are found.
     */
    fun getCellularSecurityTimelines(subscriptionId: Int): List<CellularSecurityTimeline> {
        if (INVALID_SUBSCRIPTION_ID == subscriptionId) {
            return nestedSparseArrayToList(securityTimelineSparseArray)
        }
        val timelineList = securityTimelineSparseArray.get(subscriptionId)
        return timelineList?.toMutableList().orEmpty()
    }

    /**
     * Retrieves a list of security algorithm updates for a given subscription ID.
     *
     * @param subId The unique identifier of the subscription.
     * @return A [List] of [SecurityAlgorithmUpdate] objects for the given [subId].
     */
    fun getSecurityAlgorithmUpdates(subId: Int): List<SecurityAlgorithmUpdate> {
        return sparseArrayToList(securityAlgorithmSparseArray.get(subId))
    }

    /**
     * Forces the manually passed security algorithm update into storage tracking for tests.
     *
     * @param subId The subscription identity code to update.
     * @param update The algorithm updates object configuration to process.
     */
    @VisibleForTesting
    fun setSecurityAlgorithmUpdates(subId: Int, update: SecurityAlgorithmUpdate) {
        updateSecurityAlgorithmUpdate(subId, update)
    }

    /**
     * Completely purges all stored tracking records from internal maps. Used to reset state between
     * tests.
     */
    @VisibleForTesting
    fun clear() {
        securityAlgorithmSparseArray.clear()
        securityTimelineSparseArray.clear()
        mSubscriptionState.clear()
    }

    @VisibleForTesting
    fun updateTelephonyListeners() {
        synchronized(mLock) {
            for (listener in mListenerList) {
                listener.cleanup()
            }
            mListenerList.clear()

            val infoList = mSubscriptionManager.activeSubscriptionInfoList ?: return
            infoList
                .filter { it.subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
                .forEach { info ->
                    val manager = mTelephonyManager.createForSubscriptionId(info.subscriptionId)
                    synchronized(mLock) {
                        val listener = SecurityTelephonyCallback(info.subscriptionId, manager)
                        mListenerList.add(listener)
                        manager.registerTelephonyCallback(mExecutor, listener)
                    }
                }
        }
    }

    /** Adds a security algorithm update. */
    private fun updateSecurityAlgorithmUpdate(subId: Int, update: SecurityAlgorithmUpdate) {
        val algorithmUpdateSparseArray =
            securityAlgorithmSparseArray.getOrPut(subId) { SparseArray() }
        algorithmUpdateSparseArray.put(update.connectionEvent, update)

        if (shouldIgnoreUpdate(update)) {
            return
        }

        val subState = mSubscriptionState.getOrPut(subId) { SubscriptionState() }
        if (subState.update(update) == SubscriptionState.NULL_CIPHER_STATE_ENCRYPTED) {
            return
        }

        val timelineList =
            securityTimelineSparseArray.getOrPut(subId) {
                EvictingQueue.create(MAX_TIMELINE_EVENTS)
            }
        timelineList.add(CellularSecurityTimeline(subId, update))
    }

    /** Returns whether the update should be dropped and the monitoring state left unchanged. */
    private fun shouldIgnoreUpdate(update: SecurityAlgorithmUpdate): Boolean {
        // Ignore emergencies.
        if (update.isUnprotectedEmergency) {
            return true
        }
        when (update.connectionEvent) {
            // Ignore non-link layer protocols. Monitoring is only looking for data exposed
            // over-the-air so only the link layer protocols are tracked. Higher-level protocols can
            // protect data further into the network but that is out of scope.
            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_SIP,
            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_RTP,
            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_SIP,
            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_RTP,
            // Ignore DRB updates until we have more data about their flakiness b/459136228
            SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE_DRB,
            SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_5G_DRB -> return true
            else -> return false
        }
    }

    /** Adds a cellular identifier disclosure update. */
    private fun updateCellularIdentifierDisclosed(
        subId: Int,
        disclosure: CellularIdentifierDisclosure,
    ) {
        // Will not show the cellularIdentifier if identifier is unknown.
        if (
            disclosure.cellularIdentifier ==
                CellularIdentifierDisclosure.CELLULAR_IDENTIFIER_UNKNOWN
        ) {
            return
        }
        // Will not show if this cellularIdentifier happened in service of an emergency.
        if (disclosure.isEmergency) {
            return
        }
        val timelineList =
            securityTimelineSparseArray.getOrPut(subId) {
                EvictingQueue.create(MAX_TIMELINE_EVENTS)
            }
        timelineList.add(CellularSecurityTimeline(subId, disclosure))
    }

    /** Adds a network security update. */
    private fun updateNetworkSecurity(subId: Int, securityEvent: NetworkSecurityEvent) {
        // Will not show the network security event if it matches the below status or category.
        if (
            securityEvent.alertStatus == ALERT_STATUS_UNSPECIFIED ||
                securityEvent.alertCategory == ALERT_CATEGORY_UNSPECIFIED ||
                securityEvent.alertCategory == ALERT_CATEGORY_AUTH_PASSED
        ) {
            return
        }

        val timelineList =
            securityTimelineSparseArray.getOrPut(subId) {
                EvictingQueue.create(MAX_TIMELINE_EVENTS)
            }
        timelineList.add(CellularSecurityTimeline(subId, securityEvent))
    }

    private inner class SecurityTelephonyCallback(
        private val subscriptionId: Int,
        private val telephonyManagerForSubId: TelephonyManager,
    ) :
        TelephonyCallback(),
        TelephonyCallback.SecurityAlgorithmsListener,
        TelephonyCallback.CellularIdentifierDisclosedListener,
        TelephonyCallback.NetworkSecurityEventsListener {

        override fun onSecurityAlgorithmsChanged(securityAlgorithmUpdate: SecurityAlgorithmUpdate) {
            Log.d(TAG, "onSecurityAlgorithmsChanged securityAlgorithm: $securityAlgorithmUpdate")
            updateSecurityAlgorithmUpdate(subscriptionId, securityAlgorithmUpdate)
        }

        override fun onCellularIdentifierDisclosedChanged(
            disclosure: CellularIdentifierDisclosure
        ) {
            Log.d(TAG, "onCellularIdentifierDisclosedChanged disclosure: $disclosure")
            updateCellularIdentifierDisclosed(subscriptionId, disclosure)
        }

        override fun onNetworkSecurityEvents(events: Set<NetworkSecurityEvent>) {
            Log.d(TAG, "onNetworkSecurityEvents")
            for (event in events) {
                Log.d(TAG, "onNetworkSecurityEvents event: $event")
                updateNetworkSecurity(subscriptionId, event)
            }
        }

        fun cleanup() {
            mExecutor.execute({ telephonyManagerForSubId.unregisterTelephonyCallback(this) })
        }
    }

    companion object {
        private const val TAG = "CellularSecurityManager"
        private const val MAX_TIMELINE_EVENTS = 100

        @Volatile private var instance: CellularSecurityManager? = null

        /** Gets a singleton CellularSecurityManager. */
        fun getInstance(context: Context): CellularSecurityManager {
            return instance
                ?: synchronized(this) {
                    instance
                        ?: CellularSecurityManager(context.applicationContext).also {
                            instance = it
                        }
                }
        }

        private fun <C> sparseArrayToList(sparseArray: SparseArray<C>?): List<C> {
            if (sparseArray == null) return emptyList()
            val list = ArrayList<C>(sparseArray.size())
            for (element in sparseArray.valueIterator()) {
                list.add(element)
            }
            return list
        }

        private fun <T> nestedSparseArrayToList(
            nestedSparseArray: SparseArray<EvictingQueue<T>>
        ): List<T> {
            val allValues = mutableListOf<T>()
            for (list in nestedSparseArray.valueIterator()) {
                allValues.addAll(list)
            }
            return allValues
        }
    }

    inline fun <V> SparseArray<V>.getOrPut(key: Int, defaultValue: () -> V): V {
        val existing = get(key)
        if (existing != null) {
            return existing
        }
        val computed = defaultValue()
        put(key, computed)
        return computed
    }
}
