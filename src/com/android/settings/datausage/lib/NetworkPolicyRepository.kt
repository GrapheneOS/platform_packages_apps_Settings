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

import android.Manifest
import android.annotation.RequiresPermission
import android.annotation.SuppressLint
import android.content.Context
import android.net.NetworkPolicy
import android.net.NetworkPolicyManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Repository for managing network policies. */
open class NetworkPolicyRepository(context: Context) {
    private val appContext = context.applicationContext
    private val networkPolicyManager = appContext.getSystemService(NetworkPolicyManager::class.java)
    private val telephonyManager = appContext.getSystemService(TelephonyManager::class.java)
    private val dataUsageFormatter = DataUsageFormatter(appContext)

    /**
     * The default data warning level in bytes, retrieved from system resources. Calculated only
     * once when first accessed.
     */
    val defaultWarningBytes: Long by lazy {
        val mbToBytes = 1024 * 1024L
        val defaultWarningMb = appContext.resources.getInteger(DEFAULT_WARNING_MB_RES_ID)
        mbToBytes * defaultWarningMb
    }

    /**
     * Gets the limit string for data warning using DataUsageFormatter.
     *
     * Following the legacy Java logic:
     * - If warningBytes is not DISABLED: returns formatted data usage string.
     * - If warningBytes is DISABLED: returns "".
     */
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    open suspend fun getDataWarningLimit(subId: Int): String {
        val warningBytes = getPolicyWarningBytes(subId)
        return if (warningBytes != NetworkPolicy.WARNING_DISABLED) {
            dataUsageFormatter.formatDataUsage(warningBytes)
        } else {
            ""
        }
    }

    /** Checks if the data warning is enabled for the specific subscription ID. */
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    open suspend fun isDataWarningEnabled(subId: Int): Boolean {
        if (!isValidSubscriptionId(subId)) return false
        val warningBytes = getPolicyWarningBytes(subId)
        return warningBytes != NetworkPolicy.WARNING_DISABLED
    }

    /** Toggles the data warning status. When enabling, it sets the system default warning level. */
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    open suspend fun setDataWarningEnabled(subId: Int, enabled: Boolean) {
        if (!isValidSubscriptionId(subId)) return
        val warningBytes = if (enabled) defaultWarningBytes else NetworkPolicy.WARNING_DISABLED
        setPolicyWarningBytes(subId, warningBytes)
    }

    /** Retrieves the network policy warning limit in bytes for the specific subscription ID. */
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    open suspend fun getPolicyWarningBytes(subId: Int): Long =
        withContext(Dispatchers.IO) {
            if (!isValidSubscriptionId(subId)) return@withContext NetworkPolicy.WARNING_DISABLED
            val subscriberId =
                getSubscriberId(subId) ?: return@withContext NetworkPolicy.WARNING_DISABLED
            val policy =
                networkPolicyManager?.networkPolicies?.find {
                    it.template.subscriberIds.contains(subscriberId)
                }
            return@withContext policy?.warningBytes ?: NetworkPolicy.WARNING_DISABLED
        }

    /** Sets the network policy warning byte limit for the specific subscription ID. */
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    open suspend fun setPolicyWarningBytes(subId: Int, warningBytes: Long) =
        withContext(Dispatchers.IO) {
            if (!isValidSubscriptionId(subId)) return@withContext
            val policies = networkPolicyManager?.networkPolicies ?: return@withContext
            val subscriberId = getSubscriberId(subId) ?: return@withContext
            var modified = false

            policies.forEach { policy ->
                if (policy.template.subscriberIds.contains(subscriberId)) {
                    policy.warningBytes = warningBytes
                    modified = true
                }
            }

            if (modified) {
                try {
                    // Re-assign the entire array to trigger system update and persistence
                    networkPolicyManager.networkPolicies = policies
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to update network policies", e)
                }
            }
        }

    /** Validates the subscription ID and logs an error if it is invalid. */
    private fun isValidSubscriptionId(subId: Int): Boolean {
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            Log.e(TAG, "Invalid subscription ID provided.")
            return false
        }
        return true
    }

    /**
     * Retrieves the subscriber identifier (MCC+MNC/IMSI) associated with the given subscription ID.
     */
    @SuppressLint("HardwareIds")
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    private fun getSubscriberId(subId: Int): String? {
        return try {
            telephonyManager?.createForSubscriptionId(subId)?.subscriberId
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching subscriber ID for subId: $subId", e)
            null
        }
    }

    companion object {
        private const val TAG = "NetworkPolicyRepository"

        @SuppressLint("NonConstantResourceId")
        const val DEFAULT_WARNING_MB_RES_ID =
            com.android.internal.R.integer.default_data_warning_level_mb
    }
}
