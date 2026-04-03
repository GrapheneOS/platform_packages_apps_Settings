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

package com.android.settings.supervision.applimits.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import com.android.settingslib.supervision.SupervisionLog.TAG
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A repository interface for accessing and formatting app limits information. */
interface SupervisionAppLimitsRepository {
    /** Returns a list of installed apps on the device. */
    suspend fun getInstalledApps(): List<AppItemData>
}

class SupervisionAppLimitsRepositoryImpl(private val context: Context) :
    SupervisionAppLimitsRepository {
    override suspend fun getInstalledApps(): List<AppItemData> =
        withContext(Dispatchers.IO) {
            val packageManager = context.packageManager
            val homeIntent =
                Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_HOME) }
            val launcherIntent =
                Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            // Include the parent disabled apps in the list, so they can be re-enabled by the users.
            val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()
            val resolveInfoFlags = PackageManager.ResolveInfoFlags.of(flags)
            val packageNames = buildSet {
                packageManager.queryIntentActivities(homeIntent, resolveInfoFlags).mapNotNullTo(
                    this
                ) {
                    it.activityInfo.packageName
                }
                packageManager.queryIntentActivities(launcherIntent, resolveInfoFlags).mapNotNullTo(
                    this
                ) {
                    it.activityInfo.packageName
                }
            }

            val apps = packageNames.mapNotNull { packageName ->
                try {
                    val packageInfo =
                        packageManager.getPackageInfo(
                            packageName,
                            PackageManager.PackageInfoFlags.of(flags),
                        )
                    AppItemData(
                        appName = packageInfo.applicationInfo?.loadLabel(packageManager).toString(),
                        icon = packageInfo.applicationInfo?.loadIcon(packageManager),
                        packageName = packageName,
                        installationTime = Instant.ofEpochMilli(packageInfo.firstInstallTime),
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Error getting app info for package: $packageName", e)
                    null
                }
            }
            apps
        }
}
