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

package com.android.settings.safetycenter.ui.applock

import android.app.Application
import android.app.usage.UsageStats
import android.content.Context
import android.os.Build
import android.util.Log
import com.android.settings.applications.RecentAppStatsMixin
import com.android.settingslib.applications.ApplicationsState

/**
 * A helper class that loads recent app data, filtered and sorted specifically for the App Lock
 * settings page. It prioritizes apps that have App Lock enabled.
 */
class RecentAppStatsWithAppLockMixin
@JvmOverloads
constructor(
    context: Context,
    maximumApps: Int,
    applicationsState: ApplicationsState =
        ApplicationsState.getInstance(context.applicationContext as Application),
) : RecentAppStatsMixin(context, maximumApps, /* excludeProfiles= */ true, applicationsState) {

    /**
     * Returns a comparator that sorts recent apps by prioritizing App Lock enabled apps first, and
     * then sub-sorting them by their last usage time in descending order (most recently used
     * first).
     */
    override fun getComparator(): Comparator<UsageStatsWrapper> {
        return compareByDescending<UsageStatsWrapper> { wrapper ->
                wrapper.mUsageStats.packageName?.let { packageName ->
                    mApplicationsState
                        .getEntry(packageName, wrapper.mUserId)
                        ?.info
                        ?.isAppLockEnabled ?: false
                } ?: false
            }
            .thenByDescending { it.mUsageStats.lastTimeUsed }
    }

    override fun shouldIncludePkgInRecents(stat: UsageStats, userId: Int): Boolean {
        val appEntry = mApplicationsState.getEntry(stat.packageName, userId)
        // Apps that currently have App Lock enabled are included even if they are no longer
        // supported (e.g. apps that become headless or OEM-exempt after a system update) to ensure
        // users always have a way to disable App Lock for them.
        val isSupportedOrEnabled =
            appEntry?.info?.let { it.isAppLockSupported || it.isAppLockEnabled } ?: false
        if (DEBUG) {
            Log.d(
                TAG,
                "shouldIncludePkgInRecents: pkg = ${stat.packageName}, " +
                    "isSupportedOrEnabled = $isSupportedOrEnabled",
            )
        }
        return isSupportedOrEnabled && super.shouldIncludePkgInRecents(stat, userId)
    }

    companion object {
        private const val TAG = "RecentAppStatsALMixin"
        private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)
    }
}
