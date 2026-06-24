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

import android.app.supervision.PackageUsagePolicy
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.TextView
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel.SortOption
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class AppLimitPreferenceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var preference: AppLimitPreference

    @Before
    fun setUp() {
        preference = AppLimitPreference(context)
    }

    @Test
    fun setAppItemData_noLimit_setsCorrectWidgetLayoutAndSummary() {
        val app =
            AppItemData(
                appName = "App A",
                packageName = "com.app.a",
                icon = ColorDrawable(Color.RED),
                installationTime = Instant.now(),
                policy =
                    PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_ALLOWED)
                        .build(),
                isSystemApp = false,
                usageDuration = Duration.ofMinutes(30),
            )

        preference.setAppItemData(app, SortOption.NAME)

        assertThat(preference.widgetLayoutResource).isEqualTo(0)
        assertThat(preference.summary.toString()).isEqualTo("30 min")
    }

    @Test
    fun setAppItemData_blocked_setsCorrectWidgetLayoutAndSummary() {
        val app =
            AppItemData(
                appName = "App A",
                packageName = "com.app.a",
                icon = ColorDrawable(Color.RED),
                installationTime = Instant.now(),
                policy =
                    PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_BLOCKED)
                        .build(),
                isSystemApp = false,
                usageDuration = Duration.ofMinutes(30),
            )

        preference.setAppItemData(app, SortOption.NAME)

        assertThat(preference.widgetLayoutResource)
            .isEqualTo(R.layout.supervision_app_limit_preference_blocked)
        assertThat(preference.summary.toString())
            .isEqualTo(context.getString(R.string.supervision_app_limits_blocked_app_summary))
    }

    @Test
    fun setAppItemData_timeLimitNotReached_setsCorrectSummary() {
        val app =
            AppItemData(
                appName = "App A",
                packageName = "com.app.a",
                icon = ColorDrawable(Color.RED),
                installationTime = Instant.now(),
                policy =
                    PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_TIME_LIMIT)
                        .setTimeLimit(Duration.ofMinutes(15))
                        .build(),
                isSystemApp = false,
                usageDuration = Duration.ofMinutes(10),
            )

        preference.setAppItemData(app, SortOption.NAME)

        assertThat(preference.widgetLayoutResource)
            .isEqualTo(R.layout.supervision_app_limit_preference_time_limit)
        assertThat(preference.summary.toString())
            .isEqualTo("10 min") // Summary is usage duration since limit is not reached
    }

    @Test
    fun setAppItemData_timeLimitReached_setsTimeLimitReachedSummary() {
        val app =
            AppItemData(
                appName = "App A",
                packageName = "com.app.a",
                icon = ColorDrawable(Color.RED),
                installationTime = Instant.now(),
                policy =
                    PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_TIME_LIMIT)
                        .setTimeLimit(Duration.ofMinutes(15))
                        .build(),
                isSystemApp = false,
                usageDuration = Duration.ofMinutes(30),
            )

        preference.setAppItemData(app, SortOption.NAME)

        assertThat(preference.widgetLayoutResource)
            .isEqualTo(R.layout.supervision_app_limit_preference_time_limit)
        assertThat(preference.summary.toString())
            .isEqualTo(context.getString(R.string.supervision_app_limit_time_limit_reached_summary))
    }

    @Test
    fun onBindViewHolder_timeLimit_bindsNarrowDuration() {
        val app =
            AppItemData(
                appName = "App A",
                packageName = "com.app.a",
                icon = ColorDrawable(Color.RED),
                installationTime = Instant.now(),
                policy =
                    PackageUsagePolicy.Builder("com.app.a", PackageUsagePolicy.TYPE_TIME_LIMIT)
                        .setTimeLimit(Duration.ofMinutes(75)) // 1h 15m
                        .build(),
                isSystemApp = false,
            )
        preference.setAppItemData(app, SortOption.NAME)

        val mockHolder = mock<PreferenceViewHolder>()
        val dummyView = View(context)
        val itemViewField = ViewHolder::class.java.getDeclaredField("itemView")
        itemViewField.isAccessible = true
        itemViewField.set(mockHolder, dummyView)

        val limitText = TextView(context)
        whenever(mockHolder.findViewById(R.id.supervision_app_limit_preference_time_limit_text))
            .thenReturn(limitText)

        preference.onBindViewHolder(mockHolder)

        assertThat(limitText.text.toString()).isEqualTo("1h 15m")
    }
}
