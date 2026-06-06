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

package com.android.settings.network.apn

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import com.android.settings.R
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository for fetching, caching, and managing APN settings across all active subscription IDs.
 */
open class ApnsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val subscriptionManager = appContext.getSystemService(SubscriptionManager::class.java)
    private val apnCache = ConcurrentHashMap<Int, List<ApnKeyData>>()

    /**
     * Data class representing the processed database projection for APN settings. Nested inside the
     * repository to avoid naming conflicts with external classes.
     */
    data class ApnKeyData(
        val key: String,
        val subId: Int,
        val apnUri: String,
        val apnId: Int,
        val apnName: String,
        val description: String,
    )

    /**
     * Retrieves a consolidated list of filtered APNs for all currently active subscription IDs.
     * Evaluates cached states per active subId; executes database queries ONLY during a cache miss.
     *
     * @return A flattened list containing [ApnKeyData] records from all active subscribers.
     */
    open suspend fun getApnListCache(): List<ApnKeyData> =
        withContext(Dispatchers.IO) {
            val activeSubIds = subscriptionManager?.activeSubscriptionIdList ?: intArrayOf()
            if (activeSubIds.isEmpty()) {
                Log.w(TAG, "No active subscription IDs found on device.")
                return@withContext emptyList()
            }
            return@withContext activeSubIds.flatMap { subId ->
                apnCache.getOrPut(subId) { fetchApnListForSubscriber(subId) }
            }
        }

    /**
     * Looks up an individual APN data payload directly from the active multi-subId memory buffer
     * using its unique key. Optimizes performance by parsing the target subId from the key prefix
     * to achieve an O(1) bucket lookup.
     *
     * @param key The unique key identifier associated with the target APN.
     * @return The cached [ApnKeyData] target element or null if missed.
     */
    open fun getApnKeyData(key: String): ApnKeyData? {
        val subId = key.substringBefore('/').toIntOrNull() ?: return null
        return apnCache[subId]?.find { it.key == key }
    }

    /**
     * Evicts all localized cache elements and forces a clean synchronization from the background
     * framework provider.
     *
     * @return A freshly synced, flattened list of all available [ApnKeyData].
     */
    open suspend fun getApnList(): List<ApnKeyData> {
        apnCache.clear()
        return getApnListCache()
    }

    private fun fetchApnListForSubscriber(subId: Int): List<ApnKeyData> {
        val list = ArrayList<ApnKeyData>()
        val simApnUri = Uri.withAppendedPath(Telephony.Carriers.SIM_APN_URI, subId.toString())
        val carriersContentUriString = Telephony.Carriers.CONTENT_URI.toString()

        list.add(
            ApnKeyData(
                key = "$subId/$carriersContentUriString",
                subId = subId,
                apnUri = carriersContentUriString,
                apnId = -1,
                apnName = "",
                description = appContext.getString(R.string.new_apn_description, subId),
            )
        )

        val selection =
            "NOT (type='ia' AND (apn=\"\" OR apn IS NULL)) " +
                "AND user_visible!=0 AND NOT (type='emergency')"

        val cursor: Cursor? =
            appContext.contentResolver.query(
                simApnUri,
                CARRIERS_PROJECTION,
                selection,
                null,
                Telephony.Carriers.DEFAULT_SORT_ORDER,
            )

        cursor?.use { c ->
            if (c.moveToFirst()) {
                while (!c.isAfterLast) {
                    val id = c.getInt(ID_INDEX)
                    val name = c.getString(NAME_INDEX)
                    val apnUri = "$carriersContentUriString/$id"
                    list.add(
                        ApnKeyData(
                            key = "$subId/$apnUri",
                            subId = subId,
                            apnUri = apnUri,
                            apnId = id,
                            apnName = name,
                            description =
                                appContext.getString(R.string.apn_description, name, subId),
                        )
                    )
                    c.moveToNext()
                }
            }
        } ?: Log.e(TAG, "Database engine returned a null index pointer for target subId: $subId")

        return list
    }

    companion object {
        private const val TAG = "ApnsRepository"

        private val CARRIERS_PROJECTION = arrayOf(Telephony.Carriers._ID, Telephony.Carriers.NAME)

        private const val ID_INDEX = 0
        private const val NAME_INDEX = 1
    }
}
