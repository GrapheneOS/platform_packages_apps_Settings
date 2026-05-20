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

import android.content.Context
import android.nfc.NfcAdapter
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

/**
 * Provides a list of package names for applications that support launching via NFC tag.
 *
 * @property excludeSystemApps Whether to exclude system applications from the returned options.
 */
internal open class NfcTagAppsPackageName(private val excludeSystemApps: Boolean = false) :
    DirectFiniteOptionsType<String> {

    override val externalType: EType<String> = EType.String

    override fun getDescription(context: Context): String =
        context.getString(R.string.nfc_tag_apps_package_type_description)

    override fun getKey(): String {
        val appsFilter = if (excludeSystemApps) "non-system" else "all"
        return "NfcTagAppsPackageName:$appsFilter"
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

        val nfcAdapter = NfcAdapter.getDefaultAdapter(context) ?: return emptyList()
        if (!nfcAdapter.isTagIntentAppPreferenceSupported) return emptyList()

        val supportedPackages = nfcAdapter.getTagIntentAppPreferenceForUser(userId).keys

        val filteredAppList = appList.filter { appInfo -> appInfo.packageName in supportedPackages }

        return filteredAppList.map { appInfo ->
            appInfo.packageName.safe() to
                (appInfo.loadLabel(pm)?.toString()?.unsafe() ?: appInfo.packageName.safe())
        }
    }

    companion object : NfcTagAppsPackageName()
}
