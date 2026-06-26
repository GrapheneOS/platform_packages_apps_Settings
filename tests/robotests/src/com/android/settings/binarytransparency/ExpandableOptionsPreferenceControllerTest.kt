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
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.widget.LinkifySummaryPreference
import com.android.settingslib.widget.ExpandablePreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpandableOptionsPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: ExpandableOptionsPreferenceController
    private lateinit var preferenceScreen: PreferenceScreen
    private lateinit var preferenceCategory: PreferenceCategory

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        controller = ExpandableOptionsPreferenceController(context, "test_key")

        val preferenceManager = PreferenceManager(context)
        preferenceScreen = preferenceManager.createPreferenceScreen(context)
        preferenceCategory = PreferenceCategory(context)
        preferenceCategory.key = "test_key"
        preferenceScreen.addPreference(preferenceCategory)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun displayPreference_emptyInformation_addsDefaultPreferences() {
        controller.setExpandableInformation(emptyMap())
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.preferenceCount).isGreaterThan(1)

        val bootloaderPreference =
            preferenceCategory.findPreference<Preference>(
                BinaryTransparencyFragment.BOOTLOADER_LOCKED_KEY
            )
        assertThat(bootloaderPreference).isNotNull()
        assertThat(bootloaderPreference?.summary)
            .isEqualTo(context.getString(R.string.abt_device_no_information_available))

        val buildPrevalencePreference =
            preferenceCategory.findPreference<Preference>(
                BinaryTransparencyFragment.BUILD_PREVALENCE_KEY
            )
        assertThat(buildPrevalencePreference).isNotNull()
        assertThat(buildPrevalencePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_device_no_information_available))
    }

    @Test
    fun displayPreference_withInformation_addsAllProvidedPreferences() {
        val infoMap =
            mapOf(
                BinaryTransparencyFragment.CERTIFIED_BUILD_KEY to OptionData.PlayProtectData(true),
                BinaryTransparencyFragment.BUILD_PREVALENCE_KEY to OptionData.PrevalenceData(false),
                BinaryTransparencyFragment.BOOTLOADER_LOCKED_KEY to OptionData.BootloaderData(true),
                BinaryTransparencyFragment.BOOT_STATE_KEY to
                    OptionData.BootData(BootStatus.VERIFIED),
            )
        controller.setExpandableInformation(infoMap)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.preferenceCount).isEqualTo(4)

        val certifiedBuildPreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.CERTIFIED_BUILD_KEY
            )
        assertThat(certifiedBuildPreference).isNotNull()
        assertThat(certifiedBuildPreference?.summary)
            .isEqualTo(
                context.getString(R.string.abt_official_certified_android_build_summary_positive)
            )

        // Check that a nested explanation preference was added
        val nestedPref =
            certifiedBuildPreference?.findPreference<Preference>(
                "${BinaryTransparencyFragment.CERTIFIED_BUILD_KEY}_explanation"
            )
        assertThat(nestedPref).isNotNull()
        assertThat(nestedPref?.summary.toString())
            .isEqualTo(
                context.getString(
                    R.string.abt_official_certified_android_build_summary_explanation_positive,
                    context.getString(R.string.abt_official_certified_android_build_learn_more),
                )
            )
        assertThat(nestedPref?.isSelectable).isFalse()
        assertThat(nestedPref).isInstanceOf(LinkifySummaryPreference::class.java)

        val buildPrevalencePreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.BUILD_PREVALENCE_KEY
            )
        assertThat(buildPrevalencePreference).isNotNull()
        assertThat(buildPrevalencePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_build_prevalence_summary_negative))

        val bootStatePreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.BOOT_STATE_KEY
            )
        assertThat(bootStatePreference).isNotNull()
        assertThat(bootStatePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_boot_state_verified_summary))
        assertThat(bootStatePreference?.icon).isNotNull()
    }

    @Test
    fun displayPreference_bootStateSelfSigned_addsCorrectPreference() {
        val infoMap =
            mapOf(
                BinaryTransparencyFragment.BOOT_STATE_KEY to
                    OptionData.BootData(BootStatus.SELF_SIGNED)
            )
        controller.setExpandableInformation(infoMap)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        val bootStatePreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.BOOT_STATE_KEY
            )
        assertThat(bootStatePreference).isNotNull()
        assertThat(bootStatePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_boot_state_self_signed_summary))
        assertThat(bootStatePreference?.icon).isNotNull()
    }

    @Test
    fun displayPreference_bootStateUnverified_addsCorrectPreference() {
        val infoMap =
            mapOf(
                BinaryTransparencyFragment.BOOT_STATE_KEY to
                    OptionData.BootData(BootStatus.UNVERIFIED)
            )
        controller.setExpandableInformation(infoMap)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        val bootStatePreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.BOOT_STATE_KEY
            )
        assertThat(bootStatePreference).isNotNull()
        assertThat(bootStatePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_boot_state_unverified_summary))
        assertThat(bootStatePreference?.icon).isNotNull()
    }

    @Test
    fun displayPreference_bootStateFailed_addsCorrectPreference() {
        val infoMap =
            mapOf(
                BinaryTransparencyFragment.BOOT_STATE_KEY to OptionData.BootData(BootStatus.FAILED)
            )
        controller.setExpandableInformation(infoMap)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        val bootStatePreference =
            preferenceCategory.findPreference<ExpandablePreference>(
                BinaryTransparencyFragment.BOOT_STATE_KEY
            )
        assertThat(bootStatePreference).isNotNull()
        assertThat(bootStatePreference?.summary)
            .isEqualTo(context.getString(R.string.abt_boot_state_failed_summary))
        assertThat(bootStatePreference?.icon).isNotNull()
    }

    @Test
    fun updateState_loadingState_setsSummaryToLoading() {
        val repository = BinaryTransparencyRepository()
        val viewModel = BinaryTransparencyViewModel(repository)
        controller.init(viewModel)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.preferenceCount).isGreaterThan(1)

        for (expandableOption in ExpandableOptionsPreferenceController.ExpandableOptions.values()) {
            val pref = preferenceCategory.findPreference<Preference>(expandableOption.preferenceKey)
            assertThat(pref).isNotNull()
            assertThat(pref?.summary)
                .isEqualTo(context.getString(R.string.settings_safetylegal_activity_loading))
        }
    }

    @Test
    fun buildMessageWithLink_learnMoreMissing_returnsOriginalMessage() {
        val result =
            controller.buildMessageWithLink(
                message = "Localized message without link text",
                learnMore = "Learn more",
                learnMoreUrl = "https://example.com",
            )

        assertThat(result.toString()).isEqualTo("Localized message without link text")
    }
}
