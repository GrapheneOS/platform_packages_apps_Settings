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

package com.android.settings.binarytransparency

import android.content.Context
import android.util.Log
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.view.ContextThemeWrapper
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.ExpandablePreference

class ExpandableOptionsPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val preferenceKey = key
    private val context = context

    private var expandableInformation: Map<String, Boolean> = emptyMap<String, Boolean>()

    // Enum class representing the expandable options in the preference screen.
    enum class ExpandableOptions(
        val preferenceKey: String,
        val titleResId: Int,
        val positiveSummaryResId: Int,
        val negativeSummaryResId: Int,
        val positiveSummaryExplanationResId: Int,
        val negativeSummaryExplanationResId: Int,
    ) {
        CERTIFIED_ANDROID_BUILD(
            BinaryTransparencyFragment.CERTIFIED_BUILD_KEY,
            R.string.abt_official_certified_android_build_title,
            R.string.abt_official_certified_android_build_summary_positive,
            R.string.abt_official_certified_android_build_summary_negative,
            R.string.abt_official_certified_android_build_summary_explanation_positive,
            R.string.abt_official_certified_android_build_summary_explanation_negative,
        ),
        BUILD_PREVALENCE(
            BinaryTransparencyFragment.BUILD_PREVALENCE_KEY,
            R.string.abt_build_prevalence_title,
            R.string.abt_build_prevalence_summary_positive,
            R.string.abt_build_prevalence_summary_negative,
            R.string.abt_build_prevalence_summary_explanation_positive,
            R.string.abt_build_prevalence_summary_explanation_negative,
        ),
        BOOTLOADER_LOCKED(
            BinaryTransparencyFragment.BOOTLOADER_LOCKED_KEY,
            R.string.abt_bootloader_locked_title,
            R.string.abt_bootloader_locked_summary_positive,
            R.string.abt_bootloader_locked_summary_negative,
            R.string.abt_bootloader_locked_summary_explanation_positive,
            R.string.abt_bootloader_locked_summary_explanation_negative,
        ),
        ROOT_ACCESS(
            BinaryTransparencyFragment.ROOT_ACCESS_KEY,
            R.string.abt_root_access_title,
            R.string.abt_root_access_summary_positive,
            R.string.abt_root_access_summary_negative,
            R.string.abt_root_access_summary_explanation_positive,
            R.string.abt_root_access_summary_explanation_negative,
        ),
    }

    fun setExpandableInformation(expandableInformation: Map<String, Boolean>) {
        this.expandableInformation = expandableInformation
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        Log.i(TAG, "displayPreference: ${expandableInformation}")
        val expandablePreferences = screen.findPreference(preferenceKey) as PreferenceCategory?
        if (expandablePreferences == null) {
            Log.e(TAG, "expandablePreferences is null")
            return
        }

        expandablePreferences.removeAll()

        for (expandableOption in ExpandableOptions.values()) {
            Log.i(TAG, "expandableOption: ${expandableOption.name}")
            val preferenceGroup: ExpandablePreference =
                ExpandablePreference(context).apply {
                    key = expandableOption.preferenceKey
                    title = context.getString(expandableOption.titleResId)
                }

            if (expandableInformation.containsKey(expandableOption.preferenceKey)) {
                expandablePreferences.addPreference(preferenceGroup)
                val optionValue = expandableInformation[expandableOption.preferenceKey]!!
                Log.i(TAG, "optionValue: ${optionValue} for key: ${expandableOption.name}")
                preferenceGroup.summary =
                    context.getString(
                        if (optionValue) {
                            expandableOption.positiveSummaryResId
                        } else {
                            expandableOption.negativeSummaryResId
                        }
                    )
                preferenceGroup.icon =
                    AppCompatResources.getDrawable(
                        ContextThemeWrapper(context, R.style.ThemeOverlay_SafetyCenterColors),
                        if (optionValue) {
                            R.drawable.ic_check_circle_green
                        } else {
                            R.drawable.ic_safety_recommendation
                        },
                    )
                preferenceGroup.addPreference(
                    Preference(context).apply {
                        key = "abt_${expandableOption.name}_key"
                        summary =
                            context.getString(
                                if (optionValue) {
                                    expandableOption.positiveSummaryExplanationResId
                                } else {
                                    expandableOption.negativeSummaryExplanationResId
                                }
                            )
                    }
                )
            } else if (
                expandableOption == ExpandableOptions.BOOTLOADER_LOCKED ||
                    expandableOption == ExpandableOptions.ROOT_ACCESS
            ) {
                expandablePreferences.addPreference(preferenceGroup)
                preferenceGroup.summary =
                    context.getString(R.string.abt_device_no_information_available)
                preferenceGroup.icon =
                    AppCompatResources.getDrawable(
                        ContextThemeWrapper(context, R.style.ThemeOverlay_SafetyCenterColors),
                        R.drawable.ic_safety_null_state,
                    )
            }
        }
    }

    override fun getAvailabilityStatus(): Int {
        return AVAILABLE
    }

    companion object {
        private const val TAG = "ExpandableOptionsPreferenceController"
    }
}
