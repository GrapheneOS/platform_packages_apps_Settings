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

import com.android.settings.flags.Flags
import com.android.settings.spa.app.specialaccess.AlarmsAndRemindersAppListProvider
import com.android.settingslib.R
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category

@ProvidePreferenceScreen(AlarmsAndRemindersAppListApiFirstScreen.KEY)
class AlarmsAndRemindersAppListApiFirstScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        spaRoutePrefix = AlarmsAndRemindersAppListProvider.getAppListRoute(),
        purpose = R.string.special_access_alarms_and_reminders_app_list_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        tags(APP_FUNCTION_APPS)
    }

    companion object {
        const val KEY = "alarms_and_reminders_app_list_screen"
    }
}
