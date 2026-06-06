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
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.applications.AppStoreUtil
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.PreferenceBinding

class SupervisionAppLimitEditorAppDetailsPreference() : PreferenceBinding, PreferenceMetadata {

    override val key: String = KEY
    override val title: Int
        get() = R.string.supervision_app_limit_editor_app_details_title

    override val purpose: Int
        get() = R.string.supervision_app_limit_editor_app_details_purpose

    override fun createWidget(context: Context): Preference {
        val preference = Preference(context)
        preference.setWidgetLayoutResource(R.layout.preference_widget_open_in_new)
        return preference
    }

    companion object {
        const val KEY = "supervision_app_limit_editor_app_details_key"

        fun setIntent(preference: Preference, packageName: String) {
            val context = preference.context
            val installerPackageName = AppStoreUtil.getInstallerPackageName(context, packageName)
            if (!installerPackageName.isNullOrEmpty()) {
                val appStoreIntent =
                    AppStoreUtil.getAppStoreLink(context, installerPackageName, packageName)
                if (appStoreIntent != null) {
                    preference.intent = appStoreIntent
                    return
                }
            }
            preference.intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                }
        }
    }
}
