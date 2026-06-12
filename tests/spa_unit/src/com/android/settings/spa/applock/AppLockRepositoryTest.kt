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

import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.content.PackageMonitor
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy

@RunWith(AndroidJUnit4::class)
class AppLockRepositoryTest {

    @JvmField @Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    private lateinit var context: Context
    private lateinit var repository: AppLockRepository

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        context = spy(appContext)
        repository = AppLockRepository(context)
    }

    @Test
    fun setPackageAppLockEnabled_success() {
        val packageName = "com.test"
        val mockPm = mock<PackageManager>()
        whenever(mockPm.setPackageAppLockEnabled(packageName, /* enabled= */ true)).thenReturn(true)
        repository = AppLockRepository(context, mockPm)

        val app = ApplicationInfo().apply { this.packageName = packageName }
        val result = repository.setPackageAppLockEnabled(app, /* enabled= */ true)

        assertThat(result).isTrue()
        verify(mockPm).setPackageAppLockEnabled(packageName, /* enabled= */ true)
    }

    @Test
    fun setPackageAppLockEnabled_failure() {
        val packageName = "com.test"
        val mockPm = mock<PackageManager>()
        whenever(mockPm.setPackageAppLockEnabled(packageName, /* enabled= */ true))
            .thenThrow(SecurityException())
        repository = AppLockRepository(context, mockPm)

        val app = ApplicationInfo().apply { this.packageName = packageName }
        val result = repository.setPackageAppLockEnabled(app, /* enabled= */ true)

        assertThat(result).isFalse()
    }

    @Test
    fun getRecentAppsFlow_returnsUsageStats() = runTest {
        val mockUsageStatsManager = mock<UsageStatsManager>()
        val mockUserContext = mock<Context>()
        doReturn(mockUserContext).`when`(context).createContextAsUser(any(), any())
        whenever(mockUserContext.getSystemService(UsageStatsManager::class.java))
            .thenReturn(mockUsageStatsManager)

        val now = System.currentTimeMillis()
        val statsMap =
            mapOf(
                "pkg.old" to
                    UsageStats().apply {
                        mPackageName = "pkg.old"
                        mLastTimeUsed = now - 1000
                    },
                "pkg.new" to
                    UsageStats().apply {
                        mPackageName = "pkg.new"
                        mLastTimeUsed = now
                    },
            )
        whenever(mockUsageStatsManager.queryAndAggregateUsageStats(any(), any()))
            .thenReturn(statsMap)

        val recentApps = repository.getRecentAppsFlow(flowOf(0)).first()

        assertThat(recentApps).hasSize(2)
        assertThat(recentApps["pkg.new"]).isEqualTo(now)
        assertThat(recentApps["pkg.old"]).isEqualTo(now - 1000)
    }

    @Test
    fun addListener_registersMonitorAndNotifies() {
        val packageName = "com.test"
        val listener = mock<AppLockRepository.AppLockEnabledChangedListener>()

        repository.addListener(packageName, listener)

        // Verify monitor is created
        val field = AppLockRepository::class.java.getDeclaredField("packageMonitor")
        field.isAccessible = true
        val monitor = field.get(repository) as PackageMonitor?
        assertThat(monitor).isNotNull()

        // Trigger callback
        monitor!!.onPackageAppLockEnabled(packageName)

        // Verify listener notified
        verify(listener).onAppLockEnabledChanged(/* enabled= */ true)
    }

    @Test
    fun removeListener_unregistersMonitor() {
        val packageName = "com.test"
        val listener = mock<AppLockRepository.AppLockEnabledChangedListener>()

        repository.addListener(packageName, listener)
        repository.removeListener(packageName, listener)

        // Verify monitor is cleared
        val field = AppLockRepository::class.java.getDeclaredField("packageMonitor")
        field.isAccessible = true
        val monitor = field.get(repository) as PackageMonitor?
        assertThat(monitor).isNull()
    }

    @Test
    fun packageMonitorUpdate_onlyNotifiesPackageSpecificListener() {
        val pkgA = "com.test.a"
        val pkgB = "com.test.b"
        val listenerA = mock<AppLockRepository.AppLockEnabledChangedListener>()
        val listenerB = mock<AppLockRepository.AppLockEnabledChangedListener>()

        repository.addListener(pkgA, listenerA)
        repository.addListener(pkgB, listenerB)

        val field = AppLockRepository::class.java.getDeclaredField("packageMonitor")
        field.isAccessible = true
        val monitor = field.get(repository) as PackageMonitor

        // Trigger callback for pkgA
        monitor.onPackageAppLockEnabled(pkgA)

        // Verify listenerA notified, listenerB not notified
        verify(listenerA).onAppLockEnabledChanged(/* enabled= */ true)
        verify(listenerB, never()).onAppLockEnabledChanged(any())
    }
}
