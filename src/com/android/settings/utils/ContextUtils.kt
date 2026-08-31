/*
 * Copyright (C) 2024 The Android Open Source Project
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
import android.content.Context
import java.util.Locale

/** Returns the locale of context. */
fun Context.getLocale(): Locale {
    val configuration = resources.configuration ?: return Locale.getDefault()
    val locales = configuration.locales
    return if (locales.isEmpty) configuration.locale else locales.get(0)
}

/** Returns the top running task info, or null if unavailable. */
fun Context?.getTopRunningTask(): ActivityManager.RunningTaskInfo? =
    this?.getSystemService(ActivityManager::class.java)?.getRunningTasks(1)?.firstOrNull()

/** Returns whether there is only one activity in the top running task. */
fun Context?.isOnlyOneActivityInTask(): Boolean = getTopRunningTask()?.numActivities == 1

/** Returns whether the current package is the base activity of the top running task. */
fun Context?.isPackageRunOnTop(): Boolean {
    val currentPackage = this?.packageName ?: return false
    return getTopRunningTask()?.baseActivity?.packageName == currentPackage
}
