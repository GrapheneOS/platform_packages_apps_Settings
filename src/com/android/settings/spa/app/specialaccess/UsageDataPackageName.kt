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

package com.android.settings.spa.app.specialaccess

import android.Manifest
import android.content.Context
import android.os.Process
import android.os.UserHandle
import com.android.settings.R
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.unsafe
import com.android.settingslib.spaprivileged.model.app.AppListRepository
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.android.settingslib.spaprivileged.model.app.PackageManagers

/**
 * Provides a list of package names for applications that request "Usage Access" special access.
 *
 * @property excludeSystemApps Whether to exclude system applications from the returned options.
 */
internal open class UsageDataPackageName(private val excludeSystemApps: Boolean = true) :
    DirectFiniteOptionsType<String> {

    override val externalType: EType<String> = EType.String

    override fun getDescription(context: Context): String =
        context.getString(R.string.usage_data_package_type_description)

    override fun getKey(): String {
        val appsFilter = if (excludeSystemApps) "non-system" else "all"
        return "UsageDataPackageName:$appsFilter"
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

        val permissionPackages = PackageManagers.getAppOpPermissionPackages(userId, PERMISSION)

        val filteredAppList =
            appList.filter { appInfo ->
                val isSystemOrRootUid =
                    UserHandle.getAppId(appInfo.uid) in listOf(Process.SYSTEM_UID, Process.ROOT_UID)
                !isSystemOrRootUid && appInfo.packageName in permissionPackages
            }

        return filteredAppList.map { appInfo ->
            appInfo.packageName.safe() to
                (appInfo.loadLabel(pm)?.toString()?.unsafe() ?: appInfo.packageName.safe())
        }
    }

    companion object : UsageDataPackageName() {
        private const val PERMISSION: String = Manifest.permission.PACKAGE_USAGE_STATS
    }
}
