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

import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.PowerManager
import android.os.UserHandle
import android.os.UserManager
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.android.settingslib.applications.ApplicationsState
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mock
import org.mockito.Mockito.spy
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowUserManager
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class RecentAppStatsWithAppLockMixinTest {

    @Mock lateinit var mUsageStatsManager: UsageStatsManager

    private lateinit var mContext: Context
    private lateinit var mRecentAppStatsWithAppLockMixin: RecentAppStatsWithAppLockMixin
    private val mUsageStatsList = mutableListOf<UsageStats>()
    private lateinit var mCloseable: AutoCloseable
    private lateinit var mScenario: ActivityScenario<FragmentActivity>

    private lateinit var mShadowPackageManager: ShadowPackageManager
    private lateinit var mShadowUserManager: ShadowUserManager
    private lateinit var mShadowPowerManager: ShadowPowerManager

    private lateinit var mSpyPackageManager: PackageManager

    @Before
    fun setUp() {
        // Reset ApplicationsState singleton to avoid using a stale instance from previous tests,
        // similar to RecentAppStatsMixinTest.
        ReflectionHelpers.setStaticField(ApplicationsState::class.java, "sInstance", null)

        mCloseable = MockitoAnnotations.openMocks(this)

        val appContext = ApplicationProvider.getApplicationContext<Context>()
        mShadowPackageManager = shadowOf(appContext.packageManager)
        mShadowPackageManager.addActivityIfNotPresent(
            ComponentName(appContext, FragmentActivity::class.java)
        )

        // Launch FragmentActivity to obtain a valid Context.
        mScenario = ActivityScenario.launch(FragmentActivity::class.java)
        var activity: FragmentActivity? = null
        mScenario.onActivity { act -> activity = act }
        val realActivity = activity!!

        // We spy on the real Activity context so we can stub system services.
        mContext = spy(realActivity)

        // Spy on PackageManager to mock package resolution behaviors.
        val realPackageManager = realActivity.packageManager
        mSpyPackageManager = spy(realPackageManager)
        doReturn(ResolveInfo())
            .whenever(mSpyPackageManager)
            .resolveActivityAsUser(any(), anyInt(), anyInt())
        doReturn(mSpyPackageManager).whenever(mContext).packageManager

        // Mock UsageStatsManager which will be queried by the mixin.
        doReturn(mUsageStatsManager)
            .whenever(mContext)
            .getSystemService(Context.USAGE_STATS_SERVICE)

        // Obtain Robolectric shadow helpers for system state manipulations.
        mShadowUserManager = shadowOf(realActivity.getSystemService(UserManager::class.java)!!)
        mShadowPowerManager = shadowOf(realActivity.getSystemService(PowerManager::class.java)!!)

        mUsageStatsList.clear()
        whenever(mUsageStatsManager.queryUsageStats(anyInt(), anyLong(), anyLong()))
            .thenReturn(mUsageStatsList)

        mRecentAppStatsWithAppLockMixin = RecentAppStatsWithAppLockMixin(mContext, maximumApps = 3)
    }

    @After
    fun tearDown() {
        if (::mScenario.isInitialized) {
            mScenario.close()
        }
        if (::mCloseable.isInitialized) {
            mCloseable.close()
        }
    }

    @Test
    fun loadDisplayableRecentApps_appLockNotSupported_notEnabled_shouldNotInclude() {
        setupMockApp("pkg.unsupported", isSupported = false, isEnabled = false)
        addUsageStats("pkg.unsupported", System.currentTimeMillis())

        mRecentAppStatsWithAppLockMixin.loadDisplayableRecentApps(3)

        assertThat(mRecentAppStatsWithAppLockMixin.recentApps).isEmpty()
    }

    @Test
    fun loadDisplayableRecentApps_appLockNotSupported_isEnabled_shouldInclude() {
        setupMockApp("pkg.unsupported_enabled", isSupported = false, isEnabled = true)
        addUsageStats("pkg.unsupported_enabled", System.currentTimeMillis())

        mRecentAppStatsWithAppLockMixin.loadDisplayableRecentApps(3)

        assertThat(mRecentAppStatsWithAppLockMixin.recentApps.size).isEqualTo(1)
        assertThat(mRecentAppStatsWithAppLockMixin.recentApps[0].mUsageStats.packageName)
            .isEqualTo("pkg.unsupported_enabled")
    }

    @Test
    fun loadDisplayableRecentApps_appLockSupported_shouldInclude() {
        setupMockApp("pkg.supported", isSupported = true, isEnabled = false)
        addUsageStats("pkg.supported", System.currentTimeMillis())

        mRecentAppStatsWithAppLockMixin.loadDisplayableRecentApps(3)

        assertThat(mRecentAppStatsWithAppLockMixin.recentApps.size).isEqualTo(1)
        assertThat(mRecentAppStatsWithAppLockMixin.recentApps[0].mUsageStats.packageName)
            .isEqualTo("pkg.supported")
    }

    @Test
    fun loadDisplayableRecentApps_sorting_lockedAppsFirst() {
        setupMockApp("pkg.A", isSupported = true, isEnabled = false)
        setupMockApp("pkg.B", isSupported = true, isEnabled = true)
        setupMockApp("pkg.C", isSupported = true, isEnabled = false)

        val now = System.currentTimeMillis()
        addUsageStats("pkg.A", now - 1000)
        addUsageStats("pkg.B", now - 2000)
        addUsageStats("pkg.C", now - 3000)

        mRecentAppStatsWithAppLockMixin.loadDisplayableRecentApps(3)

        val result = mRecentAppStatsWithAppLockMixin.recentApps
        assertThat(result.size).isEqualTo(3)
        // Expected order: B (locked), A (unlocked, more recent), C (unlocked, less recent)
        assertThat(result[0].mUsageStats.packageName).isEqualTo("pkg.B")
        assertThat(result[1].mUsageStats.packageName).isEqualTo("pkg.A")
        assertThat(result[2].mUsageStats.packageName).isEqualTo("pkg.C")
    }

    /**
     * Verifies that initializing [RecentAppStatsWithAppLockMixin] with an explicitly injected
     * [ApplicationsState] uses that instance instead of relying on the singleton.
     */
    @Test
    fun loadDisplayableRecentApps_withInjectedApplicationsState_usesInjectedInstance() {
        // Arrange: Create a mock ApplicationsState and inject it into
        // RecentAppStatsWithAppLockMixin
        val mockApplicationsState = mock<ApplicationsState>()
        val mixinWithInjectedState =
            RecentAppStatsWithAppLockMixin(
                mContext,
                maximumApps = 3,
                applicationsState = mockApplicationsState,
            )

        val packageName = "pkg.injected"
        val appInfo =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.uid = UserHandle.getUid(UserHandle.myUserId(), 12345)
                this.isAppLockSupported = true
                this.isAppLockEnabled = false
            }
        val appEntry = ApplicationsState.AppEntry(mContext, appInfo, 1)

        mockApplicationsState.stub {
            on { getEntry(packageName, UserHandle.myUserId()) } doReturn appEntry
        }

        addUsageStats(packageName, System.currentTimeMillis())

        // Act: Load recent displayable apps
        mixinWithInjectedState.loadDisplayableRecentApps(3)

        // Assert: Verify recentApps contains the app loaded via the injected ApplicationsState mock
        assertThat(mixinWithInjectedState.recentApps).hasSize(1)
        assertThat(mixinWithInjectedState.recentApps[0].mUsageStats.packageName)
            .isEqualTo(packageName)
    }

    private fun setupMockApp(packageName: String, isSupported: Boolean, isEnabled: Boolean) {
        val appInfo =
            ApplicationInfo().apply {
                this.packageName = packageName
                this.uid = UserHandle.getUid(UserHandle.myUserId(), 12345)
                this.isAppLockSupported = isSupported
                this.isAppLockEnabled = isEnabled
            }

        val packageInfo =
            PackageInfo().apply {
                this.packageName = packageName
                this.applicationInfo = appInfo
            }
        mShadowPackageManager.installPackage(packageInfo)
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
}
