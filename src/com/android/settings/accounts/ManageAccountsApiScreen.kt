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

package com.android.settings.accounts

import android.content.ContentResolver
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(ManageAccountsApiScreen.KEY)
class ManageAccountsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCOUNTS_AND_BACKUP,
        fragment = ManageAccountsDashboardFragment::class,
        purpose = R.string.manage_accounts_purpose,
        alreadyPartiallyMigrated = ManageAccountsScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }

        preference(
            key = AUTO_SYNC_KEY,
            purpose = R.string.auto_sync_account_purpose,
            type = AnyBoolean,
            introducedVersion = IntroducedVersion.API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)

            get {
                execute { ContentResolver.getMasterSyncAutomaticallyAsUser(userHandle.identifier) }
            }
        }
    }

    companion object {
        const val KEY = "api_manage_accounts_screen"
        const val AUTO_SYNC_KEY = "prf_auto_sync_account_data_enabled"
    }
}
// LINT.ThenChange(../users/AutoSyncDataPreferenceController.java)
