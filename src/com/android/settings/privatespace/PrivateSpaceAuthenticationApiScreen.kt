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

package com.android.settings.privatespace

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledForUser
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction

// LINT.IfChange
@ProvidePreferenceScreen(PrivateSpaceAuthenticationApiScreen.KEY)
class PrivateSpaceAuthenticationApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SECURITY,
        purpose = R.string.private_space_auth_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }
        @Suppress("DEPRECATION")
        precondition(R.string.private_space_authentication_precondition) {
            val componentName =
                ComponentName(context, PrivateSpaceAuthenticationActivity::class.java)
            if (
                context.packageManager.getComponentEnabledSetting(componentName) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) {
                val userManager = context.getSystemService(UserManager::class.java)
                if (
                    userManager?.hasUserRestriction(UserManager.DISALLOW_ADD_PRIVATE_PROFILE) ==
                        true
                ) {
                    EnterpriseRestriction(R.string.private_space_creation_disabled_by_admin)
                } else {
                    DisabledForUser(R.string.private_space_creation_limit_reached)
                }
            } else {
                Allowed
            }
        }
        intent { context ->
            Intent(context, PrivateSpaceAuthenticationActivity::class.java).apply {
                action = "com.android.settings.action.OPEN_PRIVATE_SPACE_SETTINGS"
            }
        }
    }

    companion object {
        const val KEY = "private_space_authentication"
    }
}
// LINT.ThenChange(PrivateSpaceAuthenticationActivity.java, PrivateSpaceBroadcastReceiver.java)
