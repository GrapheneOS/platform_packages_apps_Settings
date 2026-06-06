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

import android.Manifest.permission.CHANGE_WIFI_STATE
import android.Manifest.permission.NETWORK_SETTINGS
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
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

/**
 * Provides a list of package names for applications that request "Wi-Fi control" special access.
 *
 * @property excludeSystemApps Whether to exclude system applications from the returned options.
 */
internal open class WifiControlPackageName(private val excludeSystemApps: Boolean = false) :
    DirectFiniteOptionsType<String> {

    override val externalType: EType<String> = EType.String

    override fun getDescription(context: Context): String =
        context.getString(R.string.wifi_control_package_type_description)

    override fun getKey(): String {
        val appsFilter = if (excludeSystemApps) "non-system" else "all"
        return "WifiControlPackageName:$appsFilter"
    }

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext,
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

        val filteredAppList =
            appList.filter { appInfo ->
                if (appInfo.packageName == context.packageName) return@filter false
                val packageInfo = packageInfoMap[appInfo.packageName] ?: return@filter false
                wifiControlFilter(packageInfo)
            }

        return filteredAppList.map { appInfo ->
            appInfo.packageName.safe() to
                (appInfo.loadLabel(pm)?.toString()?.unsafe() ?: appInfo.packageName.safe())
        }
    }

    private fun wifiControlFilter(packageInfo: PackageInfo): Boolean {
        val requestsChangeWifiState = isPermissionRequested(packageInfo, CHANGE_WIFI_STATE)
        val requestsNetworkSettings = isPermissionRequested(packageInfo, NETWORK_SETTINGS)
        return requestsChangeWifiState && !requestsNetworkSettings
    }

    companion object : WifiControlPackageName()
}
