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
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.ExpandablePreference

sealed class OptionData {
    abstract val summaryResId: Int
    abstract val iconResId: Int
    abstract val explanationResId: Int

    data class PlayProtectData(val isApproved: Boolean) : OptionData() {
        override val summaryResId =
            if (isApproved) R.string.abt_official_certified_android_build_summary_positive
            else R.string.abt_official_certified_android_build_summary_negative
        override val iconResId =
            if (isApproved) R.drawable.ic_check_circle_green else R.drawable.ic_abt_recommendation
        override val explanationResId =
            if (isApproved)
                R.string.abt_official_certified_android_build_summary_explanation_positive
            else R.string.abt_official_certified_android_build_summary_explanation_negative
    }

    data class PrevalenceData(val isWidelyDistributed: Boolean) : OptionData() {
        override val summaryResId =
            if (isWidelyDistributed) R.string.abt_build_prevalence_summary_positive
            else R.string.abt_build_prevalence_summary_negative
        override val iconResId =
            if (isWidelyDistributed) R.drawable.ic_check_circle_green
            else R.drawable.ic_abt_recommendation
        override val explanationResId =
            if (isWidelyDistributed) R.string.abt_build_prevalence_summary_explanation_positive
            else R.string.abt_build_prevalence_summary_explanation_negative
    }

    data class BootloaderData(val isLocked: Boolean) : OptionData() {
        override val summaryResId =
            if (isLocked) R.string.abt_bootloader_locked_summary_positive
            else R.string.abt_bootloader_locked_summary_negative
        override val iconResId =
            if (isLocked) R.drawable.ic_check_circle_green else R.drawable.ic_abt_recommendation
        override val explanationResId =
            if (isLocked) R.string.abt_bootloader_locked_summary_explanation_positive
            else R.string.abt_bootloader_locked_summary_explanation_negative
    }

    data class BootData(val status: BootStatus) : OptionData() {
        override val summaryResId =
            when (status) {
                BootStatus.VERIFIED -> R.string.abt_boot_state_verified_summary
                BootStatus.SELF_SIGNED -> R.string.abt_boot_state_self_signed_summary
                BootStatus.UNVERIFIED -> R.string.abt_boot_state_unverified_summary
                BootStatus.FAILED -> R.string.abt_boot_state_failed_summary
            }

        override val iconResId =
            when (status) {
                BootStatus.VERIFIED -> R.drawable.ic_check_circle_green
                else -> R.drawable.ic_abt_recommendation
            }

        override val explanationResId =
            when (status) {
                BootStatus.VERIFIED -> R.string.abt_boot_state_verified_explanation
                BootStatus.SELF_SIGNED -> R.string.abt_boot_state_self_signed_explanation
                BootStatus.UNVERIFIED -> R.string.abt_boot_state_unverified_explanation
                BootStatus.FAILED -> R.string.abt_boot_state_failed_explanation
            }
    }
}

enum class BootStatus {
    VERIFIED,
    SELF_SIGNED,
    UNVERIFIED,
    FAILED,
}

class ExpandableOptionsPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val preferenceKey = key
    private val context = context

    private var expandableInformation: Map<String, OptionData> = emptyMap<String, OptionData>()

    // Enum class representing the expandable options in the preference screen.
    enum class ExpandableOptions(val preferenceKey: String, val titleResId: Int) {
        CERTIFIED_ANDROID_BUILD(
            BinaryTransparencyFragment.CERTIFIED_BUILD_KEY,
            R.string.abt_official_certified_android_build_title,
        ),
        BUILD_PREVALENCE(
            BinaryTransparencyFragment.BUILD_PREVALENCE_KEY,
            R.string.abt_build_prevalence_title,
        ),
        BOOTLOADER_LOCKED(
            BinaryTransparencyFragment.BOOTLOADER_LOCKED_KEY,
            R.string.abt_bootloader_locked_title,
        ),
        BOOT_STATE(BinaryTransparencyFragment.BOOT_STATE_KEY, R.string.abt_boot_state_title),
    }

    fun setExpandableInformation(expandableInformation: Map<String, OptionData>) {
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
                val optionData = expandableInformation[expandableOption.preferenceKey]!!
                Log.i(TAG, "optionData: ${optionData} for key: ${expandableOption.name}")
                preferenceGroup.summary = context.getString(optionData.summaryResId)
                preferenceGroup.icon = context.getDrawable(optionData.iconResId)
                preferenceGroup.addPreference(
                    Preference(context).apply {
                        key = "abt_${expandableOption.name}_key"
                        summary = context.getString(optionData.explanationResId)
                    }
                )
            } else if (expandableOption != ExpandableOptions.CERTIFIED_ANDROID_BUILD) {
                expandablePreferences.addPreference(preferenceGroup)
                preferenceGroup.summary =
                    context.getString(R.string.abt_device_no_information_available)
                preferenceGroup.icon = context.getDrawable(R.drawable.ic_abt_null_state)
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
