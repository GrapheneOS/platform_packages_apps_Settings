/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.accessibility.colorcorrection.ui

import android.content.Context
import android.text.Html
import com.android.graphics.surfaceflinger.flags.Flags
import com.android.settings.R
import com.android.settings.accessibility.shared.ui.AccessibilityFooterPreferenceBinding
import com.android.settings.accessibility.shared.ui.AccessibilityFooterPreferenceMetadata
import com.android.settingslib.R as SettingsLibR
import com.android.settingslib.metadata.PreferenceTitleProvider
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE

class FooterPreference :
    AccessibilityFooterPreferenceMetadata,
    AccessibilityFooterPreferenceBinding,
    PreferenceTitleProvider {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_preference_html_description_purpose

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun getTitle(context: Context): CharSequence? {
        val stringRes =
            if (Flags.improveColorCorrectionNonDesktop()) {
                R.string.color_correction_footer_description
            } else {
                SettingsLibR.string.accessibility_display_daltonizer_preference_subtitle
            }
        return Html.fromHtml(
            context.getString(stringRes),
            Html.FROM_HTML_MODE_COMPACT,
            /* imageGetter= */ null,
            /* tagHandler= */ null,
        )
    }

    override val introductionTitle: Int
        get() = R.string.accessibility_daltonizer_about_title

    override val helpResource: Int
        get() = R.string.help_url_color_correction

    override val learnMoreText: Int
        get() = R.string.accessibility_daltonizer_footer_learn_more_content_description

    companion object {
        const val KEY = "html_description"
    }
}
