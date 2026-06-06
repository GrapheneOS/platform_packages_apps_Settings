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

package com.android.settings.supervision.applimits.view

import android.content.Context
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.R
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.PreferenceBinding

class SupervisionAppLimitEditorAllowSwitchPreference() : PreferenceBinding, PreferenceMetadata {

    override fun createWidget(context: Context) =
        SwitchPreferenceCompat(context).apply {
            summaryOff =
                context.getString(
                    R.string.supervision_app_limits_blocked_app_summary
                )
        }

    override val key: String = KEY
    override val title: Int
        get() = R.string.supervision_app_limit_editor_allow_switch_title
    override val purpose: Int
        get() = R.string.supervision_app_limit_editor_allow_switch_purpose

    companion object {
        const val KEY = "supervision_app_limit_editor_allow_switch_key"
    }
}
