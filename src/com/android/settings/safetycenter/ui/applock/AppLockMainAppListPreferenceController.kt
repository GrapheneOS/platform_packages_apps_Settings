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
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.UserHandle
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.android.internal.content.PackageMonitor
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.spa.SpaActivity.Companion.startSpaActivity
import com.android.settings.spa.applock.AppLockAuthTracker
import com.android.settings.spa.applock.AppLockPageProvider
import com.android.settingslib.Utils
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.utils.StringUtil
import com.android.settingslib.utils.ThreadUtils
import com.android.settingslib.widget.ZeroStatePreference
import java.util.concurrent.Executor

/**
 * Preference controller for the list of apps displayed on the App Lock settings page.
 *
 * This controller manages a list of up to [SHOW_APP_COUNT] apps and a "See all apps" preference
 * that displays the total count of apps supporting App Lock.
 *
 * ### App Collection & Sorting:
 * 1. **Recent Apps:** It first attempts to load recently used apps using
 *    [RecentAppStatsWithAppLockMixin]. These are sorted such that **App Lock enabled apps are
 *    prioritized at the top**, followed by App Lock disabled apps, both sub-sorted by their last
 *    usage time (descending).
 * 2. **Fallback:** If there are fewer than [SHOW_APP_COUNT] recent apps, it fills the remaining
 *    slots with other installed apps that support App Lock.
 *
 * ### UI Stability:
 * To avoid a jarring user experience, the list of apps is **kept stable while the user is actively
 * viewing the screen**. Toggling the App Lock state of an app (either by the user clicking the
 * switch or via background package monitor updates) changes its preference checked state but does
 * not trigger a re-sorting or rebuilding of the list immediately. Re-sorting only occurs when the
 * fragment is restarted (e.g., when navigating away and returning to the page) or on configuration
 * changes (such as screen rotations).
 */
class AppLockMainAppListPreferenceController
@JvmOverloads
constructor(
    context: Context,
    preferenceKey: String,
    private val applicationsState: ApplicationsState =
        ApplicationsState.getInstance(context.applicationContext as Application),
    private val backgroundExecutor: Executor = Executor { runnable ->
        ThreadUtils.postOnBackgroundThread(runnable)
    },
) : BasePreferenceController(context, preferenceKey), LifecycleEventObserver {

    private val keyguardManager by lazy { mContext.getSystemService(KeyguardManager::class.java) }

    private val isDeviceSecure: Boolean
        get() = keyguardManager?.isDeviceSecure(UserHandle.myUserId()) ?: false

    // Map of preference key ([APP_LOCK_PREFIX] + packageName) to preference. The key is defined by
    // getAppLockPreferenceKey() method.
    private val appPreferences = mutableMapOf<String, SwitchPreferenceCompat>()
    private val supportedAppFilter = AppLockSupportedAppFilter()
    private val enabledAndAlphaComparator = AppLockEnabledAndAlphaComparator()

    internal var packageMonitor: PackageMonitor? = null
    private val sessionCallbacks = AppSessionCallbacks()
    private var session: ApplicationsState.Session? = null

    private var appsCategory: PreferenceCategory? = null
    private var seeAllPref: Preference? = null
    private var zeroStatePref: ZeroStatePreference? = null
    private var hasPaused = false

    override fun getAvailabilityStatus(): Int = AVAILABLE_UNSEARCHABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        appsCategory = screen.findPreference(KEY_APPS_CATEGORY)
        seeAllPref = screen.findPreference(KEY_SEE_ALL_PREF)
        seeAllPref?.setOnPreferenceClickListener {
            AppLockAuthTracker.isTransitioningToSpa = true
            mContext.startSpaActivity(AppLockPageProvider.name)
            true
        }
        zeroStatePref = screen.findPreference(KEY_ZERO_STATE_PREF)
        hideUi()
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_START -> {
                logDebug("onStateChanged: ON_START")
                updateSecurityState(source, "onStateChanged: ON_START", shouldRefresh = false)
            }
            Lifecycle.Event.ON_RESUME -> {
                logDebug("onStateChanged: ON_RESUME")
                if (hasPaused) {
                    updateSecurityState(source, "onStateChanged: ON_RESUME", shouldRefresh = true)
                    hasPaused = false
                }
            }
            Lifecycle.Event.ON_PAUSE -> {
                logDebug("onStateChanged: ON_PAUSE")
                hasPaused = true
            }
            Lifecycle.Event.ON_STOP -> {
                logDebug("onStateChanged: ON_STOP")
                unregisterPackageMonitor()
            }
            Lifecycle.Event.ON_DESTROY -> {
                appPreferences.clear()
                // Note: session is automatically destroyed by its own lifecycle observer.
            }
            else -> {}
        }
    }

    private fun updateSecurityState(
        lifecycleOwner: LifecycleOwner,
        logMsg: String,
        shouldRefresh: Boolean,
    ) {
        if (isDeviceSecure) {
            initializeIfNeeded(lifecycleOwner)
            if (shouldRefresh) {
                refreshUi()
            }
        } else {
            logDebug("$logMsg: device is insecure, hiding UI")
            hideUi()
            unregisterPackageMonitor()
            destroySession()
        }
    }

    private fun initializeIfNeeded(lifecycleOwner: LifecycleOwner) {
        logDebug("initializeIfNeeded called")
        if (packageMonitor == null) {
            packageMonitor =
                AppLockPackageMonitor().apply { register(mContext, mContext.mainLooper, false) }
        }
        if (session == null) {
            session = applicationsState.newSession(sessionCallbacks, lifecycleOwner.lifecycle)
        }
    }

    private fun unregisterPackageMonitor() {
        logDebug("unregisterPackageMonitor called")
        packageMonitor?.unregister()
        packageMonitor = null
    }

    private fun destroySession() {
        logDebug("destroySession called")
        // Manually destroy the session to remove it from ApplicationsState's active sessions.
        // This is necessary when we want to stop the session early (e.g. device becomes insecure)
        // before the lifecycle owner is destroyed.
        session?.onDestroy()
        session = null
    }

    private fun refreshUi() {
        logDebug("refreshUi called")
        if (!isDeviceSecure) {
            logDebug("refreshUi: device is insecure, skipping rebuild")
            return
        }
        session?.rebuild(supportedAppFilter, enabledAndAlphaComparator, /* foreground= */ false)
    }

    @WorkerThread
    private fun loadAndFilterApps(
        apps: List<ApplicationsState.AppEntry>
    ): List<ApplicationsState.AppEntry> {
        // Step 1: Load recently used apps that support App Lock.
        val recentAppStatsMixin = RecentAppStatsWithAppLockMixin(mContext, SHOW_APP_COUNT)
        recentAppStatsMixin.loadDisplayableRecentApps(SHOW_APP_COUNT)
        val loadedRecentApps = recentAppStatsMixin.recentApps
        logDebug("loadAndFilterApps: loadedRecentApps count = ${loadedRecentApps.size}")

        val displayAppsList = mutableListOf<ApplicationsState.AppEntry>()
        // Set of package names of apps already added to the display list, used to prevent duplicate
        // entries when filling the remaining slots with fallback apps.
        val recentKeys = mutableSetOf<String>()

        // Step 2: Add recently used apps to the display list. App Lock is only supported for the
        // primary user/profile, so we only fetch entries for the current user (profiles like work
        // profile are not supported yet).
        val myUserId = UserHandle.myUserId()
        for (statsWrapper in loadedRecentApps) {
            val pkgName = statsWrapper.mUsageStats.packageName
            val appEntry = applicationsState.getEntry(pkgName, myUserId) ?: continue
            if (appEntry.info?.isAppLockSupported != true) continue
            displayAppsList.add(appEntry)
            recentKeys.add(pkgName)
        }

        // Step 3: Fallback if we have fewer than [SHOW_APP_COUNT] recent apps. We fill the
        // remaining slots with other installed apps supporting App Lock (passed in apps list,
        // sorted by App Lock enabled state and alphabetically).
        if (displayAppsList.size < SHOW_APP_COUNT) {
            for (entry in apps) {
                val info = entry.info ?: continue
                if (!info.isAppLockSupported) continue
                val pkgName = info.packageName
                // Avoid adding duplicates of apps already added from recents.
                if (pkgName !in recentKeys) {
                    displayAppsList.add(entry)
                    recentKeys.add(pkgName)
                    if (displayAppsList.size >= SHOW_APP_COUNT) {
                        break
                    }
                }
            }
        }

        // Step 4: Sort the final selected apps to ensure App Lock enabled apps are always at the
        // top, sub-sorted by recency (most recent first), and alphabetically for fallbacks.
        val recentsUsageMap =
            loadedRecentApps.associate { it.mUsageStats.packageName to it.mUsageStats.lastTimeUsed }
        return displayAppsList.sortedWith(
            compareByDescending<ApplicationsState.AppEntry> { it.info.isAppLockEnabled }
                .thenByDescending { recentsUsageMap[it.info.packageName] ?: 0L }
                .then(ApplicationsState.ALPHA_COMPARATOR)
        )
    }

    private fun hideUi() {
        appsCategory?.isVisible = false
        zeroStatePref?.isVisible = false
        seeAllPref?.isVisible = false
    }

    @MainThread
    private fun displayAppsAndShowCategory(
        appsList: List<ApplicationsState.AppEntry>,
        totalAppCount: Int,
    ) {
        hideUi()
        if (!isDeviceSecure) {
            logDebug("displayAppsAndShowCategory: device is insecure, skipping display")
            return
        }
        bindAppPreferences(appsList, totalAppCount)
        val isEmpty = appsList.isEmpty()
        zeroStatePref?.isVisible = isEmpty
        appsCategory?.isVisible = !isEmpty
    }

    @MainThread
    private fun bindAppPreferences(apps: List<ApplicationsState.AppEntry>, totalAppCount: Int) {
        val category = appsCategory ?: return

        // Step 1: Remove preferences for packages that are no longer in the active list from the
        // cache.
        val activeKeys = apps.map { getAppLockPreferenceKey(it.info.packageName) }.toSet()
        appPreferences.keys.retainAll(activeKeys)

        // Step 1.1: Clear all preferences from the category container to force a full rebuild and
        // correct rounded corners.
        category.removeAll()

        // Step 2: Build, update, and add preference for each app in the list.
        var showAppsCount = 0
        for (app in apps) {
            val pref = getOrCreateAppPreference(app, order = showAppsCount++)
            category.addPreference(pref)
        }

        // Step 3: Add the "See all apps" preference at the bottom if total count exceeds the show
        // count.
        val seeAllPrefLocal = seeAllPref ?: return

        if (totalAppCount <= SHOW_APP_COUNT) {
            seeAllPrefLocal.isVisible = false
            return
        }

        seeAllPrefLocal.apply {
            order = showAppsCount
            title =
                StringUtil.getIcuPluralsString(mContext, totalAppCount, R.string.see_all_apps_title)
            isVisible = true
            category.addPreference(this)
        }
    }

    @MainThread
    private fun getOrCreateAppPreference(
        entry: ApplicationsState.AppEntry,
        order: Int,
    ): SwitchPreferenceCompat {
        val packageName = entry.info.packageName
        val key = getAppLockPreferenceKey(packageName)
        var pref = appPreferences[key]
        if (pref == null) {
            // Create a new preference if it doesn't exist in the cache yet.
            pref =
                SwitchPreferenceCompat(mContext).apply {
                    this.key = key
                    this.title = entry.label
                    this.setOnPreferenceChangeListener { _, newValue ->
                        val isChecked = newValue as Boolean
                        mContext.packageManager.setPackageAppLockEnabled(packageName, isChecked)
                        true
                    }
                }
            appPreferences[key] = pref
        }

        // Bind badged app icon.
        pref.icon = Utils.getBadgedIcon(mContext, entry.info)

        // Update the visual order and the switch state.
        pref.order = order
        pref.isChecked = entry.info.isAppLockEnabled

        return pref
    }

    @MainThread
    private fun updateAppLockEnabledState(packageName: String, isEnabled: Boolean) {
        val key = getAppLockPreferenceKey(packageName)
        appPreferences[key]?.let { pref ->
            if (pref.isChecked != isEnabled) {
                pref.isChecked = isEnabled
            }
        }
    }

    /**
     * Listens to App Lock state changes to update the toggles dynamically in case the user changes
     * the state outside of this settings page (e.g., from the launcher in split-screen mode) while
     * the page is visible.
     */
    private inner class AppLockPackageMonitor : PackageMonitor() {
        override fun onPackageAppLockEnabled(packageName: String) {
            updateAppLockEnabledState(packageName, isEnabled = true)
        }

        override fun onPackageAppLockDisabled(packageName: String) {
            updateAppLockEnabledState(packageName, isEnabled = false)
        }
    }

    /**
     * Filter to only include app entries that support App Lock and are not hidden system modules.
     */
    private class AppLockSupportedAppFilter : ApplicationsState.AppFilter {
        override fun init() {}

        override fun filterApp(entry: ApplicationsState.AppEntry): Boolean {
            return entry.info != null && entry.info.isAppLockSupported
        }
    }

    /**
     * Comparator to sort fallback apps: prioritizing App Lock enabled apps first, and then sorting
     * them alphabetically by their label.
     */
    private class AppLockEnabledAndAlphaComparator : Comparator<ApplicationsState.AppEntry> {
        override fun compare(
            app1: ApplicationsState.AppEntry,
            app2: ApplicationsState.AppEntry,
        ): Int {
            val enabled1 = app1.info?.isAppLockEnabled ?: false
            val enabled2 = app2.info?.isAppLockEnabled ?: false
            return if (enabled1 != enabled2) {
                if (enabled1) -1 else 1
            } else {
                ApplicationsState.ALPHA_COMPARATOR.compare(app1, app2)
            }
        }
    }

    /**
     * Callbacks from [ApplicationsState] to monitor loading and rebuilding of app entries.
     *
     * We only react to [ApplicationsState.Callbacks.onLoadEntriesCompleted] to trigger the initial
     * rebuild, and [ApplicationsState.Callbacks.onRebuildComplete] to display the loaded apps.
     * Other changes (like package list, icons, sizes, or launcher info) are ignored here as the
     * list of up to [SHOW_APP_COUNT] apps remains stable while the user is actively viewing this
     * page.
     */
    private inner class AppSessionCallbacks : ApplicationsState.Callbacks {
        override fun onRebuildComplete(apps: ArrayList<ApplicationsState.AppEntry>?) {
            logDebug("onRebuildComplete: apps count = ${apps?.size ?: 0}")
            if (!isDeviceSecure) {
                logDebug("onRebuildComplete: device is insecure, skipping rebuild processing")
                return
            }
            backgroundExecutor.execute {
                val displayApps = loadAndFilterApps(apps ?: emptyList())
                val totalAppCount = apps?.size ?: 0
                ThreadUtils.postOnMainThread {
                    displayAppsAndShowCategory(displayApps, totalAppCount)
                }
            }
        }

        override fun onLoadEntriesCompleted() {
            logDebug("onLoadEntriesCompleted called")
            refreshUi()
        }

        override fun onPackageIconChanged() {}

        override fun onPackageSizeChanged(packageName: String?) {}

        override fun onAllSizesComputed() {}

        override fun onLauncherInfoChanged() {}

        override fun onRunningStateChanged(running: Boolean) {}

        override fun onPackageListChanged() {}
    }

    private fun getAppLockPreferenceKey(packageName: String): String {
        return APP_LOCK_PREFIX + packageName
    }

    private fun logDebug(msg: String) {
        if (DEBUG) {
            Log.d(TAG, msg)
        }
    }

    /**
     * Counter to calculate the total number of installed apps that support App Lock. It updates the
     * "See all apps" preference title with the formatted count once complete.
     */
    companion object {
        private const val TAG = "AppLockMainAppListCtrl"
        private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)

        internal const val APP_LOCK_PREFIX = "app_lock_"
        internal const val KEY_APPS_CATEGORY = "app_lock_apps_category"
        internal const val KEY_SEE_ALL_PREF = "app_lock_see_all_apps_pref"
        internal const val KEY_ZERO_STATE_PREF = "app_lock_zero_state"
        internal const val SHOW_APP_COUNT = 4
    }
}
