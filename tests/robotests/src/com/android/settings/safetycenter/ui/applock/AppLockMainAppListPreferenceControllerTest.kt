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
import android.app.KeyguardManager
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.android.internal.app.AppLockPermissionReviewActivity
import com.android.settings.spa.SpaActivity
import com.android.settings.spa.applock.AppLockAuthTracker
import com.android.settings.spa.applock.AppLockPageProvider
import com.android.settings.testutils.shadow.ShadowApplicationPackageManager
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.spa.framework.util.KEY_DESTINATION
import com.android.settingslib.widget.ZeroStatePreference
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.Executor
import kotlin.OptIn
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.anyBoolean
import org.mockito.Mockito.anyLong
import org.mockito.Mockito.anyString
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any as kotlinAny
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder
import org.robolectric.shadows.ShadowKeyguardManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowApplicationPackageManager::class, ShadowKeyguardManager::class])
class AppLockMainAppListPreferenceControllerTest {

    @Mock lateinit var mAppState: ApplicationsState
    @Mock lateinit var mPreferenceScreen: PreferenceScreen
    @Mock lateinit var mCategory: PreferenceCategory
    @Mock lateinit var mSeeAllPref: Preference
    private lateinit var mZeroStatePref: ZeroStatePreference
    @Mock lateinit var mSession: ApplicationsState.Session
    @Mock lateinit var mLauncher: ActivityResultLauncher<Intent>

    private lateinit var mShadowKeyguardManager: ShadowKeyguardManager
    private lateinit var mContext: Context
    private lateinit var mController: AppLockMainAppListPreferenceController
    private val mLifecycleOwner = TestLifecycleOwner()
    private val mMainExecutor = Executor { runnable -> runnable.run() }
    private lateinit var mSessionCallbacks: ApplicationsState.Callbacks
    private lateinit var mCloseable: AutoCloseable
    private lateinit var mScenario: ActivityScenario<FragmentActivity>

    private lateinit var mSpyPackageManager: PackageManager
    private lateinit var mShadowPackageManager: ShadowPackageManager
    @Mock lateinit var mUsageStatsManager: UsageStatsManager
    private val mUsageStatsList = mutableListOf<UsageStats>()
    private val mAllMockApps = mutableListOf<ApplicationsState.AppEntry>()

    @Before
    fun setUp() {
        mCloseable = MockitoAnnotations.openMocks(this)
        AppLockAuthTracker.resetForTesting()
        ShadowBinder.setCallingUid(Process.SYSTEM_UID)

        val appContext = ApplicationProvider.getApplicationContext<Context>()
        mShadowPackageManager = shadowOf(appContext.packageManager)
        mShadowPackageManager.addActivityIfNotPresent(
            ComponentName(appContext, FragmentActivity::class.java)
        )

        // Launch FragmentActivity to obtain a valid Context.
        mScenario = ActivityScenario.launch(FragmentActivity::class.java)
        var activity: FragmentActivity? = null
        mScenario.onActivity { act -> activity = act }
        val realActivity = assertNotNull(activity)

        // We spy on the real Activity context so we can override system services (like
        // PackageManager).
        mContext = spy(realActivity)
        mZeroStatePref = ZeroStatePreference(mContext)

        // Spy on the real PackageManager to stub package App Lock state mutations.
        val realPackageManager = realActivity.packageManager
        mSpyPackageManager = spy(realPackageManager)
        doReturn(true)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(anyString(), anyBoolean())
        doReturn(ResolveInfo())
            .whenever(mSpyPackageManager)
            .resolveActivityAsUser(any(), anyInt(), anyInt())
        doReturn(null)
            .whenever(mSpyPackageManager)
            .resolveActivity(any(), any<PackageManager.ResolveInfoFlags>())
        doReturn(mSpyPackageManager).whenever(mContext).packageManager

        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenReturn(mUsageStatsList)
        doReturn(mUsageStatsManager)
            .whenever(mContext)
            .getSystemService(Context.USAGE_STATS_SERVICE)

        val keyguardManager = mContext.getSystemService(KeyguardManager::class.java)
        mShadowKeyguardManager = shadowOf(keyguardManager)
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)

        mAllMockApps.clear()
        mUsageStatsList.clear()

        whenever(mAppState.newSession(any(), any())).thenAnswer { invocation ->
            mSessionCallbacks = invocation.getArgument(0)
            mSession
        }

        whenever(mSession.rebuild(any(), any(), anyBoolean())).thenAnswer { invocation ->
            val filter = invocation.getArgument<ApplicationsState.AppFilter>(0)
            val comparator = invocation.getArgument<Comparator<ApplicationsState.AppEntry>>(1)
            val filtered = mAllMockApps.filter { filter.filterApp(it) }
            val sorted = filtered.sortedWith(comparator)
            mSessionCallbacks.onRebuildComplete(ArrayList(sorted))
            null
        }

        whenever(
                mPreferenceScreen.findPreference<PreferenceCategory>(
                    eq(AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY)
                )
            )
            .thenReturn(mCategory)
        whenever(
                mPreferenceScreen.findPreference<Preference>(
                    eq(AppLockMainAppListPreferenceController.KEY_SEE_ALL_PREF)
                )
            )
            .thenReturn(mSeeAllPref)
        whenever(
                mPreferenceScreen.findPreference<Preference>(
                    eq(AppLockMainAppListPreferenceController.KEY_ZERO_STATE_PREF)
                )
            )
            .thenReturn(mZeroStatePref)
        whenever(mCategory.context).thenReturn(mContext)

        mController =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        mController.displayPreference(mPreferenceScreen)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)

        // Clear invocations from setUp lifecycle (displayPreference registration)
        clearInvocations(mCategory, mSeeAllPref)
    }

    @After
    fun tearDown() {
        AppLockAuthTracker.resetForTesting()
        if (::mScenario.isInitialized) {
            mScenario.close()
        }
        if (::mCloseable.isInitialized) {
            mCloseable.close()
        }
    }

    @Test
    fun displayPreference_initialState_isInvisible() {
        // Since setUp() cleared invocations, we call displayPreference again to capture its calls
        mController.displayPreference(mPreferenceScreen)

        verify(mCategory).isVisible = false
        verify(mSeeAllPref).isVisible = false
        assertThat(mZeroStatePref.isVisible).isFalse()
    }

    @Test
    fun onStart_deviceInsecure_doesNotRegisterMonitorOrSession() {
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mAppState)
        clearInvocations(mSpyPackageManager)

        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        controller.displayPreference(mPreferenceScreen)

        controller.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)

        verify(mSpyPackageManager, never()).registerPackageMonitorCallback(any(), anyInt())
        verify(mAppState, never()).newSession(any(), any())
        verify(mCategory, atLeastOnce()).isVisible = false
        verify(mSeeAllPref, atLeastOnce()).isVisible = false
        assertThat(mZeroStatePref.isVisible).isFalse()
    }

    @Test
    fun onStart_deviceSecure_registersMonitorAndSession() {
        verify(mSpyPackageManager).registerPackageMonitorCallback(any(), anyInt())
        verify(mAppState).newSession(any(), any())
    }

    @Test
    fun onResume_withoutPause_doesNotTriggerRebuild() {
        clearInvocations(mSession)

        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)

        verify(mSession, never()).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun onResume_afterPause_triggersRebuild() {
        val lifecycleOwner = mLifecycleOwner
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)
        clearInvocations(mSession)

        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_RESUME)

        verify(mSession).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun onResume_afterPause_deviceBecomesInsecure_hidesUi() {
        val lifecycleOwner = mLifecycleOwner

        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)

        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mSpyPackageManager)
        clearInvocations(mAppState)
        clearInvocations(mCategory)
        clearInvocations(mSeeAllPref)

        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_RESUME)

        verify(mCategory, atLeastOnce()).isVisible = false
        verify(mSeeAllPref, atLeastOnce()).isVisible = false
        assertThat(mZeroStatePref.isVisible).isFalse()
        verify(mSpyPackageManager).unregisterPackageMonitorCallback(any())
        verify(mSession).onDestroy()
    }

    @Test
    fun onResume_afterPause_deviceBecomesSecure_registersMonitorAndSession() {
        val lifecycleOwner = mLifecycleOwner

        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mSpyPackageManager)
        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        controller.displayPreference(mPreferenceScreen)

        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)
        verify(mSpyPackageManager, never()).registerPackageMonitorCallback(any(), anyInt())

        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)

        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        clearInvocations(mSpyPackageManager)
        clearInvocations(mAppState)

        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_RESUME)
        verify(mSpyPackageManager).registerPackageMonitorCallback(any(), anyInt())
        verify(mAppState).newSession(any(), any())
    }

    @Test
    fun displayApps_loadsAppsAndTogglesAppLockState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size).isEqualTo(2)
        verify(mCategory).isVisible = true
        assertThat(mZeroStatePref.isVisible).isFalse()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        val prefB =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_B
                }
            )

        assertThat(prefA.isChecked).isTrue()
        assertThat(prefB.isChecked).isFalse()

        assertNotNull(prefB.onPreferenceChangeListener).onPreferenceChange(prefB, true)
        verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_B, true)
    }

    @Test
    fun displayApps_includesSupportedOrEnabledApps() {
        setupMockApp("pkg.supported", isSupported = true, isEnabled = false)
        setupMockApp("pkg.unsupported", isSupported = false, isEnabled = false)
        setupMockApp("pkg.unsupported_enabled", isSupported = false, isEnabled = true)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size).isEqualTo(2)
        val packageNames = capturedPrefs.map {
            it.key.removePrefix(AppLockMainAppListPreferenceController.APP_LOCK_PREFIX)
        }
        assertThat(packageNames).containsExactly("pkg.supported", "pkg.unsupported_enabled")
    }

    @Test
    fun displayApps_emptyAppsList_showsZeroStateAndHidesCategory() {
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        verify(mCategory, never()).isVisible = true
        assertThat(mZeroStatePref.isVisible).isTrue()
    }

    @Test
    fun displayApps_moreThanMax_limitsToMax() {
        (1..5).forEach { setupMockApp("pkg.$it", isSupported = true, isEnabled = false) }

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size)
            .isEqualTo(AppLockMainAppListPreferenceController.SHOW_APP_COUNT)
    }

    @Test
    fun displayApps_sortsLockedAppsFirstThenAlphabetically() {
        // pkg.C (unlocked), pkg.A (locked), pkg.D (unlocked), pkg.B (locked)
        // Expected sorted order: pkg.A (locked), pkg.B (locked), pkg.C (unlocked), pkg.D (unlocked)
        setupMockApp("pkg.C", isSupported = true, isEnabled = false)
        setupMockApp("pkg.A", isSupported = true, isEnabled = true)
        setupMockApp("pkg.D", isSupported = true, isEnabled = false)
        setupMockApp("pkg.B", isSupported = true, isEnabled = true)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size).isEqualTo(4)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.A")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.B")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.C")
        assertThat(capturedPrefs[3].title).isEqualTo("pkg.D")
    }

    @Test
    fun displayApps_combinesRecentsAndFallbackAndLimitsToMax() {
        // Recents: R1 (locked), R2 (unlocked)
        setupMockApp("pkg.R1", isSupported = true, isEnabled = true)
        setupMockApp("pkg.R2", isSupported = true, isEnabled = false)

        val now = System.currentTimeMillis()
        addUsageStats("pkg.R1", now - 1000)
        addUsageStats("pkg.R2", now - 2000)

        // Fallbacks: F1 (locked), F2 (unlocked), F3 (unlocked)
        // R1 and R2 are also in fallback list (installed apps).
        setupMockApp("pkg.F1", isSupported = true, isEnabled = true)
        setupMockApp("pkg.F2", isSupported = true, isEnabled = false)
        setupMockApp("pkg.F3", isSupported = true, isEnabled = false)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size)
            .isEqualTo(AppLockMainAppListPreferenceController.SHOW_APP_COUNT)

        // Expected final list: R1, F1, R2, F2 (sorted locked first, then recency)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.R1")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.F1")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.R2")
        assertThat(capturedPrefs[3].title).isEqualTo("pkg.F2")
    }

    @Test
    fun displayApps_recentAppNotFoundInAppState_skipsRecentApp() {
        // Recents: R1 (uninstalled -> not in AppState), R2 (installed)
        setupMockApp("pkg.R2", isSupported = true, isEnabled = false)

        val now = System.currentTimeMillis()
        addUsageStats("pkg.R1", now)
        addUsageStats("pkg.R2", now - 1000)

        // Fallbacks: F1
        setupMockApp("pkg.F1", isSupported = true, isEnabled = false)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Expected final list: R2, F1 (R1 skipped because it's not found in AppState)
        assertThat(capturedPrefs.size).isEqualTo(2)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.R2")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.F1")
    }

    @Test
    fun displayApps_recentAppNotSupported_notEnabled_excludesRecentApp() {
        // App A is in recents but does NOT support App Lock
        setupMockApp(TEST_PKG_A, isSupported = false, isEnabled = false)
        addUsageStats(TEST_PKG_A, System.currentTimeMillis())

        // App B is in recents and supports App Lock
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)
        addUsageStats(TEST_PKG_B, System.currentTimeMillis() - 1000)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify only App B is added to category (App A is excluded because it's not supported)
        val packageNames = capturedPrefs.map {
            it.key.removePrefix(AppLockMainAppListPreferenceController.APP_LOCK_PREFIX)
        }
        assertThat(packageNames).containsExactly(TEST_PKG_B)
    }

    @Test
    fun displayApps_recentAppNotSupported_isEnabled_includesRecentApp() {
        // App A is in recents, does NOT support App Lock, but HAS App Lock enabled
        setupMockApp(TEST_PKG_A, isSupported = false, isEnabled = true)
        addUsageStats(TEST_PKG_A, System.currentTimeMillis())

        // App B is in recents and supports App Lock
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)
        addUsageStats(TEST_PKG_B, System.currentTimeMillis() - 1000)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify both App A and App B are added to category
        val packageNames = capturedPrefs.map {
            it.key.removePrefix(AppLockMainAppListPreferenceController.APP_LOCK_PREFIX)
        }
        assertThat(packageNames).containsExactly(TEST_PKG_A, TEST_PKG_B)
    }

    @Test
    fun displayApps_packageInRecentsAndFallback_notDuplicated() {
        // Recents: R1
        setupMockApp("pkg.R1", isSupported = true, isEnabled = false)
        val now = System.currentTimeMillis()
        addUsageStats("pkg.R1", now)

        // Fallbacks: R1, F1
        setupMockApp("pkg.F1", isSupported = true, isEnabled = false)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Expected final list: R1, F1 (R1 is not duplicated)
        assertThat(capturedPrefs.size).isEqualTo(2)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.R1")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.F1")
    }

    @Test
    fun displayApps_rebuildReusesPreferenceInstances() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)

        val capturedPrefs1 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs1.size).isEqualTo(1)
        val firstPrefInstance = capturedPrefs1[0]

        val capturedPrefs2 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs2.size).isEqualTo(1)
        val secondPrefInstance = capturedPrefs2[0]

        assertThat(secondPrefInstance).isSameInstanceAs(firstPrefInstance)
    }

    @Test
    fun displayApps_rebuildPreservesUnsupportedEnabledApp() {
        setupMockApp("pkg.unsupported_enabled", isSupported = false, isEnabled = true)

        val capturedPrefs1 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs1.size).isEqualTo(1)
        assertThat(capturedPrefs1[0].title).isEqualTo("pkg.unsupported_enabled")

        val capturedPrefs2 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs2.size).isEqualTo(1)
        assertThat(capturedPrefs2[0].title).isEqualTo("pkg.unsupported_enabled")
    }

    @Test
    fun displayApps_unsupportedAppDisabled_filteredOutOnSubsequentRebuild() {
        val entry = setupMockApp("pkg.unsupported_enabled", isSupported = false, isEnabled = true)
        setupMockApp("pkg.supported", isSupported = true, isEnabled = false)

        val capturedPrefs1 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs1.size).isEqualTo(2)
        val pref =
            assertNotNull(
                capturedPrefs1.find {
                    it.key ==
                        AppLockMainAppListPreferenceController.APP_LOCK_PREFIX +
                            "pkg.unsupported_enabled"
                }
            )
        assertThat(pref.isChecked).isTrue()

        // Turn off App Lock on the unsupported app
        doReturn(true)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled("pkg.unsupported_enabled", /* enabled= */ false)
        val result = assertNotNull(pref.onPreferenceChangeListener).onPreferenceChange(pref, false)
        assertThat(result).isTrue()

        // Simulate package monitor event updating the toggle state
        entry.info.isAppLockEnabled = false
        mController.packageMonitor?.onPackageAppLockDisabled("pkg.unsupported_enabled")
        assertThat(pref.isChecked).isFalse()

        // On subsequent rebuild where the app is now disabled, it is filtered out
        val capturedPrefs2 = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs2.size).isEqualTo(1)
        assertThat(capturedPrefs2[0].title).isEqualTo("pkg.supported")
    }

    @Test
    fun displayApps_hasMaxRecentsNoneLockedAndOneLockedFallback_showsLockedFallbackFirst() {
        // Recents: 4 unlocked apps
        (1..4).forEach { i ->
            setupMockApp("pkg.R$i", isSupported = true, isEnabled = false)
            addUsageStats("pkg.R$i", System.currentTimeMillis() - i * 1000)
        }

        // Fallback: App Lock enabled app which is not in recents
        setupMockApp("pkg.F1", isSupported = true, isEnabled = true)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size)
            .isEqualTo(AppLockMainAppListPreferenceController.SHOW_APP_COUNT)

        // Expected order: pkg.F1 (locked fallback), pkg.R1 (recent 1), pkg.R2 (recent 2), pkg.R3
        // (recent 3) and pkg.R4 (recent 4) should be truncated out.
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.F1")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.R1")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.R2")
        assertThat(capturedPrefs[3].title).isEqualTo("pkg.R3")
    }

    @Test
    fun displayApps_hasMoreThanMaxFallbackApps_bubblesLockedAppToTop() {
        // Fallback: 4 unlocked apps
        (1..4).forEach { i -> setupMockApp("pkg.F$i", isSupported = true, isEnabled = false) }

        // Fallback: 1 App Lock enabled app added after the unlocked ones
        setupMockApp("pkg.L1", isSupported = true, isEnabled = true)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size)
            .isEqualTo(AppLockMainAppListPreferenceController.SHOW_APP_COUNT)

        // Expected order: pkg.L1 (App Lock enabled fallback), pkg.F1, pkg.F2, pkg.F3
        // pkg.F4 should be truncated out because sorting happens before truncation.
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.L1")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.F1")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.F2")
        assertThat(capturedPrefs[3].title).isEqualTo("pkg.F3")
    }

    @Test
    fun displayApps_hasMoreThanMaxLockedApps_sortsByLockedAndRecencyAndAlphabetical() {
        // Recents: 2 App Lock enabled apps
        // RL1 (App Lock enabled, used 1s ago), RL2 (App Lock enabled, used 2s ago),
        val now = System.currentTimeMillis()
        setupMockApp("pkg.RL1", isSupported = true, isEnabled = true)
        addUsageStats("pkg.RL1", now - 1000)
        setupMockApp("pkg.RL2", isSupported = true, isEnabled = true)
        addUsageStats("pkg.RL2", now - 2000)

        // Fallbacks: 3 App Lock enabled apps
        // None of these are in recents.
        // FL1, FL2, FL3 (App Lock enabled)
        setupMockApp("pkg.FL3", isSupported = true, isEnabled = true)
        setupMockApp("pkg.FL1", isSupported = true, isEnabled = true)
        setupMockApp("pkg.FL2", isSupported = true, isEnabled = true)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size)
            .isEqualTo(AppLockMainAppListPreferenceController.SHOW_APP_COUNT)

        // Expected order: RL1 (locked recent 1), RL2 (locked recent 2), FL1 (fallback locked 1),
        // FL2 (fallback locked 2). FL3 (fallback locked 3) should be truncated out as per
        // alphabetical order.
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.RL1")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.RL2")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.FL1")
        assertThat(capturedPrefs[3].title).isEqualTo("pkg.FL2")
    }

    @Test
    fun packageMonitor_onPackageAppLockEnabled_updatesCheckedState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        mController.packageMonitor?.onPackageAppLockEnabled(TEST_PKG_A)

        assertThat(prefA.isChecked).isTrue()
    }

    @Test
    fun packageMonitor_onPackageAppLockDisabled_updatesCheckedState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isTrue()

        mController.packageMonitor?.onPackageAppLockDisabled(TEST_PKG_A)

        assertThat(prefA.isChecked).isFalse()
    }

    @Test
    fun onLoadEntriesCompleted_deviceInsecure_doesNotTriggerRebuild() {
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mSession)

        mSessionCallbacks.onLoadEntriesCompleted()

        verify(mSession, never()).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun onLoadEntriesCompleted_updatesIsLoadedAndNotifiesListener() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val listener = mock(AppLockMainAppListPreferenceController.Listener::class.java)
        mController.listener = listener

        assertThat(mController.isLoaded).isFalse()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(mController.isLoaded).isTrue()
        verify(listener).onAppListLoaded()
    }

    @Test
    fun onRebuildComplete_totalCountGreaterThanShowCount_showsSeeAllPref() {
        val apps = ArrayList<ApplicationsState.AppEntry>()
        // SHOW_APP_COUNT is 4 in test config, so we add 5 apps.
        for (i in 1..5) {
            apps.add(setupMockApp("pkg.$i", isSupported = true, isEnabled = false))
        }

        mSessionCallbacks.onRebuildComplete(apps)
        ShadowLooper.idleMainLooper()

        verify(mSeeAllPref).isVisible = true
        verify(mSeeAllPref).title = anyString()
        verify(mCategory).addPreference(mSeeAllPref)
    }

    @Test
    fun onRebuildComplete_totalCountLessThanOrEqualToShowCount_hidesSeeAllPref() {
        val apps = ArrayList<ApplicationsState.AppEntry>()
        // SHOW_APP_COUNT is 4 in test config, so we add 3 apps.
        for (i in 1..3) {
            apps.add(setupMockApp("pkg.$i", isSupported = true, isEnabled = false))
        }

        mSessionCallbacks.onRebuildComplete(apps)
        ShadowLooper.idleMainLooper()

        verify(mSeeAllPref, atLeastOnce()).isVisible = false
        verify(mCategory, never()).addPreference(mSeeAllPref)
    }

    @Test
    fun onRebuildComplete_deviceInsecure_doesNotDisplayAppsAndHidesUi() {
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mCategory)
        clearInvocations(mSeeAllPref)

        val apps = ArrayList<ApplicationsState.AppEntry>()
        apps.add(setupMockApp("pkg.A", isSupported = true, isEnabled = false))

        mSessionCallbacks.onRebuildComplete(apps)
        ShadowLooper.idleMainLooper()

        verify(mCategory, never()).setVisible(anyBoolean())
        verify(mSeeAllPref, never()).setVisible(anyBoolean())
        assertThat(mZeroStatePref.isVisible).isFalse()
        verify(mCategory, never()).addPreference(any())
    }

    @Test
    fun onStop_unregistersPackageMonitor_doesNotDestroySession() {
        // Clear invocations from ON_START in setUp
        clearInvocations(mSession)

        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        verify(mSpyPackageManager).unregisterPackageMonitorCallback(any())
        verify(mSession, never()).onDestroy()
    }

    @Test
    fun onStart_afterStop_registersMonitorAndReusesSession() {
        val lifecycleOwner = mLifecycleOwner
        // 1. Go to stopped
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_STOP)

        clearInvocations(mSpyPackageManager)
        clearInvocations(mAppState)

        // 2. Start again
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)

        verify(mSpyPackageManager).registerPackageMonitorCallback(any(), anyInt())
        verify(mAppState, never()).newSession(any(), any())
    }

    @Test
    fun onResume_afterStop_triggersRebuild() {
        val lifecycleOwner = mLifecycleOwner
        // 1. Go to stopped, then start
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_STOP)
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)
        clearInvocations(mSession)

        // 2. Resume
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_RESUME)

        verify(mSession).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun onStart_deviceBecomesInsecureWhileStopped_destroysSession() {
        val lifecycleOwner = mLifecycleOwner
        // 1. Go to stopped
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_STOP)

        // Become Insecure
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        clearInvocations(mSpyPackageManager)
        clearInvocations(mAppState)

        // 2. Start again (now insecure)
        mController.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)

        verify(mSession).onDestroy()
        verify(mSpyPackageManager, never()).registerPackageMonitorCallback(any(), anyInt())
    }

    @Test
    fun onStart_deviceBecomesSecureWhileStopped_initializesSession() {
        val lifecycleOwner = mLifecycleOwner
        // Start Insecure
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        controller.displayPreference(mPreferenceScreen)
        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)

        // Pause and Stop
        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_PAUSE)
        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_STOP)

        // Become Secure
        mShadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        clearInvocations(mSpyPackageManager)
        clearInvocations(mAppState)

        // Start again (now secure)
        controller.onStateChanged(lifecycleOwner, Lifecycle.Event.ON_START)

        verify(mSpyPackageManager).registerPackageMonitorCallback(any(), anyInt())
        verify(mAppState).newSession(any(), any())
    }

    @Test
    fun displayApps_appRemovedAndReAdded_createsNewPreferenceInstance() {
        // 1. Setup App A and load it
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)

        val capturedPrefs1 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs1.size).isEqualTo(1)
        val firstPrefInstance = capturedPrefs1[0]

        // 2. Clear apps, setup App B (A is now removed) and load it
        mAllMockApps.clear()
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)

        val capturedPrefs2 = captureAddedPreferences()

        mSessionCallbacks.onPackageListChanged()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs2.size).isEqualTo(1)
        assertThat(capturedPrefs2[0].title).isEqualTo(TEST_PKG_B)

        // 3. Clear apps, setup App A again (re-added) and load it
        mAllMockApps.clear()
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)

        val capturedPrefs3 = captureAddedPreferences()

        mSessionCallbacks.onPackageListChanged()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs3.size).isEqualTo(1)
        val thirdPrefInstance = capturedPrefs3[0]

        // Verify that the new preference for A is a NEW instance, indicating it was cleared from
        // cache
        assertThat(thirdPrefInstance).isNotEqualTo(firstPrefInstance)
    }

    @Test
    fun onDestroy_clearsAppPreferencesCache() {
        // 1. Setup App A and load it to populate cache
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)

        val capturedPrefs1 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs1.size).isEqualTo(1)
        val firstPrefInstance = capturedPrefs1[0]

        // 2. Trigger ON_DESTROY
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_DESTROY)

        // Restart the controller to re-initialize scope and session
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)

        // 3. Load A again. It should create a new instance because cache was cleared.
        val capturedPrefs2 = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs2.size).isEqualTo(1)
        val secondPrefInstance = capturedPrefs2[0]

        assertThat(secondPrefInstance).isNotEqualTo(firstPrefInstance)
    }

    @Test
    fun displayApps_excludesWorkProfileRecents() {
        val workUser = UserHandle(10)
        val shadowUserManager =
            shadowOf(assertNotNull(mContext.getSystemService(UserManager::class.java)))
        shadowUserManager.addUserProfile(workUser)

        val workContext = mock(Context::class.java)
        val workUsageStatsManager = mock(UsageStatsManager::class.java)
        doReturn(workContext).whenever(mContext).createContextAsUser(eq(workUser), anyInt())
        doReturn(workUsageStatsManager)
            .whenever(workContext)
            .getSystemService(UsageStatsManager::class.java)

        // Setup 3 apps: pkg.full (recent), pkg.fallback (fallback), pkg.work (work recent ->
        // should be fallback)
        setupMockApp("pkg.full", isSupported = true, isEnabled = false)
        setupMockApp("pkg.fallback", isSupported = true, isEnabled = false)
        setupMockApp("pkg.work", isSupported = true, isEnabled = false)

        // Full recents: full
        val now = System.currentTimeMillis()
        addUsageStats("pkg.full", now)

        // Work recents: work
        val workStats = mutableListOf<UsageStats>()
        val workStat = createUsageStats("pkg.work", now - 100)
        workStats.add(workStat)
        whenever(workUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenReturn(workStats)

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Expected order: pkg.full (recent), pkg.fallback (fallback, alpha), pkg.work (fallback,
        // alpha)
        // If pkg.work was NOT excluded, it would be treated as recent and sorted before
        // pkg.fallback:
        // (full, work, fallback)
        assertThat(capturedPrefs.size).isEqualTo(3)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.full")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.fallback")
        assertThat(capturedPrefs[2].title).isEqualTo("pkg.work")
    }

    @Test
    fun seeAllPreferenceClicked_startsSpaActivity() {
        mController.displayPreference(mPreferenceScreen)

        val captor = argumentCaptor<Preference.OnPreferenceClickListener>()
        verify(mSeeAllPref).setOnPreferenceClickListener(captor.capture())

        val clickListener = captor.firstValue
        assertThat(clickListener).isNotNull()

        assertThat(AppLockAuthTracker.isTransitioningToSpa).isFalse()

        clickListener.onPreferenceClick(mSeeAllPref)

        assertThat(AppLockAuthTracker.isTransitioningToSpa).isTrue()

        val intentCaptor = argumentCaptor<Intent>()
        verify(mContext).startActivity(intentCaptor.capture())

        val intent = intentCaptor.firstValue
        assertThat(intent.component?.className).isEqualTo(SpaActivity::class.java.name)
        val destination = intent.getStringExtra(KEY_DESTINATION)
        assertThat(destination).isEqualTo(AppLockPageProvider.name)
    }

    @Test
    fun onPermissionReviewResult_withPackageNameFromResult_enablesSpecifiedPackageAndUpdatesUi() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        mController.onPermissionReviewResult(Activity.RESULT_OK, TEST_PKG_A)

        verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_A, true)
        assertThat(prefA.isChecked).isTrue()
    }

    @Test
    fun onPermissionReviewResult_packageNameMatchesPending_clearsPendingState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_A, TEST_PKG_A)
        mController.onPermissionReviewResult(Activity.RESULT_OK, TEST_PKG_A)

        verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_A, true)

        // Verify state is cleared by simulating a subsequent callback with no package specified.
        clearInvocations(mSpyPackageManager)
        mController.onPermissionReviewResult(Activity.RESULT_OK, null)
        verify(mSpyPackageManager, never()).setPackageAppLockEnabled(anyString(), anyBoolean())
    }

    @Test
    fun onPermissionReviewResult_packageDoesNotMatchPending_preservesPendingState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_B, TEST_PKG_B)
        mController.onPermissionReviewResult(Activity.RESULT_OK, TEST_PKG_A)

        verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_A, true)

        // Verify the pending target was not cleared when a different package's review finished.
        clearInvocations(mSpyPackageManager)
        mController.onPermissionReviewResult(Activity.RESULT_OK, null)
        verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_B, true)
    }

    @Test
    fun onPermissionReviewResult_cancelledMatchingPackage_clearsPendingAndDoesNotEnable() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_A, TEST_PKG_A)

        mController.onPermissionReviewResult(Activity.RESULT_CANCELED, TEST_PKG_A)

        verify(mSpyPackageManager, never()).setPackageAppLockEnabled(anyString(), anyBoolean())
        assertThat(mController.pendingAppLockEnablement).isNull()
    }

    @Test
    fun onPermissionReviewResult_cancelledWithDifferentPackageName_preservesPendingState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = false)
        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_B, TEST_PKG_B)

        // Verify that cancelling a review for a different package does not clear the pending
        // target.
        mController.onPermissionReviewResult(Activity.RESULT_CANCELED, TEST_PKG_A)

        verify(mSpyPackageManager, never()).setPackageAppLockEnabled(anyString(), anyBoolean())
        assertThat(mController.pendingAppLockEnablement?.packageName).isEqualTo(TEST_PKG_B)
    }

    @Test
    fun onPermissionReviewResult_success_showsNoToastAndUpdatesUi() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_A, TEST_PKG_A)
        doReturn(true)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ true)

        mController.onPermissionReviewResult(Activity.RESULT_OK)

        assertThat(prefA.isChecked).isTrue()
        assertThat(ShadowToast.getLatestToast()).isNull()
    }

    @Test
    fun onPermissionReviewResult_failure_showsFailureToastAndDoesNotUpdateUi() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        mController.pendingAppLockEnablement = PendingAppLockEnablement(TEST_PKG_A, TEST_PKG_A)
        doReturn(false)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ true)

        mController.onPermissionReviewResult(Activity.RESULT_OK)

        assertThat(prefA.isChecked).isFalse()
        val expectedToastText =
            mContext.getString(
                com.android.internal.R.string.enable_app_lock_failure_toast_message,
                TEST_PKG_A,
            )
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(expectedToastText)
    }

    @Test
    fun togglePhotosApp_launchesPermissionReviewDialog() {
        testToggleAppLock(
            packageName = TEST_PKG_B,
            initialEnabled = false,
            newCheckedState = true,
            mockAsPhotosApp = true,
        ) { _, launcher ->
            verify(mSpyPackageManager, never()).setPackageAppLockEnabled(TEST_PKG_B, true)
            assertThat(mController.pendingAppLockEnablement)
                .isEqualTo(PendingAppLockEnablement(TEST_PKG_B, TEST_PKG_B))

            val intentCaptor = argumentCaptor<Intent>()
            verify(assertNotNull(launcher)).launch(intentCaptor.capture())
            val intent = intentCaptor.firstValue
            assertThat(intent.component?.className)
                .isEqualTo(AppLockPermissionReviewActivity::class.java.name)
            assertThat(
                    intent.getIntExtra(
                        AppLockPermissionReviewActivity.EXTRA_PERMISSION_REVIEW_TYPE,
                        AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID,
                    )
                )
                .isEqualTo(AppLockPermissionReviewActivity.REVIEW_TYPE_PHOTOS)
            assertThat(
                    intent.getBooleanExtra(
                        AppLockPermissionReviewActivity.EXTRA_SHOULD_FINISH_WITH_AFFINITY,
                        true,
                    )
                )
                .isFalse()
        }
    }

    @Test
    fun toggleFilesApp_launchesPermissionReviewDialog() {
        testToggleAppLock(
            packageName = TEST_PKG_B,
            initialEnabled = false,
            newCheckedState = true,
            mockAsFilesApp = true,
        ) { _, launcher ->
            verify(mSpyPackageManager, never()).setPackageAppLockEnabled(TEST_PKG_B, true)
            assertThat(mController.pendingAppLockEnablement)
                .isEqualTo(PendingAppLockEnablement(TEST_PKG_B, TEST_PKG_B))

            val intentCaptor = argumentCaptor<Intent>()
            verify(assertNotNull(launcher)).launch(intentCaptor.capture())
            val intent = intentCaptor.firstValue
            assertThat(intent.component?.className)
                .isEqualTo(AppLockPermissionReviewActivity::class.java.name)
            assertThat(
                    intent.getIntExtra(
                        AppLockPermissionReviewActivity.EXTRA_PERMISSION_REVIEW_TYPE,
                        AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID,
                    )
                )
                .isEqualTo(AppLockPermissionReviewActivity.REVIEW_TYPE_FILES)
        }
    }

    @Test
    fun toggleNonPhotosNonFilesApp_disablesDirectlyWithoutPermissionReview() {
        testToggleAppLock(
            packageName = TEST_PKG_B,
            initialEnabled = true,
            newCheckedState = false,
            mockAsFilesApp = true,
        ) { _, launcher ->
            verify(mSpyPackageManager).setPackageAppLockEnabled(TEST_PKG_B, false)
            assertThat(mController.pendingAppLockEnablement).isNull()
            verify(assertNotNull(launcher), never()).launch(kotlinAny())
        }
    }

    @Test
    fun toggleApp_enableSuccess_showsNoToastAndReturnsTrue() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )

        // Stub package manager to return true (success)
        doReturn(true)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ true)

        val result = assertNotNull(prefA.onPreferenceChangeListener).onPreferenceChange(prefA, true)

        assertThat(result).isTrue()
        assertThat(ShadowToast.getLatestToast()).isNull()
    }

    @Test
    fun toggleApp_enableFailure_showsFailureToastAndReturnsFalse() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )

        // Stub package manager to return false (failure)
        doReturn(false)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ true)

        val result = assertNotNull(prefA.onPreferenceChangeListener).onPreferenceChange(prefA, true)

        assertThat(result).isFalse()
        val expectedToastText =
            mContext.getString(
                com.android.internal.R.string.enable_app_lock_failure_toast_message,
                TEST_PKG_A,
            )
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(expectedToastText)
    }

    @Test
    fun toggleApp_disableSuccess_showsNoToastAndReturnsTrue() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )

        // Stub package manager to return true (success)
        doReturn(true)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ false)

        val result =
            assertNotNull(prefA.onPreferenceChangeListener).onPreferenceChange(prefA, false)

        assertThat(result).isTrue()
        assertThat(ShadowToast.getLatestToast()).isNull()
    }

    @Test
    fun toggleApp_disableFailure_showsNoToastAndReturnsFalse() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        val capturedPrefs = captureAddedPreferences()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )

        // Stub package manager to return false (failure)
        doReturn(false)
            .whenever(mSpyPackageManager)
            .setPackageAppLockEnabled(TEST_PKG_A, /* enabled= */ false)

        val result =
            assertNotNull(prefA.onPreferenceChangeListener).onPreferenceChange(prefA, false)

        assertThat(result).isFalse()
        assertThat(ShadowToast.getLatestToast()).isNull()
    }

    @Test
    fun displayApps_onRebuildWithStateChanges_preservesVisualOrder() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Enable App Lock on one of the disabled apps to simulate a state change.
        val appD = assertNotNull(mAllMockApps.find { it.info.packageName == TEST_PKG_D })
        appD.info.isAppLockEnabled = true

        // Rebuild the session callbacks to reload the list with the updated App Lock state.
        capturedPrefs.clear()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify that the visual order remains unchanged to preserve UI stability while visible.
        assertThat(capturedPrefs.map { it.title })
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    @Test
    fun displayApps_withInitialPackageOrderRestored_restoresExactPreRotationOrder() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Simulate re-sorting after rotation.
        val appD = assertNotNull(mAllMockApps.find { it.info.packageName == TEST_PKG_D })
        appD.info.isAppLockEnabled = true

        // Clear displayedApps cache by simulating leaving the page.
        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Set the restored package order (pre-rotation order: A, B, C, D).
        mController.initialPackageOrder = listOf(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)

        // Trigger rebuild.
        capturedPrefs.clear()
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify that the restored order (A, B, C, D) is preserved instead of sorting D to the top.
        assertThat(capturedPrefs.map { it.title })
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    @Test
    fun displayApps_withRestoredOrderUnmatchedApps_clearsInitialPackageOrderAndFallsBack() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Clear displayedApps cache by simulating leaving the page.
        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Set restored package order to an unknown package name.
        mController.initialPackageOrder = listOf("unknown.pkg")

        // Trigger rebuild.
        capturedPrefs.clear()
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify initialPackageOrder was reset to null and standard sorting took over.
        assertThat(mController.initialPackageOrder).isNull()
        assertThat(capturedPrefs.map { it.title })
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    @Test
    fun displayApps_returningToPageWithStaleCheckedState_synchronizesPreferenceState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = mutableListOf<SwitchPreferenceCompat>()
        whenever(mCategory.addPreference(any())).thenAnswer { invocation ->
            val pref = invocation.getArgument(0) as? SwitchPreferenceCompat
            if (pref != null) {
                capturedPrefs.add(pref)
            }
            true
        }

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        // Simulate leaving page (ON_STOP clears displayedApps cache, appPreferences remains).
        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Simulate system state changing while away.
        val appA = assertNotNull(mAllMockApps.find { it.info.packageName == TEST_PKG_A })
        appA.info.isAppLockEnabled = true

        // Return to page.
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify preference switch state was synchronized to true.
        assertThat(prefA.isChecked).isTrue()
    }

    @Test
    fun displayApps_returningToPageWithUpToDateCheckedState_preservesPreferenceState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        val capturedPrefs = mutableListOf<SwitchPreferenceCompat>()
        whenever(mCategory.addPreference(any())).thenAnswer { invocation ->
            val pref = invocation.getArgument(0) as? SwitchPreferenceCompat
            if (pref != null) {
                capturedPrefs.add(pref)
            }
            true
        }

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isTrue()

        // Simulate leaving page (ON_STOP clears displayedApps cache, appPreferences remains).
        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Return to page (system state unchanged).
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify preference switch state remains true.
        assertThat(prefA.isChecked).isTrue()
    }

    @Test
    fun displayApps_backgroundRefreshWithoutFreshLoad_doesNotSyncStalePreferenceState() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        val capturedPrefs = mutableListOf<SwitchPreferenceCompat>()
        whenever(mCategory.addPreference(any())).thenAnswer { invocation ->
            val pref = invocation.getArgument(0) as? SwitchPreferenceCompat
            if (pref != null) {
                capturedPrefs.add(pref)
            }
            true
        }

        // Initial load.
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val prefA =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + TEST_PKG_A
                }
            )
        assertThat(prefA.isChecked).isFalse()

        // System state changes, but page is active (displayedApps is NOT empty -> isFreshLoad =
        // false)
        val appA = assertNotNull(mAllMockApps.find { it.info.packageName == TEST_PKG_A })
        appA.info.isAppLockEnabled = true

        // Trigger background session callbacks refresh (isFreshLoad = false -> shouldSyncState =
        // false)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify preference switch state was NOT synced.
        assertThat(prefA.isChecked).isFalse()
    }

    @Test
    fun onStop_clearsDisplayedAppsCache_onResumeReAppliesSorting() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Enable App Lock on one of the disabled apps to simulate a state change.
        val appD = assertNotNull(mAllMockApps.find { it.info.packageName == TEST_PKG_D })
        appD.info.isAppLockEnabled = true

        // Simulate leaving the page, which clears the displayed apps cache.
        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Simulate re-entering the page to restart the session and trigger a rebuild.
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)

        // Rebuild the list with the updated App Lock state.
        capturedPrefs.clear()
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        // Verify that the visual order is re-sorted, moving the newly App Lock enabled app to the
        // top.
        assertThat(capturedPrefs.map { it.title })
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_D, TEST_PKG_C)
            .inOrder()
    }

    @Test
    fun onStop_isChangingConfigurations_doesNotClearDisplayedAppsCache() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Stub the activity to simulate that it is undergoing a configuration change.
        doReturn(true).whenever(mContext as FragmentActivity).isChangingConfigurations

        // Trigger ON_STOP
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Verify getDisplayedPackageOrder still returns the cached order.
        assertThat(mController.getDisplayedPackageOrder())
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    @Test
    fun onStop_wrappedContextIsChangingConfigurations_doesNotClearDisplayedAppsCache() {
        // Wrap mContext in a ContextWrapper
        val wrappedContext = spy(ContextWrapper(mContext))
        val wrappedController =
            AppLockMainAppListPreferenceController(
                wrappedContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        wrappedController.displayPreference(mPreferenceScreen)

        // Initialize wrappedController lifecycle to capture session callbacks and load entries.
        wrappedController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)
        wrappedController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)

        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Stub the activity to simulate that it is undergoing a configuration change.
        doReturn(true).whenever(mContext as FragmentActivity).isChangingConfigurations

        // Trigger ON_STOP
        wrappedController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        // Verify getDisplayedPackageOrder still returns the cached order.
        assertThat(wrappedController.getDisplayedPackageOrder())
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    @Test
    fun onStop_notChangingConfigurations_clearsDisplayedAppsCache() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations

        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        assertThat(mController.getDisplayedPackageOrder()).isEmpty()
    }

    @Test
    fun onStop_notChangingConfigurations_resetsIsLoaded() {
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = false)
        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(mController.isLoaded).isTrue()

        doReturn(false).whenever(mContext as FragmentActivity).isChangingConfigurations
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)

        assertThat(mController.isLoaded).isFalse()
    }

    @Test
    fun getDisplayedPackageOrder_returnsCorrectOrderedPackageNames() {
        val capturedPrefs = setupMockAppsABCDForSortingTest()

        // Verify getDisplayedPackageOrder returns the correct order matching the initial display.
        assertThat(mController.getDisplayedPackageOrder())
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()
    }

    /**
     * Simulates toggling an app's App Lock preference state and runs custom verification provided
     * via [verifyAction].
     */
    private fun testToggleAppLock(
        packageName: String,
        initialEnabled: Boolean,
        newCheckedState: Boolean,
        mockAsPhotosApp: Boolean = false,
        mockAsFilesApp: Boolean = false,
        verifyAction:
            (pref: SwitchPreferenceCompat, launcher: ActivityResultLauncher<Intent>?) -> Unit,
    ) {
        mController.setPermissionReviewLauncher(mLauncher)

        setupMockApp(
            packageName,
            isSupported = true,
            isEnabled = initialEnabled,
            isSystem = mockAsPhotosApp || mockAsFilesApp,
        )
        setupPermissionReviewApp(mockAsPhotosApp, mockAsFilesApp)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        val pref =
            assertNotNull(
                capturedPrefs.find {
                    it.key == AppLockMainAppListPreferenceController.APP_LOCK_PREFIX + packageName
                }
            )

        assertNotNull(pref.onPreferenceChangeListener).onPreferenceChange(pref, newCheckedState)

        verifyAction(pref, mLauncher)
    }

    /**
     * Sets up and loads a standard set of mock apps with varied App Lock states to test sorting.
     */
    private fun setupMockAppsABCDForSortingTest(): MutableList<SwitchPreferenceCompat> {
        setupMockApp(TEST_PKG_C, isSupported = true, isEnabled = false)
        setupMockApp(TEST_PKG_A, isSupported = true, isEnabled = true)
        setupMockApp(TEST_PKG_D, isSupported = true, isEnabled = false)
        setupMockApp(TEST_PKG_B, isSupported = true, isEnabled = true)

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()
        assertThat(capturedPrefs.map { it.title })
            .containsExactly(TEST_PKG_A, TEST_PKG_B, TEST_PKG_C, TEST_PKG_D)
            .inOrder()

        return capturedPrefs
    }

    /** Stubs the package manager to simulate a Photos app or Files app for permission review. */
    private fun setupPermissionReviewApp(mockAsPhotosApp: Boolean, mockAsFilesApp: Boolean) {
        doAnswer { invocation ->
                val intent = invocation.getArgument<Intent?>(/* index= */ 0)
                val matchesPhotos =
                    mockAsPhotosApp && intent?.hasCategory(Intent.CATEGORY_APP_GALLERY) == true
                val matchesFiles =
                    mockAsFilesApp && intent?.hasCategory(Intent.CATEGORY_APP_FILES) == true
                if (matchesPhotos || matchesFiles) {
                    ResolveInfo()
                } else {
                    null
                }
            }
            .whenever(mSpyPackageManager)
            .resolveActivity(any(), any<PackageManager.ResolveInfoFlags>())
    }

    private fun setupMockApp(
        packageName: String,
        isSupported: Boolean,
        isEnabled: Boolean,
        isSystem: Boolean = false,
    ): ApplicationsState.AppEntry {
        val appEntry = mock(ApplicationsState.AppEntry::class.java)
        val appInfo =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.uid = UserHandle.getUid(UserHandle.myUserId(), 12345)
                this.isAppLockSupported = isSupported
                this.isAppLockEnabled = isEnabled
                if (isSystem) {
                    this.flags = this.flags or ApplicationInfo.FLAG_SYSTEM
                }
            }
        appEntry.info = appInfo
        appEntry.label = packageName
        whenever(mAppState.getEntry(packageName, UserHandle.myUserId())).thenReturn(appEntry)

        val packageInfo =
            PackageInfo().apply {
                this.packageName = packageName
                this.applicationInfo = appInfo
            }
        mShadowPackageManager.installPackage(packageInfo)

        mAllMockApps.add(appEntry)
        return appEntry
    }

    private fun createUsageStats(packageName: String, lastTimeUsed: Long): UsageStats {
        return UsageStats().apply {
            mPackageName = packageName
            mLastTimeUsed = lastTimeUsed
        }
    }

    private fun addUsageStats(packageName: String, lastTimeUsed: Long) {
        val stats = createUsageStats(packageName, lastTimeUsed)
        mUsageStatsList.add(stats)
    }

    private fun captureAddedPreferences(): MutableList<SwitchPreferenceCompat> {
        val capturedPrefs = mutableListOf<SwitchPreferenceCompat>()
        whenever(mCategory.addPreference(any())).thenAnswer { invocation ->
            val pref = invocation.getArgument(0) as? SwitchPreferenceCompat
            if (pref != null) {
                capturedPrefs.add(pref)
            }
            true
        }
        return capturedPrefs
    }

    @Test
    fun onStart_deviceSecure_fetchesRecentsUsageStats() {
        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        controller.displayPreference(mPreferenceScreen)
        clearInvocations(mUsageStatsManager)

        controller.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)

        verify(mUsageStatsManager).queryUsageStats(anyInt(), anyLong(), anyLong())
    }

    @Test
    fun refreshUi_afterStop_rebuildsSessionDirectlyWithoutDeferred() {
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_RESUME)
        mController.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_STOP)
        clearInvocations(mSession)

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        verify(mSession).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun reloadRecentsUsageStats_onCancellationException_cancelsCoroutineAndDoesNotRebuild() {
        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenThrow(kotlinx.coroutines.CancellationException("Simulated cancellation"))

        mController.reloadRecentsUsageStats()

        clearInvocations(mSession)

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        verify(mSession, never()).rebuild(any(), any(), anyBoolean())
    }

    @Test
    fun reloadRecentsUsageStats_beforeStart_throwsIllegalStateException() {
        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )

        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            controller.reloadRecentsUsageStats()
        }
    }

    @Test
    fun reloadRecentsUsageStats_onException_fallsBackToEmptyMapAndAlphabeticalSorting() {
        setupMockApp("pkg.B", isSupported = true, isEnabled = false)
        setupMockApp("pkg.A", isSupported = true, isEnabled = false)

        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenThrow(RuntimeException("Simulated usage stats failure"))

        mController.reloadRecentsUsageStats()

        val capturedPrefs = captureAddedPreferences()

        mSessionCallbacks.onLoadEntriesCompleted()
        ShadowLooper.idleMainLooper()

        assertThat(capturedPrefs.size).isEqualTo(2)
        assertThat(capturedPrefs[0].title).isEqualTo("pkg.A")
        assertThat(capturedPrefs[1].title).isEqualTo("pkg.B")
    }

    @Test
    fun onStart_deviceSecure_initializesCoroutineScopeAndDeferredTask() {
        val controller =
            AppLockMainAppListPreferenceController(
                mContext,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
                mAppState,
                mMainExecutor,
            )
        controller.displayPreference(mPreferenceScreen)

        assertThat(controller.coroutineScope).isNull()
        assertThat(controller.recentsUsageMapDeferred).isNull()

        controller.onStateChanged(mLifecycleOwner, Lifecycle.Event.ON_START)

        assertThat(controller.coroutineScope).isNotNull()
        assertThat(controller.recentsUsageMapDeferred).isNotNull()
    }

    @Test
    fun reloadRecentsUsageStats_cancelsPreviousDeferredTask() {
        val firstDeferred = kotlinx.coroutines.CompletableDeferred<Map<String, Long>>()
        mController.recentsUsageMapDeferred = firstDeferred
        assertThat(firstDeferred.isCancelled).isFalse()

        mController.reloadRecentsUsageStats()

        assertThat(firstDeferred.isCancelled).isTrue()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun fetchRecentsUsageMapDeferred_onException_returnsEmptyMap() {
        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenThrow(RuntimeException("Simulated usage stats failure"))

        mController.reloadRecentsUsageStats()
        val deferred = assertNotNull(mController.recentsUsageMapDeferred)

        ShadowLooper.idleMainLooper()

        assertThat(deferred.isCompleted).isTrue()
        assertThat(deferred.getCompleted()).isEmpty()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun fetchRecentsUsageMapDeferred_onCancellationException_rethrowsCancellationException() {
        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenThrow(kotlinx.coroutines.CancellationException("Simulated cancellation"))

        mController.reloadRecentsUsageStats()
        val deferred = assertNotNull(mController.recentsUsageMapDeferred)

        ShadowLooper.idleMainLooper()

        assertThat(deferred.isCancelled).isTrue()
        org.junit.Assert.assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            deferred.getCompleted()
        }
    }

    @Test
    fun appLockAppComparator_compare_sortsByRecencyCorrectly() {
        val comparator = AppLockMainAppListPreferenceController.AppLockAppComparator()
        comparator.recentsUsageMap = mapOf("pkg.A" to 2000L, "pkg.B" to 1000L)

        val appA =
            mock(ApplicationsState.AppEntry::class.java).apply {
                info =
                    ApplicationInfo().apply {
                        packageName = "pkg.A"
                        isAppLockEnabled = false
                    }
                label = "pkg.A"
            }
        val appB =
            mock(ApplicationsState.AppEntry::class.java).apply {
                info =
                    ApplicationInfo().apply {
                        packageName = "pkg.B"
                        isAppLockEnabled = false
                    }
                label = "pkg.B"
            }

        assertThat(comparator.compare(appA, appB)).isLessThan(0)
        assertThat(comparator.compare(appB, appA)).isGreaterThan(0)
    }

    @Test
    fun appLockAppComparator_compare_sortsLockedAppsFirst() {
        val comparator = AppLockMainAppListPreferenceController.AppLockAppComparator()

        val appA =
            mock(ApplicationsState.AppEntry::class.java).apply {
                info =
                    ApplicationInfo().apply {
                        packageName = "pkg.A"
                        isAppLockEnabled = true
                    }
                label = "pkg.A"
            }
        val appB =
            mock(ApplicationsState.AppEntry::class.java).apply {
                info =
                    ApplicationInfo().apply {
                        packageName = "pkg.B"
                        isAppLockEnabled = false
                    }
                label = "pkg.B"
            }

        assertThat(comparator.compare(appA, appB)).isLessThan(0)
        assertThat(comparator.compare(appB, appA)).isGreaterThan(0)
    }

    companion object {
        private const val TEST_PKG_A = "pkg.A"
        private const val TEST_PKG_B = "pkg.B"
        private const val TEST_PKG_C = "pkg.C"
        private const val TEST_PKG_D = "pkg.D"
    }
}
