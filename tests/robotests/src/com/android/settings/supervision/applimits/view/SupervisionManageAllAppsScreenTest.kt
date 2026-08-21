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

package com.android.settings.supervision.applimits.view

import android.app.Activity
import android.app.settings.SettingsEnums
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper.getMainLooper
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.lifecycle.ViewModelProvider
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel.SortOption
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.widget.ZeroStatePreference
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(AndroidJUnit4::class)
class SupervisionManageAllAppsScreenTest {
    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private val mockActivityResultLauncher = mock<ActivityResultLauncher<Intent>>()
    private val mockSupervisionManager = mock<SupervisionManager>()
    private lateinit var testFragment: CatalystFragment
    private lateinit var mockLifeCycleContext: PreferenceLifecycleContext
    private lateinit var fragmentViewModel: ManageAllAppsViewModel

    private val appA =
        AppItemData(
            appName = "App A",
            icon = ColorDrawable(Color.RED),
            packageName = "com.app.a",
            installationTime = Instant.parse("2026-01-03T00:00:00Z"),
            policy =
                PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_ALLOWED).build(),
            usageDuration = Duration.ofMinutes(90),
        )
    private val appB =
        AppItemData(
            appName = "App B",
            icon = ColorDrawable(Color.BLUE),
            packageName = "com.app.b",
            installationTime = Instant.parse("2026-01-01T00:00:00Z"),
            policy =
                PackageUsagePolicy.Builder("com.app.b", PackageUsagePolicy.TYPE_ALLOWED).build(),
            usageDuration = Duration.ofHours(2),
        )
    private val appC =
        AppItemData(
            appName = "App C",
            icon = ColorDrawable(Color.GREEN),
            packageName = "com.app.c",
            installationTime = Instant.parse("2026-01-02T00:00:00Z"),
            policy =
                PackageUsagePolicy.Builder("com.app.c", PackageUsagePolicy.TYPE_BLOCKED).build(),
        )
    private val appD =
        AppItemData(
            appName = "App D",
            icon = ColorDrawable(Color.YELLOW),
            packageName = "com.app.d",
            installationTime = Instant.parse("2026-01-04T00:00:00Z"),
            policy =
                PackageUsagePolicy.Builder("com.app.d", PackageUsagePolicy.TYPE_TIME_LIMIT)
                    .setTimeLimit(Duration.ofMinutes(30))
                    .build(),
            usageDuration = Duration.ofMinutes(15),
        )

    private val preferenceScreenCreator =
        object : SupervisionManageAllAppsScreen() {
            override fun createRepository(context: Context): SupervisionAppLimitsRepository =
                mockRepository
        }
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val mockPackageManager = mock<PackageManager>()

    @Before
    fun setUp() {
        testFragment = CatalystFragment()
        FragmentController.of(testFragment).create().start().resume()

        mockLifeCycleContext =
            mock<PreferenceLifecycleContext>(
                useConstructor = withArguments(testFragment.requireContext()),
                defaultAnswer = CALLS_REAL_METHODS,
            )

        mockLifeCycleContext.stub {
            on { preferenceScreenKey } doReturn preferenceScreenCreator.bindingKey
            on { lifecycleOwner } doReturn testFragment
            on { lifecycleScope } doReturn TestScope(UnconfinedTestDispatcher())
            on { registerForActivityResult(any<StartActivityForResult>(), any()) } doReturn
                mockActivityResultLauncher
            on { packageManager } doReturn mockPackageManager
            on { getSystemService(SupervisionManager::class.java) } doReturn mockSupervisionManager
        }
        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any<Intent>(), any<Int>(), any<Int>()) } doReturn
                listOf(android.content.pm.ResolveInfo())
        }

        val apps = listOf(appB, appA, appC, appD)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(apps) }

        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)
    }

    @Test
    fun tags() {
        assertThat(preferenceScreenCreator.tags(context)).asList().contains(APP_FUNCTION_APPS)
    }

    @Test
    fun key() {
        assertThat(preferenceScreenCreator.key).isEqualTo(SupervisionManageAllAppsScreen.KEY)
    }

    @Test
    fun getTitle() {
        assertThat(preferenceScreenCreator.title)
            .isEqualTo(R.string.supervision_manage_all_apps_title)
    }

    @Test
    fun getPurpose() {
        assertThat(preferenceScreenCreator.purpose)
            .isEqualTo(R.string.supervision_manage_all_apps_purpose)
    }

    @Test
    fun getIcon() {
        assertThat(preferenceScreenCreator.icon).isEqualTo(R.drawable.ic_hourglass_empty)
    }

    @Test
    fun getHighlightMenuKey() {
        assertThat(preferenceScreenCreator.highlightMenuKey)
            .isEqualTo(R.string.menu_key_supervision)
    }

    @Test
    fun getMetricsCategory() {
        assertThat(preferenceScreenCreator.getMetricsCategory())
            .isEqualTo(SettingsEnums.SUPERVISION_MANAGE_ALL_APPS)
    }

    @Test
    fun onCreate_addsInstalledAppsToGroup() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(4)
        // Default sort is TIME_SPENT_TODAY: B (2h), A (1.5h), D (15m), C (Blocked)
        assertThat(preferenceGroup.getPreference(0).title).isEqualTo("App B")
        assertThat(preferenceGroup.getPreference(0).summary).isEqualTo("2 hr")
        assertThat(preferenceGroup.getPreference(1).title).isEqualTo("App A")
        assertThat(preferenceGroup.getPreference(1).summary).isEqualTo("1 hr 30 min")
        assertThat(preferenceGroup.getPreference(2).title).isEqualTo("App D")
        assertThat(preferenceGroup.getPreference(2).summary).isEqualTo("15 min")
        assertThat(preferenceGroup.getPreference(3).title).isEqualTo("App C")
        assertThat(preferenceGroup.getPreference(3).summary)
            .isEqualTo(context.getString(R.string.supervision_app_limits_blocked_app_summary))
    }

    @Test
    fun onCreate_sortOptionName_sortsByName() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setSortOption(SortOption.NAME)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(4)
        // Assert on 'order' property because Robolectric PreferenceGroup does not dynamically
        // re-order indices.
        assertThat(preferenceGroup.findPreference<Preference>(appA.packageName)?.order).isEqualTo(0)
        assertThat(preferenceGroup.findPreference<Preference>(appB.packageName)?.order).isEqualTo(1)
        assertThat(preferenceGroup.findPreference<Preference>(appC.packageName)?.order).isEqualTo(2)
        assertThat(preferenceGroup.findPreference<Preference>(appD.packageName)?.order).isEqualTo(3)
    }

    @Test
    fun onCreate_sortOptionRecentlyInstalled_sortsByRecentlyInstalled() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setSortOption(SortOption.RECENTLY_INSTALLED)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(4)
        assertThat(preferenceGroup.findPreference<Preference>(appD.packageName)?.order).isEqualTo(0)
        assertThat(preferenceGroup.findPreference<Preference>(appA.packageName)?.order).isEqualTo(1)
        assertThat(preferenceGroup.findPreference<Preference>(appC.packageName)?.order).isEqualTo(2)
        assertThat(preferenceGroup.findPreference<Preference>(appB.packageName)?.order).isEqualTo(3)
    }

    @Test
    fun onCreate_sortOptionRecentlyInstalled_showsDateSummary() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setSortOption(SortOption.RECENTLY_INSTALLED)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(4)

        // Retrieve all preferences by key instead of index because Robolectric PreferenceGroup does
        // not dynamically re - order children indices when their 'order' changes (it retains the
        // original Name-sorted insertion order: A, B, C).
        val preferenceA = preferenceGroup.findPreference<Preference>(appA.packageName)!!
        val preferenceB = preferenceGroup.findPreference<Preference>(appB.packageName)!!
        val preferenceC = preferenceGroup.findPreference<Preference>(appC.packageName)!!
        val preferenceD = preferenceGroup.findPreference<Preference>(appD.packageName)!!

        // App D is newest. Date summary.
        val expectedDateD =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(appD.installationTime)
        assertThat(preferenceD.summary).isEqualTo(expectedDateD)

        // App A is second newest. It has usage duration, but sorted by recently installed, so date
        // summary
        // should take precedence.
        val expectedDateA =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(appA.installationTime)
        assertThat(preferenceA.summary).isEqualTo(expectedDateA)

        // App C is blocked. Sorted by recently installed, so date summary should take precedence
        // (Blocked is NOT shown).
        val expectedDateC =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(appC.installationTime)
        assertThat(preferenceC.summary).isEqualTo(expectedDateC)

        // App B is oldest. Standard date summary.
        val expectedDateB =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(appB.installationTime)
        assertThat(preferenceB.summary).isEqualTo(expectedDateB)
    }

    @Test
    fun onCreate_sortOptionTimeSpentToday_sortsByTimeSpentToday() {
        val appD =
            AppItemData(
                appName = "App D",
                icon = ColorDrawable(Color.YELLOW),
                packageName = "com.app.d",
                installationTime = Instant.parse("2026-01-04T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder("com.app.d", PackageUsagePolicy.TYPE_BLOCKED)
                        .build(),
                usageDuration = Duration.ofHours(3), // High usage but blocked
            )
        val appE =
            AppItemData(
                appName = "App E",
                icon = ColorDrawable(Color.CYAN),
                packageName = "com.app.e",
                installationTime = Instant.parse("2026-01-05T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder("com.app.e", PackageUsagePolicy.TYPE_ALLOWED)
                        .build(),
                usageDuration = Duration.ofMinutes(90), // Same as App A (1.5h)
            )
        val appF =
            AppItemData(
                appName = "App F",
                icon = ColorDrawable(Color.MAGENTA),
                packageName = "com.app.f",
                installationTime = Instant.parse("2026-01-06T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder("com.app.f", PackageUsagePolicy.TYPE_BLOCKED)
                        .build(),
                usageDuration = Duration.ofHours(3), // Same as App D (3h)
            )
        // Insert in scrambled order to verify sorting works and is stable
        val testApps = listOf(appB, appE, appA, appF, appD, appC)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        // Clear the ViewModelStore to force recreation of the ViewModel with the new stub
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        // Retrieve the new ViewModel instance created by onCreate
        fragmentViewModel = ViewModelProvider(testFragment).get(ManageAllAppsViewModel::class.java)

        fragmentViewModel.setSortOption(SortOption.TIME_SPENT_TODAY)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(6)
        // Allowed apps first:
        // 1. B (2h)
        // 2. A (1.5h, "App A") - same time spent as E, but alphabetically first
        // 3. E (1.5h, "App E")
        assertThat(preferenceGroup.findPreference<Preference>(appB.packageName)?.order).isEqualTo(0)
        assertThat(preferenceGroup.findPreference<Preference>(appA.packageName)?.order).isEqualTo(1)
        assertThat(preferenceGroup.findPreference<Preference>(appE.packageName)?.order).isEqualTo(2)
        // Blocked apps next:
        // 4. D (3h, "App D") - same time spent as F, but alphabetically first
        // 5. F (3h, "App F")
        // 6. C (0h, "App C")
        assertThat(preferenceGroup.findPreference<Preference>(appD.packageName)?.order).isEqualTo(3)
        assertThat(preferenceGroup.findPreference<Preference>(appF.packageName)?.order).isEqualTo(4)
        assertThat(preferenceGroup.findPreference<Preference>(appC.packageName)?.order).isEqualTo(5)
    }

    @Test
    fun onCreate_sortOptionTimeSpentToday_showsTimeSummary() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setSortOption(SortOption.TIME_SPENT_TODAY)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(4)

        val preferenceA = preferenceGroup.findPreference<Preference>(appA.packageName)!!
        val preferenceB = preferenceGroup.findPreference<Preference>(appB.packageName)!!
        val preferenceC = preferenceGroup.findPreference<Preference>(appC.packageName)!!
        val preferenceD = preferenceGroup.findPreference<Preference>(appD.packageName)!!

        // App A: 1 hr 30 min
        assertThat(preferenceA.summary).isEqualTo("1 hr 30 min")

        // App B: 2 hr
        assertThat(preferenceB.summary).isEqualTo("2 hr")

        // App C: Blocked (Blocked summary should take precedence over usage duration)
        assertThat(preferenceC.summary)
            .isEqualTo(context.getString(R.string.supervision_app_limits_blocked_app_summary))

        // App D: 15 min
        assertThat(preferenceD.summary).isEqualTo("15 min")
    }

    @Test
    fun onCreate_appLimitReached_showsTimesUpSummary() {
        val appLimitedReached =
            AppItemData(
                appName = "App Limited Reached",
                icon = ColorDrawable(Color.YELLOW),
                packageName = "com.app.limited.reached",
                installationTime = Instant.parse("2026-01-04T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder(
                            "com.app.limited.reached",
                            PackageUsagePolicy.TYPE_TIME_LIMIT,
                        )
                        .setTimeLimit(Duration.ofHours(1))
                        .build(),
                usageDuration = Duration.ofHours(1), // Limit reached
            )
        val testApps = listOf(appLimitedReached)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)

        val preferenceReached =
            preferenceGroup.findPreference<Preference>(appLimitedReached.packageName)!!

        // Reached -> "Time's up"
        assertThat(preferenceReached.summary)
            .isEqualTo(context.getString(R.string.supervision_app_limit_time_limit_reached_summary))
    }

    @Test
    fun onCreate_appLimitNotReached_showsUsageSummary() {
        val appLimitedNotReached =
            AppItemData(
                appName = "App Limited Not Reached",
                icon = ColorDrawable(Color.BLUE),
                packageName = "com.app.limited.notreached",
                installationTime = Instant.parse("2026-01-04T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder(
                            "com.app.limited.notreached",
                            PackageUsagePolicy.TYPE_TIME_LIMIT,
                        )
                        .setTimeLimit(Duration.ofHours(2))
                        .build(),
                usageDuration = Duration.ofHours(1), // Limit not reached
            )
        val testApps = listOf(appLimitedNotReached)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)

        val preferenceNotReached =
            preferenceGroup.findPreference<Preference>(appLimitedNotReached.packageName)!!

        // Not reached -> Usage duration ("1 hr")
        assertThat(preferenceNotReached.summary).isEqualTo("1 hr")
    }

    @Test
    fun onCreate_sortOptionRecentlyInstalled_limitReached_showsDateSummary() {
        val appLimitedReached =
            AppItemData(
                appName = "App Limited Reached",
                icon = ColorDrawable(Color.YELLOW),
                packageName = "com.app.limited.reached",
                installationTime = Instant.parse("2026-01-04T00:00:00Z"),
                policy =
                    PackageUsagePolicy.Builder(
                            "com.app.limited.reached",
                            PackageUsagePolicy.TYPE_TIME_LIMIT,
                        )
                        .setTimeLimit(Duration.ofHours(1))
                        .build(),
                usageDuration = Duration.ofHours(1), // Limit reached
            )
        val testApps = listOf(appLimitedReached)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        // Retrieve the ViewModel again because onCreate recreated it after we cleared the store.
        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)

        fragmentViewModel.setSortOption(SortOption.RECENTLY_INSTALLED)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        val preference = preferenceGroup.getPreference(0)

        // Sorted by recently installed, so date summary should take precedence (Limit reached is
        // NOT shown).
        val expectedDate =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(appLimitedReached.installationTime)
        assertThat(preference.summary).isEqualTo(expectedDate)
    }

    @Test
    fun onCreate_filterOptionBlocked_showsOnlyBlockedApps() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setFilterOption(ManageAllAppsViewModel.FilterOption.BLOCKED)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        assertThat(preferenceGroup.getPreference(0).title).isEqualTo("App C")
    }

    @Test
    fun onCreate_filterOptionWithLimits_showsOnlyAppsWithLimits() {
        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        fragmentViewModel.setFilterOption(ManageAllAppsViewModel.FilterOption.WITH_LIMITS)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        assertThat(preferenceGroup.getPreference(0).title).isEqualTo("App D")
    }

    @Test
    fun onCreate_filterOptionBlocked_noBlockedApps_showsZeroState() {
        val testApps = listOf(appA, appB)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)

        fragmentViewModel.setFilterOption(ManageAllAppsViewModel.FilterOption.BLOCKED)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        val pref = preferenceGroup.getPreference(0)
        assertThat(pref).isInstanceOf(ZeroStatePreference::class.java)
        assertThat(pref.title)
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_no_blocked_apps))
        assertThat(shadowOf(pref.icon).createdFromResId).isEqualTo(R.drawable.ic_block_24px)
    }

    @Test
    fun onCreate_filterOptionWithLimits_noAppsWithLimits_showsZeroState() {
        val testApps = listOf(appA, appB)
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(testApps) }
        testFragment.viewModelStore.clear()

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)

        fragmentViewModel.setFilterOption(ManageAllAppsViewModel.FilterOption.WITH_LIMITS)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        val pref = preferenceGroup.getPreference(0)
        assertThat(pref).isInstanceOf(ZeroStatePreference::class.java)
        assertThat(pref.title)
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_no_apps_with_limits))
        assertThat(shadowOf(pref.icon).createdFromResId).isEqualTo(R.drawable.ic_hourglass_top)
    }

    @Test
    fun onPreferenceClick_credentialFailed_doesNotNavigateToAppEditorFragment() {
        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        val preference = AppLimitPreference(context).apply { key = appA.packageName }

        preferenceScreenCreator.onPreferenceClick(preference)

        val intentCaptor = argumentCaptor<Intent>()
        verify(mockActivityResultLauncher).launch(intentCaptor.capture())

        preferenceScreenCreator.onConfirmCredentials(ActivityResult(Activity.RESULT_CANCELED, null))

        assertThat(shadowOf(testFragment.activity).nextStartedActivity).isNull()
    }

    @Test
    fun onPreferenceClick_credentialPassed_navigatesToAppEditorFragment() {
        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        val preference = AppLimitPreference(context).apply { key = appA.packageName }

        preferenceScreenCreator.onPreferenceClick(preference)

        val intentCaptor = argumentCaptor<Intent>()
        verify(mockActivityResultLauncher).launch(intentCaptor.capture())

        preferenceScreenCreator.onConfirmCredentials(ActivityResult(Activity.RESULT_OK, null))

        val startedIntent = shadowOf(testFragment.activity).nextStartedActivity
        assertThat(startedIntent).isNotNull()
        assertThat(startedIntent!!.getStringExtra(":settings:show_fragment"))
            .isEqualTo(CatalystFragment::class.java.name)
    }

    @Test
    fun onActivityResult_resultOk_refreshesPolicy() {
        runBlocking {
            val testPackageName = appA.packageName
            val mockPolicy = mock<PackageUsagePolicy>()
            whenever(mockPolicy.getPackageName()).thenReturn(testPackageName)
            whenever(mockRepository.getPolicies()).thenReturn(listOf(mockPolicy))

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val data =
                Intent().putExtra(SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY, mockPolicy)

            val handled =
                preferenceScreenCreator.onActivityResult(
                    mockLifeCycleContext,
                    SupervisionManageAllAppsScreen.REQUEST_CODE_APP_LIMIT_EDITOR,
                    Activity.RESULT_OK,
                    data,
                )

            assertThat(handled).isTrue()
        }
    }

    @Test
    fun onActivityResult_wrongRequestCode_doesNothing() {
        runBlocking {
            val testPackageName = appA.packageName
            val mockPolicy = mock<PackageUsagePolicy>()
            whenever(mockPolicy.getPackageName()).thenReturn(testPackageName)

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val data =
                Intent().putExtra(SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY, mockPolicy)

            val handled =
                preferenceScreenCreator.onActivityResult(
                    mockLifeCycleContext,
                    999, // Wrong request code
                    Activity.RESULT_OK,
                    data,
                )

            assertThat(handled).isFalse()
            verify(mockRepository, never()).getPolicies()
        }
    }

    @Test
    fun getSummary_supervisionDisabled_returnsDisabledSummary() {
        whenever(mockSupervisionManager.isSupervisionEnabled()).thenReturn(false)

        val summary = preferenceScreenCreator.getSummary(mockLifeCycleContext)

        assertThat(summary).isEqualTo("Block apps & set limits")
    }

    @Test
    fun getSummary_noPolicies_returnsNone() {
        whenever(mockSupervisionManager.isSupervisionEnabled()).thenReturn(true)
        whenever(mockSupervisionManager.getPolicies()).thenReturn(emptyList())

        val summary = preferenceScreenCreator.getSummary(mockLifeCycleContext)

        assertThat(summary).isEqualTo("None")
    }

    @Test
    fun getSummary_hasAllowedPolicyOnly_returnsNone() {
        whenever(mockSupervisionManager.isSupervisionEnabled()).thenReturn(true)
        val mockPolicy = mock<PackageUsagePolicy>()
        whenever(mockPolicy.type).thenReturn(PackageUsagePolicy.TYPE_ALLOWED)
        whenever(mockSupervisionManager.getPolicies()).thenReturn(listOf(mockPolicy))

        val summary = preferenceScreenCreator.getSummary(mockLifeCycleContext)

        assertThat(summary).isEqualTo("None")
    }

    @Test
    fun getSummary_hasBlockedPolicy_returnsAppLimitsSet() {
        whenever(mockSupervisionManager.isSupervisionEnabled()).thenReturn(true)
        val mockPolicy = mock<PackageUsagePolicy>()
        whenever(mockPolicy.type).thenReturn(PackageUsagePolicy.TYPE_BLOCKED)
        whenever(mockSupervisionManager.getPolicies()).thenReturn(listOf(mockPolicy))

        val summary = preferenceScreenCreator.getSummary(mockLifeCycleContext)

        assertThat(summary).isEqualTo("App limits set")
    }

    @Test
    fun getSummary_hasTimeLimitPolicy_returnsAppLimitsSet() {
        whenever(mockSupervisionManager.isSupervisionEnabled()).thenReturn(true)
        val mockPolicy = mock<PackageUsagePolicy>()
        whenever(mockPolicy.type).thenReturn(PackageUsagePolicy.TYPE_TIME_LIMIT)
        whenever(mockSupervisionManager.getPolicies()).thenReturn(listOf(mockPolicy))

        val summary = preferenceScreenCreator.getSummary(mockLifeCycleContext)

        assertThat(summary).isEqualTo("App limits set")
    }
}
