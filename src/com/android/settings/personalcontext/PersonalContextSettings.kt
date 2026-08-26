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

package com.android.settings.personalcontext

import android.app.settings.SettingsEnums
import android.content.Context
import android.service.personalcontext.Flags
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

/** Dashboard fragment for the top-level PersonalContext (Proactive Assistance) settings. */
// LINT.IfChange
@SearchIndexable
class PersonalContextSettings : DashboardFragment() {

    override fun getMetricsCategory(): Int = SettingsEnums.PERSONAL_CONTEXT

    override fun getPreferenceScreenResId(): Int = R.xml.personal_context_settings

    override fun getLogTag(): String = TAG

    companion object {
        private const val TAG = "PersonalContextSettings"

        fun isPageSearchEnabled(context: Context): Boolean {
            return Flags.enableTopLevelSetting() &&
                context.isPersonalContextAvailable() &&
                context.resources.getBoolean(R.bool.config_personalContextSystemSettings)
        }

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.personal_context_settings) {
                override fun isPageSearchEnabled(context: Context): Boolean =
                    PersonalContextSettings.isPageSearchEnabled(context)
            }
    }
}
// LINT.ThenChange(PersonalContextSettingsApiScreen.kt)
