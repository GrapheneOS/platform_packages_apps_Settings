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

package com.android.settings.spa.applock

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserHandle
import android.text.format.DateUtils
import android.util.Log
import androidx.annotation.GuardedBy
import com.android.internal.content.PackageMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository providing data access for App Lock functionality.
 *
 * It communicates with the system [PackageManager] to check/modify App Lock states and
 * [UsageStatsManager] to fetch recent application usage statistics.
 */
open class AppLockRepository(
    private val context: Context,
    private val packageManager: PackageManager = context.packageManager,
) {

    /**
     * Keeps track of active listeners observing changes for each package. Map keys are package
     * names.
     */
    private val listenersByPackage =
        mutableMapOf<String, MutableSet<AppLockEnabledChangedListener>>()

    /** Lazily registered PackageMonitor that receives package-level App Lock change events. */
    private var packageMonitor: PackageMonitor? = null

    /** Listener interface for receiving App Lock state changes of a package. */
    interface AppLockEnabledChangedListener {
        fun onAppLockEnabledChanged(enabled: Boolean)
    }

    /**
     * Registers a listener to observe changes for a specific package. Automatically registers the
     * [PackageMonitor] with the system if this is the first observer.
     */
    fun addListener(packageName: String, listener: AppLockEnabledChangedListener) {
        synchronized(listenersByPackage) {
            listenersByPackage.getOrPut(packageName) { mutableSetOf() }.add(listener)
            ensurePackageMonitorRegistered()
        }
    }

    /**
     * Unregisters a listener observing a package. Automatically unregisters the [PackageMonitor] if
     * there are no more active observers.
     */
    fun removeListener(packageName: String, listener: AppLockEnabledChangedListener) {
        synchronized(listenersByPackage) {
            val packageListeners = listenersByPackage[packageName]
            packageListeners?.remove(listener)
            if (packageListeners?.isEmpty() == true) {
                listenersByPackage.remove(packageName)
            }
            unregisterPackageMonitorIfNoListeners()
        }
    }

    /**
     * Registers [PackageMonitor] using `applicationContext` to prevent leaking the activity context
     * if the repository outlives the UI page.
     */
    @GuardedBy("listenersByPackage")
    private fun ensurePackageMonitorRegistered() {
        if (packageMonitor != null) return

        packageMonitor =
            object : PackageMonitor() {
                override fun onPackageAppLockEnabled(packageName: String) {
                    notifyListeners(packageName, true)
                }

                override fun onPackageAppLockDisabled(packageName: String) {
                    notifyListeners(packageName, false)
                }
            }
        logDebug("Registering AppLockPackageMonitor in repository")
        packageMonitor?.register(
            context.applicationContext,
            context.mainLooper,
            UserHandle.of(UserHandle.myUserId()),
            false,
        )
    }

    /** Unregisters the monitor to release binder resources when no UI elements are listening. */
    @GuardedBy("listenersByPackage")
    private fun unregisterPackageMonitorIfNoListeners() {
        if (listenersByPackage.isEmpty() && packageMonitor != null) {
            logDebug("Unregistering AppLockPackageMonitor in repository (no more listeners)")
            packageMonitor?.unregister()
            packageMonitor = null
        }
    }

    private fun notifyListeners(packageName: String, enabled: Boolean) {
        val targets =
            synchronized(listenersByPackage) { listenersByPackage[packageName]?.toList() } ?: return
        for (listener in targets) {
            listener.onAppLockEnabledChanged(enabled)
        }
    }

    /**
     * Enables or disables App Lock for the given application.
     *
     * @return true if the operation succeeded, false otherwise.
     */
    fun setPackageAppLockEnabled(app: ApplicationInfo, enabled: Boolean): Boolean {
        return try {
            logDebug("setPackageAppLockEnabled: ${app.packageName} = $enabled")
            packageManager.setPackageAppLockEnabled(app.packageName, enabled)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to setAppLockEnabled for ${app.packageName}", e)
            false
        }
    }

    /**
     * Returns a flow of recent apps mapping for the specified user flow. The map keys are package
     * names, and values are last used timestamps (in milliseconds) within the last [DAYS_TO_CHECK]
     * days.
     *
     * Used to sort the applications by recency.
     */
    fun getRecentAppsFlow(userIdFlow: Flow<Int>): Flow<Map<String, Long>> =
        userIdFlow.map { userId ->
            val now = System.currentTimeMillis()
            val manager =
                context
                    .createContextAsUser(UserHandle.of(userId), /* flags= */ 0)
                    .getSystemService(UsageStatsManager::class.java)
            if (manager == null) {
                Log.e(TAG, "Failed to get UsageStatsManager")
                return@map emptyMap()
            }
            val stats =
                manager.queryAndAggregateUsageStats(
                    now - DateUtils.DAY_IN_MILLIS * DAYS_TO_CHECK,
                    now,
                )
            logDebug("getRecentApps for user $userId: loaded stats count = ${stats?.size ?: 0}")
            stats?.mapValues { it.value.lastTimeUsed } ?: emptyMap()
        }

    private fun logDebug(msg: String) {
        if (DEBUG) {
            Log.d(TAG, msg)
        }
    }

    companion object {
        private const val TAG = "AppLockRepository"
        private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)
        private const val DAYS_TO_CHECK = 1L
    }
}
