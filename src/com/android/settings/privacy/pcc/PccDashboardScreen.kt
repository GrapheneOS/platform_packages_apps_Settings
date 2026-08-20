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

package com.android.settings.privacy.pcc

import android.content.Intent
import android.provider.Settings.ACTION_PRIVATE_COMPUTE_CORE_AUDIT_LOG_DASHBOARD
import com.android.settings.R
import com.android.settings.api.asSettings
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration

@ProvidePreferenceScreen(PccDashboardScreen.KEY)
class PccDashboardScreen : PreferencesApiScreen {
    private fun buildIntent(context: android.content.Context) =
        Intent(ACTION_PRIVATE_COMPUTE_CORE_AUDIT_LOG_DASHBOARD).apply {
            setPackage(context.packageName)
        }

    constructor() :
        super(
            key = KEY,
            topLevelSettingsCategory = Category.PRIVACY,
            purpose = R.string.pcc_dashboard_screen_purpose,
        ) {
        flag { Flags.pccKotlinMigrationEnabled() && Flags.privacyDashboardPccAuditLogsEnabled() }

        intent { context -> buildIntent(context) }

        precondition(R.string.pcc_dashboard_preconditions) {
            val appContext = apiContext.asSettings().context
            val launchIntent = buildIntent(appContext)
            if (launchIntent.resolveActivity(appContext.packageManager) == null) {
                DisabledByDeviceConfiguration(R.string.pcc_dashboard_activity_unsupported)
            } else {
                Allowed
            }
        }
    }

    companion object {
        const val KEY = "pcc_dashboard_pref_screen"
    }
}
