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

package com.android.settings.applications.specialaccess

import android.Manifest.permission.SCHEDULE_EXACT_ALARM
import android.Manifest.permission.USE_EXACT_ALARM
import android.app.AlarmManager
import android.app.compat.CompatChanges
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
import android.os.PowerExemptionManager
import android.os.UserHandle
import com.android.settings.R
import com.android.settings.applications.isPermissionRequested
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.unsafe
import com.android.settingslib.spaprivileged.model.app.AppListRepository
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.android.settingslib.spaprivileged.model.app.userHandle

/**
 * Provides a list of package names for applications that request "Alarms & Reminders" special
 * access.
 *
 * @property excludeSystemApps Whether to exclude system applications from the returned options.
 */
internal open class AlarmsAndRemindersPackageName(private val excludeSystemApps: Boolean = false) :
    DirectFiniteOptionsType<String> {

    override val externalType: EType<String> = EType.String

    override fun getDescription(context: Context): String =
        context.getString(R.string.alarms_and_reminders_package_type_description)

    override fun getKey(): String {
        val appsFilter = if (excludeSystemApps) "non-system" else "all"
        return "AlarmsAndRemindersPackageName:$appsFilter"
    }

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext
    ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> {
        val pm = context.packageManager
        val userId = UserHandle.myUserId()
        val repository: AppListRepository = AppListRepositoryImpl(context)

        val appList = repository.loadAndMaybeExcludeSystemApps(userId, excludeSystemApps)
        if (appList.isEmpty()) return emptyList()

        val packageInfoMap =
            pm.getInstalledPackagesAsUser(
                    PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                    userId,
                )
                .associateBy { it.packageName }

        val powerExemptionManager = context.getSystemService(PowerExemptionManager::class.java)
        val allowListedUids =
            powerExemptionManager?.getAllowListedAppIds(true)?.toSet() ?: emptySet()

        val filteredAppList =
            appList.filter { appInfo ->
                if (appInfo.packageName == context.packageName) return@filter false
                val packageInfo = packageInfoMap[appInfo.packageName] ?: return@filter false
                val isPowerAllowListed = appInfo.uid in allowListedUids
                alarmsAndRemindersFilter(appInfo, packageInfo, isPowerAllowListed)
            }

        return filteredAppList.map { appInfo ->
            appInfo.packageName.safe() to
                (appInfo.loadLabel(pm)?.toString()?.unsafe() ?: appInfo.packageName.safe())
        }
    }

    private fun alarmsAndRemindersFilter(
        appInfo: ApplicationInfo,
        packageInfo: PackageInfo,
        isPowerAllowListed: Boolean,
    ): Boolean {
        val hasRequestScheduleExactAlarmPermission =
            isPermissionRequested(packageInfo, SCHEDULE_EXACT_ALARM) &&
                CompatChanges.isChangeEnabled(
                    AlarmManager.REQUIRE_EXACT_ALARM_PERMISSION,
                    appInfo.packageName,
                    appInfo.userHandle,
                )
        val hasRequestUseExactAlarm =
            isPermissionRequested(packageInfo, USE_EXACT_ALARM) &&
                CompatChanges.isChangeEnabled(
                    AlarmManager.ENABLE_USE_EXACT_ALARM,
                    appInfo.packageName,
                    appInfo.userHandle,
                )
        val isTrumped =
            hasRequestScheduleExactAlarmPermission &&
                (hasRequestUseExactAlarm || isPowerAllowListed)

        return hasRequestScheduleExactAlarmPermission && !isTrumped
    }

    companion object : AlarmsAndRemindersPackageName()
}
