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

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.android.internal.app.AppLockActivity
import com.android.internal.app.AppLockPermissionReviewActivity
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Preference controller for the list of apps displayed on the App Lock settings page.
 *
 * This controller manages a list of up to [SHOW_APP_COUNT] apps and a "See all apps" preference
 * that displays the total count of apps supporting App Lock or having App Lock enabled.
 *
 * ### App Collection & Sorting:
 * 1. **Recent Apps:** It first attempts to load recently used apps using
 *    [RecentAppStatsWithAppLockMixin]. These are sorted such that **App Lock enabled apps are
 *    prioritized at the top**, followed by App Lock disabled apps, both sub-sorted by their last
 *    usage time (descending).
 * 2. **Fallback:** If there are fewer than [SHOW_APP_COUNT] recent apps, it fills the remaining
 *    slots with other installed apps that support App Lock or have App Lock enabled.
 *
 * ### UI Stability:
 * To avoid a jarring user experience, the list of apps is **kept stable while the user is actively
 * viewing the screen**. Toggling the App Lock state of an app (either by the user clicking the
 * switch or via background package monitor updates) changes its preference checked state but does
 * not trigger a re-sorting or rebuilding of the list immediately. Re-sorting only occurs when the
 * fragment is restarted (e.g., when navigating away and returning to the page).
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
        get() = keyguardManager?.isDeviceSecure(mContext.userId) ?: false

    // Map of preference key ([APP_LOCK_PREFIX] + packageName) to preference. The key is defined by
    // getAppLockPreferenceKey() method.
    private val appPreferences = mutableMapOf<String, SwitchPreferenceCompat>()
    private val displayableAppFilter = AppLockDisplayableAppFilter()
    private val appComparator = AppLockAppComparator()
    @VisibleForTesting internal var recentsUsageMapDeferred: Deferred<Map<String, Long>>? = null
    @VisibleForTesting internal var coroutineScope: CoroutineScope? = null

    internal var packageMonitor: PackageMonitor? = null
    private val sessionCallbacks = AppSessionCallbacks()
    private var session: ApplicationsState.Session? = null

    private var appsCategory: PreferenceCategory? = null
    private var seeAllPref: Preference? = null
    private var zeroStatePref: ZeroStatePreference? = null
    private var hasPaused = false

    /**
     * A reference to the [ActivityResultLauncher] registered in [AppLockFragment] used to start the
     * [AppLockPermissionReviewActivity].
     */
    private var permissionReviewLauncher: ActivityResultLauncher<Intent>? = null
    private val displayedApps = mutableListOf<ApplicationsState.AppEntry>()
    internal var pendingAppLockEnablement: PendingAppLockEnablement? = null
    internal var initialPackageOrder: List<String>? = null

    /**
     * Whether the app list has completed its initial load. The setter is private to ensure this
     * state is only modified internally by the controller.
     */
    var isLoaded = false
        private set

    /** Listener to monitor the loading state of the app list. */
    interface Listener {
        /** Called when the app list is loaded and ready to be displayed. */
        fun onAppListLoaded()
    }

    /** Listener for app list loading events. */
    var listener: Listener? = null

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
                var activityContext = mContext
                while (activityContext is ContextWrapper && activityContext !is Activity) {
                    activityContext = activityContext.baseContext
                }
                val activity = activityContext as? Activity
                val isChangingConfig = activity?.isChangingConfigurations ?: false
                if (!isChangingConfig) {
                    synchronized(displayedApps) { displayedApps.clear() }
                    isLoaded = false
                    recentsUsageMapDeferred?.cancel()
                    recentsUsageMapDeferred = null
                }
            }
            Lifecycle.Event.ON_DESTROY -> {
                appPreferences.clear()
                synchronized(displayedApps) { displayedApps.clear() }
                permissionReviewLauncher = null
                coroutineScope = null
                session = null
                recentsUsageMapDeferred?.cancel()
                recentsUsageMapDeferred = null
                // Note: session is automatically destroyed by its own lifecycle observer.
            }
            else -> {}
        }
    }

    /** Returns the ordered list of package names currently displayed in the UI cache. */
    fun getDisplayedPackageOrder(): List<String> {
        return synchronized(displayedApps) { displayedApps.mapNotNull { it.info?.packageName } }
    }

    /**
     * Sets the launcher used to start [AppLockPermissionReviewActivity] for result when the user
     * attempts to enable App Lock on an application requiring permission review.
     *
     * This method is called by the parent fragment ([AppLockFragment]) during initialization or
     * when it is recreated.
     */
    fun setPermissionReviewLauncher(launcher: ActivityResultLauncher<Intent>) {
        permissionReviewLauncher = launcher
    }

    /**
     * Handles the permission review result from [AppLockPermissionReviewActivity].
     *
     * This method is called by the parent fragment ([AppLockFragment]) when the permission review
     * flow finishes. If the user confirms the permission review ([Activity.RESULT_OK]), this method
     * proceeds to enable App Lock for the pending package and updates the preference toggle state
     * accordingly. If the review is cancelled, the pending package state is cleared without
     * enabling App Lock.
     */
    internal fun onPermissionReviewResult(resultCode: Int, packageNameFromResult: String? = null) {
        val pendingAppLockEnablement = this.pendingAppLockEnablement
        // Prefer the package name returned in the result Intent over pendingAppLockEnablement
        // to prevent race conditions if multiple permission review flows were initiated rapidly.
        val packageName =
            packageNameFromResult?.takeIf { it.isNotEmpty() }
                ?: pendingAppLockEnablement?.packageName

        // Clear the pending state only if the review that just completed matches the pending
        // target.
        if (pendingAppLockEnablement?.packageName == packageName) {
            this.pendingAppLockEnablement = null
        }

        if (packageName != null && resultCode == Activity.RESULT_OK) {
            val success =
                mContext.packageManager.setPackageAppLockEnabled(packageName, /* enabled= */ true)
            if (success) {
                updateAppLockEnabledState(packageName, isEnabled = true)
            } else if (pendingAppLockEnablement?.packageName == packageName) {
                AppLockResultHelper.showEnablementFailureToast(
                    mContext,
                    pendingAppLockEnablement.packageLabel,
                )
            }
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
        if (coroutineScope == null) {
            coroutineScope = lifecycleOwner.lifecycleScope
        }
        if (recentsUsageMapDeferred == null) {
            recentsUsageMapDeferred = fetchRecentsUsageMapDeferred(coroutineScope!!)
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
        val deferred = recentsUsageMapDeferred
        if (deferred != null) {
            coroutineScope?.launch {
                val map = deferred.await()
                appComparator.recentsUsageMap = map
                session?.rebuild(displayableAppFilter, appComparator, /* foreground= */ false)
            }
        } else {
            session?.rebuild(displayableAppFilter, appComparator, /* foreground= */ false)
        }
    }

    @WorkerThread
    private fun resolveDisplayableApps(
        sortedApps: List<ApplicationsState.AppEntry>
    ): List<ApplicationsState.AppEntry> {
        val isCacheNotEmpty = synchronized(displayedApps) { displayedApps.isNotEmpty() }
        if (isCacheNotEmpty) {
            return refreshDisplayedApps(sortedApps)
        }

        // If restoring from a configuration change (e.g., rotation), reconstruct displayedApps
        // matching the exact pre-rotation order to maintain visual stability.
        val restoredOrder = initialPackageOrder
        if (restoredOrder != null && sortedApps.isNotEmpty()) {
            val appsByPackageName = sortedApps.associateBy { it.info?.packageName }
            val restoredApps = restoredOrder.mapNotNull { appsByPackageName[it] }
            if (restoredApps.isNotEmpty()) {
                synchronized(displayedApps) {
                    displayedApps.clear()
                    displayedApps.addAll(restoredApps)
                }
                initialPackageOrder = null
                return restoredApps
            }
            initialPackageOrder = null
        }

        val appsToDisplay = sortedApps.take(SHOW_APP_COUNT)

        synchronized(displayedApps) {
            displayedApps.clear()
            displayedApps.addAll(appsToDisplay)
        }
        return appsToDisplay
    }

    /**
     * Refreshes the cached list of [displayedApps] with updated [ApplicationsState.AppEntry]
     * instances during session rebuilds. This ensures icons, labels, and App Lock states are kept
     * up-to-date while preserving the UI stability and visual order.
     */
    @WorkerThread
    private fun refreshDisplayedApps(
        sortedApps: List<ApplicationsState.AppEntry>
    ): List<ApplicationsState.AppEntry> {
        val appsByPackageName = sortedApps.associateBy { it.info?.packageName }
        val updatedDisplayedApps = mutableListOf<ApplicationsState.AppEntry>()
        synchronized(displayedApps) {
            for (displayedApp in displayedApps) {
                val packageName = displayedApp.info?.packageName ?: continue
                val newEntry = appsByPackageName[packageName]
                if (newEntry != null && displayableAppFilter.filterApp(newEntry)) {
                    updatedDisplayedApps.add(newEntry)
                }
            }
            displayedApps.clear()
            displayedApps.addAll(updatedDisplayedApps)
            return ArrayList(displayedApps)
        }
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
        shouldSyncState: Boolean = false,
    ) {
        hideUi()
        if (!isDeviceSecure) {
            logDebug("displayAppsAndShowCategory: device is insecure, skipping display")
            return
        }
        bindAppPreferences(appsList, totalAppCount, shouldSyncState)
        val isEmpty = appsList.isEmpty()
        zeroStatePref?.isVisible = isEmpty
        appsCategory?.isVisible = !isEmpty
        isLoaded = true
        listener?.onAppListLoaded()
    }

    @MainThread
    private fun bindAppPreferences(
        apps: List<ApplicationsState.AppEntry>,
        totalAppCount: Int,
        shouldSyncState: Boolean = false,
    ) {
        val category = appsCategory ?: return

        // Step 1: Remove obsolete preferences from the category or clear the category container if
        // the package display order has changed to maintain UI stability and proper rounded
        // corners.
        val activeKeys = apps.map { getAppLockPreferenceKey(it.info.packageName) }.toSet()

        if (isCategoryOrderSame(apps)) {
            // Selectively remove preferences from the category that are no longer in the active
            // list.
            val obsoletePrefs = mutableListOf<Preference>()
            for (i in 0 until category.preferenceCount) {
                val pref = category.getPreference(i)
                if (pref != seeAllPref && !activeKeys.contains(pref.key)) {
                    obsoletePrefs.add(pref)
                }
            }
            obsoletePrefs.forEach { category.removePreference(it) }
        } else {
            // Clear all preferences from the category container to force a full rebuild and correct
            // rounded corners.
            category.removeAll()
        }
        appPreferences.keys.retainAll(activeKeys)

        // Step 2: Build, update, and add preference for each app in the list.
        // For preferences already in the category, addPreference() acts as an efficient no-op.
        var showAppsCount = 0
        for (app in apps) {
            val pref = getOrCreateAppPreference(app, order = showAppsCount++, shouldSyncState)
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
        shouldSyncState: Boolean = false,
    ): SwitchPreferenceCompat {
        val packageName = entry.info.packageName
        val key = getAppLockPreferenceKey(packageName)
        var pref = appPreferences[key]
        if (pref == null) {
            // Create a new preference if it doesn't exist in the cache yet.
            pref =
                SwitchPreferenceCompat(mContext).apply {
                    this.key = key
                    // Only initialize isChecked on first creation. Subsequent state changes are
                    // actively managed by PackageMonitor and onPermissionReviewResult.
                    this.isChecked = entry.info.isAppLockEnabled
                    this.setOnPreferenceChangeListener { _, newValue ->
                        handlePreferenceChange(
                            packageName,
                            entry.label?.toString() ?: packageName,
                            newValue as Boolean,
                        )
                    }
                }
            appPreferences[key] = pref
        } else if (shouldSyncState) {
            // When returning to the page, synchronize the cached preference switch state
            // with the actual system state to prevent displaying stale states.
            if (pref.isChecked != entry.info.isAppLockEnabled) {
                pref.isChecked = entry.info.isAppLockEnabled
            }
        }

        // Bind app title and badged icon.
        pref.title = entry.label
        pref.icon = Utils.getBadgedIcon(mContext, entry.info)

        // Update the visual order.
        pref.order = order

        return pref
    }

    /**
     * Returns whether the preferences in [appsCategory] match the package order of the [apps] list.
     */
    private fun isCategoryOrderSame(apps: List<ApplicationsState.AppEntry>): Boolean {
        val category = appsCategory ?: return false
        var appIndex = 0
        val appsSize = apps.size

        for (i in 0 until category.preferenceCount) {
            val pref = category.getPreference(i)
            if (pref == seeAllPref) continue

            if (appIndex >= appsSize) return false

            val expectedKey = getAppLockPreferenceKey(apps[appIndex].info.packageName)
            if (pref.key != expectedKey) return false

            appIndex++
        }

        return appIndex == appsSize
    }

    private fun handlePreferenceChange(
        packageName: String,
        packageLabel: String,
        isChecked: Boolean,
    ): Boolean {
        val reviewType =
            if (isChecked) {
                AppLockActivity.getPermissionReviewType(mContext, packageName)
            } else {
                AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID
            }

        if (reviewType == AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID) {
            val success = mContext.packageManager.setPackageAppLockEnabled(packageName, isChecked)
            if (!success) {
                if (isChecked) {
                    AppLockResultHelper.showEnablementFailureToast(mContext, packageLabel)
                } else {
                    // A failed disablement of App Lock is not reported, as this state is considered
                    // impossible and indicates an implementation error.
                    Log.w(TAG, "Failed to disable App Lock for $packageName, which should not be"
                            + " possible.")
                }
            }
            return success
        }

        // Permission review required.
        pendingAppLockEnablement = PendingAppLockEnablement(packageName, packageLabel)
        val intent =
            AppLockPermissionReviewActivity.createIntent(
                packageName,
                reviewType,
                /* shouldFinishWithAffinity= */ false,
            )
        permissionReviewLauncher?.launch(intent)
        return false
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
     * Filter to include app entries that support App Lock or currently have App Lock enabled.
     *
     * Apps that currently have App Lock enabled are included even if they are no longer supported
     * (e.g. apps that become headless or OEM-exempt after a system update) to ensure users always
     * have a way to disable App Lock for them. Once disabled, they will not be displayed on
     * subsequent visits.
     */
    private class AppLockDisplayableAppFilter : ApplicationsState.AppFilter {
        override fun init() {}

        override fun filterApp(entry: ApplicationsState.AppEntry): Boolean {
            return entry.info != null &&
                (entry.info.isAppLockSupported || entry.info.isAppLockEnabled)
        }
    }

    /**
     * Comparator to sort apps: prioritizing App Lock enabled apps first, followed by recently used
     * apps (in descending order of last usage time), and finally sorting alphabetically as a
     * fallback.
     */
    internal class AppLockAppComparator : Comparator<ApplicationsState.AppEntry> {
        @Volatile var recentsUsageMap: Map<String, Long> = emptyMap()

        override fun compare(
            app1: ApplicationsState.AppEntry,
            app2: ApplicationsState.AppEntry,
        ): Int {
            val enabled1 = app1.info?.isAppLockEnabled ?: false
            val enabled2 = app2.info?.isAppLockEnabled ?: false
            if (enabled1 != enabled2) {
                return if (enabled1) -1 else 1
            }

            val lastTimeUsed1 = recentsUsageMap[app1.info?.packageName] ?: 0L
            val lastTimeUsed2 = recentsUsageMap[app2.info?.packageName] ?: 0L
            if (lastTimeUsed1 != lastTimeUsed2) {
                return if (lastTimeUsed1 > lastTimeUsed2) -1 else 1
            }

            return ApplicationsState.ALPHA_COMPARATOR.compare(app1, app2)
        }
    }

    /**
     * Callbacks from [ApplicationsState] to monitor loading and rebuilding of app entries.
     *
     * We only react to [ApplicationsState.Callbacks.onLoadEntriesCompleted] to trigger the initial
     * rebuild, [ApplicationsState.Callbacks.onRebuildComplete] to display the loaded apps, and
     * [ApplicationsState.Callbacks.onPackageListChanged] to clear the [displayedApps] cache so that
     * newly installed or uninstalled packages are immediately reflected in the list. Other changes
     * (like icons, sizes, or launcher info) are ignored here as the list of up to [SHOW_APP_COUNT]
     * apps remains stable while the user is actively viewing this page.
     */
    private inner class AppSessionCallbacks : ApplicationsState.Callbacks {
        override fun onRebuildComplete(apps: ArrayList<ApplicationsState.AppEntry>?) {
            logDebug("onRebuildComplete: apps count = ${apps?.size ?: 0}")
            if (!isDeviceSecure) {
                logDebug("onRebuildComplete: device is insecure, skipping rebuild processing")
                return
            }
            backgroundExecutor.execute {
                val isFreshLoad = synchronized(displayedApps) { displayedApps.isEmpty() }
                val displayApps = resolveDisplayableApps(apps ?: emptyList())
                val totalAppCount = apps?.size ?: 0
                ThreadUtils.postOnMainThread {
                    displayAppsAndShowCategory(displayApps, totalAppCount, isFreshLoad)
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

        override fun onPackageListChanged() {
            synchronized(displayedApps) { displayedApps.clear() }
        }
    }

    private fun fetchRecentsUsageMapDeferred(scope: CoroutineScope): Deferred<Map<String, Long>> {
        return scope.async(backgroundExecutor.asCoroutineDispatcher()) {
            try {
                val recentAppStatsMixin =
                    RecentAppStatsWithAppLockMixin(mContext, SHOW_APP_COUNT, applicationsState)
                recentAppStatsMixin.loadDisplayableRecentApps(SHOW_APP_COUNT)
                recentAppStatsMixin.recentApps.associate {
                    it.mUsageStats.packageName to it.mUsageStats.lastTimeUsed
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Failed to load recent app stats", e)
                emptyMap()
            }
        }
    }

    @VisibleForTesting
    fun reloadRecentsUsageStats() {
        val scope =
            coroutineScope
                ?: throw IllegalStateException(
                    "CoroutineScope is not initialized. Make sure ON_START has been called."
                )
        recentsUsageMapDeferred?.cancel()
        recentsUsageMapDeferred = fetchRecentsUsageMapDeferred(scope)
    }

    private fun getAppLockPreferenceKey(packageName: String): String {
        return APP_LOCK_PREFIX + packageName
    }

    private fun logDebug(msg: String) {
        if (DEBUG) {
            Log.d(TAG, msg)
        }
    }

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
