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

package com.android.settings.applications

import android.Manifest.permission.PACKAGE_USAGE_STATS
import android.app.Application
import android.app.usage.UsageStats
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ApplicationInfoFlags
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q4
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.MissingPermissionException
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.Shadows

@RunWith(AndroidJUnit4::class)
class RecentAppsApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var apiScreen: RecentAppsApiScreen
    private lateinit var tester: ApiTester

    private val testPackageName1 = "com.android.test1"
    private val testPackageName2 = "com.android.test2"
    private val testNotRecentPackage = "com.android.notrecent"
    private val testCurrentTimeMillis = 1700000000000L
    private val testLastTimeUsed1 = testCurrentTimeMillis - 10000L
    private val testLastTimeUsed2 = testCurrentTimeMillis - 20000L

    private lateinit var context: Context
    private val packageManager = mock<PackageManager>()

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }

        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(PACKAGE_USAGE_STATS)

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(
                    ApplicationInfo().apply {
                        packageName = testPackageName1
                        enabled = true
                    },
                    ApplicationInfo().apply {
                        packageName = testPackageName2
                        enabled = true
                    },
                    ApplicationInfo().apply {
                        packageName = testNotRecentPackage
                        enabled = true
                    },
                )
        }
        clearCache()
        AppListRepositoryImpl.useCaching = false

        val stat1 =
            UsageStats().apply {
                mPackageName = testPackageName1
                mLastTimeUsed = testLastTimeUsed1
            }
        val stat2 =
            UsageStats().apply {
                mPackageName = testPackageName2
                mLastTimeUsed = testLastTimeUsed2
            }
        val mockRecentAppsMap =
            mapOf(
                testPackageName1 to RecentAppStatsMixin.UsageStatsWrapper(stat1, 0),
                testPackageName2 to RecentAppStatsMixin.UsageStatsWrapper(stat2, 0),
            )

        apiScreen =
            object : RecentAppsApiScreen() {
                override fun getCurrentTimeMillis(): Long = testCurrentTimeMillis

                override fun getRecentAppsMap(
                    context: Context,
                    limit: Int,
                ): Map<String, RecentAppStatsMixin.UsageStatsWrapper> {
                    return mockRecentAppsMap
                }
            }

        tester = ApiTester(apiScreen, context)
        tester.initializeScreenParameters(
            Parameters(RecentAppsApiScreen.PARAM_PACKAGE to testPackageName1)
        )
    }

    @After
    fun cleanUp() {
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun recentAppsScreen_producesCorrectParameters() {
        val options = tester.getParameterOptions(RecentAppsApiScreen.PARAM_PACKAGE)
        assertThat(options).containsAtLeast(testPackageName1, testPackageName2)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun getLastUsedTime_returnsCorrectDurationInSeconds() {
        val expectedDuration = (testCurrentTimeMillis - testLastTimeUsed1).milliseconds
        val expectedSeconds = (expectedDuration + 0.5.milliseconds).inWholeSeconds.toInt()
        val result = tester.get<Int>(RecentAppsApiScreen.KEY_LAST_USED_TIME)
        assertThat(result).isEqualTo(expectedSeconds)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun getLastUsedTime_packageNotInRecents_preconditionFails() {
        tester.initializeScreenParameters(
            Parameters(RecentAppsApiScreen.PARAM_PACKAGE to testNotRecentPackage)
        )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Int>(RecentAppsApiScreen.KEY_LAST_USED_TIME)
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun getLastUsedTime_noPermissions_throwsException() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .denyPermissions(PACKAGE_USAGE_STATS)

        assertFailsWith<MissingPermissionException> {
            tester.get<Int>(RecentAppsApiScreen.KEY_LAST_USED_TIME)
        }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun initializeParameters_nonExistentPackage_throwsException() {
        assertFailsWith<IllegalArgumentException> {
            tester.initializeScreenParameters(
                Parameters(RecentAppsApiScreen.PARAM_PACKAGE to "com.nonexistent.app")
            )
        }
    }
}
