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

package com.android.settings.utils

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContextUtilsTest {

    @Test
    fun getTopRunningTask_nullContext_returnsNull() {
        val context: Context? = null
        assertThat(context.getTopRunningTask()).isNull()
    }

    @Test
    fun getTopRunningTask_nullActivityManager_returnsNull() {
        val context =
            mock<Context> { on { getSystemService(ActivityManager::class.java) } doReturn null }

        assertThat(context.getTopRunningTask()).isNull()
    }

    @Test
    fun getTopRunningTask_emptyTasks_returnsNull() {
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn emptyList() }
        val context =
            mock<Context> {
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.getTopRunningTask()).isNull()
    }

    @Test
    fun getTopRunningTask_hasTasks_returnsFirstTask() {
        val task = ActivityManager.RunningTaskInfo()
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn listOf(task) }
        val context =
            mock<Context> {
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.getTopRunningTask()).isSameInstanceAs(task)
    }

    @Test
    fun isOnlyOneActivityInTask_nullContext_returnsFalse() {
        val context: Context? = null
        assertThat(context.isOnlyOneActivityInTask()).isFalse()
    }

    @Test
    fun isOnlyOneActivityInTask_noTasks_returnsFalse() {
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn emptyList() }
        val context =
            mock<Context> {
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isOnlyOneActivityInTask()).isFalse()
    }

    @Test
    fun isOnlyOneActivityInTask_singleActivity_returnsTrue() {
        val task = ActivityManager.RunningTaskInfo().apply { numActivities = 1 }
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn listOf(task) }
        val context =
            mock<Context> {
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isOnlyOneActivityInTask()).isTrue()
    }

    @Test
    fun isOnlyOneActivityInTask_multipleActivities_returnsFalse() {
        val task = ActivityManager.RunningTaskInfo().apply { numActivities = 2 }
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn listOf(task) }
        val context =
            mock<Context> {
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isOnlyOneActivityInTask()).isFalse()
    }

    @Test
    fun isPackageRunOnTop_nullContext_returnsFalse() {
        val context: Context? = null
        assertThat(context.isPackageRunOnTop()).isFalse()
    }

    @Test
    fun isPackageRunOnTop_noTasks_returnsFalse() {
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn emptyList() }
        val context =
            mock<Context> {
                on { packageName } doReturn "com.android.settings"
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isPackageRunOnTop()).isFalse()
    }

    @Test
    fun isPackageRunOnTop_packageMatches_returnsTrue() {
        val task =
            ActivityManager.RunningTaskInfo().apply {
                baseActivity =
                    ComponentName("com.android.settings", "com.android.settings.Settings")
            }
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn listOf(task) }
        val context =
            mock<Context> {
                on { packageName } doReturn "com.android.settings"
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isPackageRunOnTop()).isTrue()
    }

    @Test
    fun isPackageRunOnTop_packageMismatch_returnsFalse() {
        val task =
            ActivityManager.RunningTaskInfo().apply {
                baseActivity = ComponentName("com.other.app", "com.other.app.MainActivity")
            }
        val activityManager =
            mock<ActivityManager> { on { getRunningTasks(1) } doReturn listOf(task) }
        val context =
            mock<Context> {
                on { packageName } doReturn "com.android.settings"
                on { getSystemService(ActivityManager::class.java) } doReturn activityManager
            }

        assertThat(context.isPackageRunOnTop()).isFalse()
    }
}
