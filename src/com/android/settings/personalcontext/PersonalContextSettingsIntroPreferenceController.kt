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

import android.content.Context
import android.service.personalcontext.Flags
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.TopIntroPreference

/** Preference controller for PersonalContext settings top intro preference. */
class PersonalContextSettingsIntroPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey) {

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        if (Flags.enableTopLevelSetting()) {
            val introPref = screen.findPreference<TopIntroPreference>(preferenceKey)
            introPref?.setLearnMoreText(
                mContext.getString(R.string.personal_context_settings_learn_more)
            )
            introPref?.setLearnMoreAction {
                // TODO(b/537019163): Add learn more link
            }
        }
    }
}
