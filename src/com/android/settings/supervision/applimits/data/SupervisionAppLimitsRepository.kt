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

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.SupervisionManager
import android.app.usage.AppUsageDurationQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.util.Log
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.Utils as SettingsLibUtils
import com.android.settingslib.supervision.SupervisionLog.TAG
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/** A repository interface for accessing and formatting app limits information. */
interface SupervisionAppLimitsRepository {
    /** Returns a list of installed apps on the device. */
    suspend fun loadInstalledApps(): List<AppItemData>

    /** Returns a list of package usage policies on the device. */
    suspend fun getPolicies(): List<PackageUsagePolicy>

    /** Sets a package usage policy on the device. */
    suspend fun setPolicy(policy: PackageUsagePolicy)

    /** Returns true if the package can be disabled/blocked by parental controls. */
    suspend fun canBeDisabled(packageName: String): Boolean

    /** Returns app data for a specific package name, policy, and usage duration. */
    suspend fun getAppData(
        packageName: String,
        policy: PackageUsagePolicy?,
        usageDuration: Duration = Duration.ZERO,
    ): AppItemData?

    /** Returns a map of package name to usage duration for the given time range. */
    suspend fun getAppUsageDurations(startTime: Long, endTime: Long): Map<String, Duration>
}

class SupervisionAppLimitsRepositoryImpl(private val context: Context) :
    SupervisionAppLimitsRepository {
    private val supervisionManager = context.getSystemService(SupervisionManager::class.java)

    override suspend fun loadInstalledApps(): List<AppItemData> =
        withContext(Dispatchers.IO) {
            val todayStart =
                LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val now = Instant.now().toEpochMilli()
            val usageDurations = getAppUsageDurations(todayStart, now)

            val policies = getPolicies()
            val policiesMap = policies.associateBy { it.getPackageName() }

            val packageManager = context.packageManager
            val homeIntent =
                Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_HOME) }
            val launcherIntent =
                Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            // Include the parent disabled apps in the list, so they can be re-enabled by the users.
            val resolveInfoFlags = PackageManager.ResolveInfoFlags.of(UNINSTALLED_PACKAGES_FLAGS)
            val packageNames = buildSet {
                packageManager.queryIntentActivities(homeIntent, resolveInfoFlags).forEach {
                    add(it.activityInfo.packageName)
                }
                packageManager.queryIntentActivities(launcherIntent, resolveInfoFlags).forEach {
                    add(it.activityInfo.packageName)
                }
            }
            packageNames
                .map { packageName ->
                    async {
                        getAppData(
                            packageName,
                            policiesMap[packageName],
                            usageDurations[packageName] ?: Duration.ZERO,
                        )
                    }
                }
                .awaitAll()
                .filterNotNull()
        }

    override suspend fun getPolicies(): List<PackageUsagePolicy> =
        withContext(Dispatchers.IO) {
            supervisionManager?.getPolicies()?.filterIsInstance<PackageUsagePolicy>() ?: emptyList()
        }

    override suspend fun setPolicy(policy: PackageUsagePolicy) {
        withContext(Dispatchers.IO) { supervisionManager?.setPolicy(policy) }
    }

    override suspend fun getAppData(
        packageName: String,
        policy: PackageUsagePolicy?,
        usageDuration: Duration,
    ): AppItemData? =
        withContext(Dispatchers.IO) {
            val packageManager = context.packageManager
            try {
                val packageInfo =
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(UNINSTALLED_PACKAGES_FLAGS),
                    )
                AppItemData(
                    appName = packageInfo.applicationInfo?.loadLabel(packageManager).toString(),
                    icon = packageInfo.applicationInfo?.loadIcon(packageManager),
                    packageName = packageName,
                    installationTime = Instant.ofEpochMilli(packageInfo.firstInstallTime),
                    policy = policy,
                    usageDuration = usageDuration,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error getting app info for package: $packageName", e)
                null
            }
        }

    override suspend fun canBeDisabled(packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            val appFeatureProvider = FeatureFactory.featureFactory.applicationFeatureProvider
            val keepEnabledPackages = appFeatureProvider.keepEnabledPackages
            val unsuspendablePackages =
                context.packageManager.getUnsuspendablePackages(arrayOf(packageName))
            if (
                (keepEnabledPackages as? Set<String>)?.contains(packageName) == true ||
                    unsuspendablePackages.contains(packageName) ||
                    isSystemAlarmApp(context, packageName)
            ) {
                return@withContext false
            }

            try {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                // Prevent disabling of apps signed with the system certificate.
                if (appInfo.isSignedWithPlatformKey) return@withContext false
                if (appInfo.isResourceOverlay) return@withContext false
                if (packageName in getHomePackages(context)) return@withContext false
                if (
                    SettingsLibUtils.isEssentialPackage(
                        context.resources,
                        context.packageManager,
                        packageName,
                    )
                )
                    return@withContext false
                if (isDisallowControl(context, appInfo)) return@withContext false
            } catch (e: Exception) {
                Log.e(TAG, "Error getting app info for package: $packageName", e)
            }

            true
        }

    private fun getHomePackages(context: Context): Set<String> {
        val homePackages = mutableSetOf<String>()
        val homeActivities = ArrayList<ResolveInfo>()
        val packageManager = context.packageManager
        packageManager.getHomeActivities(homeActivities)
        homeActivities
            .mapNotNull { it.activityInfo }
            .forEach { activityInfo ->
                homePackages.add(activityInfo.packageName)
                // Include any Home app proxies.
                activityInfo.metaData
                    ?.getString(ActivityManager.META_HOME_ALTERNATE)
                    ?.takeIf { signaturesMatch(packageManager, it, activityInfo.packageName) }
                    ?.let { homePackages.add(it) }
            }
        return homePackages
    }

    private fun signaturesMatch(
        packageManager: PackageManager,
        packageName1: String,
        packageName2: String,
    ): Boolean =
        try {
            packageManager.checkSignatures(packageName1, packageName2) >=
                PackageManager.SIGNATURE_MATCH
        } catch (e: Exception) {
            false
        }

    private fun isDisallowControl(context: Context, app: ApplicationInfo): Boolean =
        when {
            SettingsLibUtils.isDeviceProvisioningPackage(context.resources, app.packageName) -> true
            context
                .getSystemService(DevicePolicyManager::class.java)
                ?.isUninstallInQueue(app.packageName) == true -> true
            else ->
                context
                    .getSystemService(UserManager::class.java)
                    ?.hasBaseUserRestriction(
                        UserManager.DISALLOW_APPS_CONTROL,
                        UserHandle.getUserHandleForUid(app.uid),
                    ) == true
        }

    private fun isSystemAlarmApp(context: Context, packageName: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).setPackage(packageName)
        return context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .any { resolveInfo ->
                val appInfo = resolveInfo.activityInfo.applicationInfo
                (appInfo.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
            }
    }

    override suspend fun getAppUsageDurations(
        startTime: Long,
        endTime: Long,
    ): Map<String, Duration> =
        withContext(Dispatchers.IO) {
            if (!android.app.supervision.flags.Flags.enableSupervisionPackageUsageApis()) {
                return@withContext emptyMap()
            }
            val usageStatsManager =
                context.getSystemService(UsageStatsManager::class.java)
                    ?: return@withContext emptyMap()
            try {
                val query =
                    AppUsageDurationQuery.Builder(
                            startTime,
                            endTime,
                            UsageStatsManager.INTERVAL_DAILY,
                        )
                        .build()
                val durations = usageStatsManager.queryAppUsageDuration(query)
                durations.associate {
                    it.packageName to Duration.ofMillis(it.totalUsageDurationMillis)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying app usage duration", e)
                emptyMap()
            }
        }

    companion object {
        val UNINSTALLED_PACKAGES_FLAGS = PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()
    }
}
