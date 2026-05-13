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

package com.android.settings.accessibility.hearingdevices.ui

import android.content.Context
import android.text.Html
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.accessibility.HearingAidHelper
import com.android.settings.accessibility.shared.ui.AccessibilityFooterPreferenceBinding
import com.android.settings.accessibility.shared.ui.AccessibilityFooterPreferenceMetadata
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceTitleProvider
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.widget.FooterPreference

class HearingDevicesFooterPreference(
    private val context: Context,
    private val helper: HearingAidHelper = HearingAidHelper(context),
) :
    AccessibilityFooterPreferenceMetadata,
    AccessibilityFooterPreferenceBinding,
    PreferenceTitleProvider,
    PreferenceAvailabilityProvider {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.hearing_device_footer_purpose

    override val introductionTitle: Int
        get() = R.string.accessibility_hearing_device_about_title

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)

        if (!preference.isVisible) {
            return
        }

        val footerPreference = preference as FooterPreference
        footerPreference.isSelectable = false

        val summaryTts = getSummary(context, isTts = true)
        if (summaryTts != null) {
            val aboutTts = context.getString(introductionTitle)
            footerPreference.contentDescription = "$aboutTts\n$summaryTts"
        }
    }

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun getTitle(context: Context): CharSequence? {
        if (!isAvailable(context)) {
            return null
        }

        val summary = getSummary(context, isTts = false) ?: return null

        return Html.fromHtml(
            summary,
            Html.FROM_HTML_MODE_COMPACT,
            /* imageGetter= */ null,
            /* tagHandler= */ null,
        )
    }

    private fun getSummary(context: Context, isTts: Boolean): String? {
        val isAshaProfileSupported = helper.isAshaProfileSupported()
        val isHapClientProfileSupported = helper.isHapClientProfileSupported()
        val resId =
            when {
                isAshaProfileSupported && isHapClientProfileSupported ->
                    if (isTts) R.string.accessibility_hearing_device_footer_summary_tts
                    else R.string.accessibility_hearing_device_footer_summary

                isAshaProfileSupported ->
                    if (isTts) R.string.accessibility_hearing_device_footer_asha_only_summary_tts
                    else R.string.accessibility_hearing_device_footer_asha_only_summary

                isHapClientProfileSupported ->
                    if (isTts) R.string.accessibility_hearing_device_footer_hap_only_summary_tts
                    else R.string.accessibility_hearing_device_footer_hap_only_summary

                else -> null
            }
        return resId?.let { context.getString(it) }
    }

    override val availabilityDescription = UI_ONLY_PREFERENCE

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context): Boolean = helper.isHearingAidSupported

    companion object {
        const val KEY = "hearing_device_footer"
    }
}
