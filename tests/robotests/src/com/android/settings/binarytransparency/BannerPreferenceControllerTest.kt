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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settingslib.widget.BannerMessagePreference
import com.android.settingslib.widget.ExpandablePreference
import com.android.settingslib.widget.IllustrationPreference
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BannerPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: BannerPreferenceController
    private val testDispatcher = UnconfinedTestDispatcher()

    private val repository = BinaryTransparencyRepository()
    private val viewModel = BinaryTransparencyViewModel(repository)
    private lateinit var preferenceScreen: PreferenceScreen
    private lateinit var preferenceCategory: PreferenceCategory
    private lateinit var illustrationPreference: IllustrationPreference
    private lateinit var riskBannerMessagePreference: BannerMessagePreference
    private lateinit var firstRiskPreference: ExpandablePreference

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.setTheme(R.style.Theme_Settings)
        Dispatchers.setMain(testDispatcher)

        val preferenceManager = PreferenceManager(context)
        preferenceScreen = preferenceManager.createPreferenceScreen(context)

        // Setup real PreferenceCategory
        preferenceCategory = PreferenceCategory(context).apply { key = "test_key" }
        preferenceScreen.addPreference(preferenceCategory)

        // Setup real sub-preferences inside the category
        illustrationPreference =
            IllustrationPreference(context).apply { key = "abt_illustration_preference_key" }
        riskBannerMessagePreference =
            BannerMessagePreference(context).apply { key = "abt_risks_banner_preference" }
        preferenceCategory.addPreference(illustrationPreference)
        preferenceCategory.addPreference(riskBannerMessagePreference)

        // Setup real expandable preference for click handler redirection
        firstRiskPreference = ExpandablePreference(context).apply { key = "certified_build" }
        preferenceScreen.addPreference(firstRiskPreference)

        controller = BannerPreferenceController(context, "test_key")
        controller.init(viewModel)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun displayPreference_resolvesPreferenceCategory() {
        controller.displayPreference(preferenceScreen)

        // Verifying that Category visibility functions correctly on updating state
        controller.updateState(preferenceCategory)
        assertThat(preferenceCategory.isVisible).isTrue()
    }

    @Test
    fun updateState_uiLoadingState_categoryIsVisible() {
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.isVisible).isTrue()
    }

    @Test
    fun updateState_noRisks_showsIllustrationAndHidesRiskBanner() {
        // Set expandable information to contain only non-risk items
        val expandableInformation =
            mapOf(
                "certified_build" to OptionData.PlayProtectData(isApproved = true),
                "bootloader_locked" to OptionData.BootloaderData(isLocked = true),
            )
        controller.setExpandableInformation(expandableInformation)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        // Verify illustration is shown, risk banner is hidden
        assertThat(illustrationPreference.isVisible).isTrue()
        assertThat(riskBannerMessagePreference.isVisible).isFalse()
        assertThat(preferenceCategory.isVisible).isTrue()
    }

    @Test
    fun updateState_withRisks_hidesIllustrationAndShowsRiskBanner() {
        // Set expandable information containing a risk item (isApproved = false)
        val firstRiskKey = "certified_build"
        val expandableInformation =
            mapOf(
                firstRiskKey to OptionData.PlayProtectData(isApproved = false),
                "bootloader_locked" to OptionData.BootloaderData(isLocked = true),
            )
        controller.setExpandableInformation(expandableInformation)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        // Verify illustration is hidden, risk banner is shown
        assertThat(illustrationPreference.isVisible).isFalse()
        assertThat(riskBannerMessagePreference.isVisible).isTrue()

        // Bind ViewHolder to riskBannerMessagePreference to verify UI binding state
        val layoutInflater = LayoutInflater.from(context)
        val rootView =
            layoutInflater.inflate(
                riskBannerMessagePreference.layoutResource,
                LinearLayout(context),
                false,
            ) as ViewGroup
        val holder = PreferenceViewHolder.createInstanceForTests(rootView)
        riskBannerMessagePreference.onBindViewHolder(holder)

        // Verify button properties from layouts directly without reflection
        val positiveButton = rootView.findViewById<Button>(R.id.banner_positive_btn)
        assertThat(positiveButton).isNotNull()
        assertThat(positiveButton.visibility).isEqualTo(View.VISIBLE)
        assertThat(positiveButton.text)
            .isEqualTo(context.getString(R.string.abt_banner_positive_button_text))
        assertThat(preferenceCategory.isVisible).isTrue()
    }

    @Test
    fun clickPositiveButton_firstRiskPreferenceNotExpanded_expandsIt() {
        val firstRiskKey = "certified_build"
        val expandableInformation =
            mapOf(firstRiskKey to OptionData.PlayProtectData(isApproved = false))
        controller.setExpandableInformation(expandableInformation)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        // Ensure firstRiskPreference is not expanded initially
        firstRiskPreference.setExpanded(false)

        // Bind ViewHolder to setup the click target button configuration
        val layoutInflater = LayoutInflater.from(context)
        val rootView =
            layoutInflater.inflate(
                riskBannerMessagePreference.layoutResource,
                LinearLayout(context),
                false,
            ) as ViewGroup
        val holder = PreferenceViewHolder.createInstanceForTests(rootView)
        riskBannerMessagePreference.onBindViewHolder(holder)

        // Trigger the click callback on the button directly
        val positiveButton = rootView.findViewById<Button>(R.id.banner_positive_btn)
        positiveButton.performClick()

        // Verify firstRiskPreference is now expanded
        assertThat(firstRiskPreference.isExpanded()).isTrue()
    }

    @Test
    fun clickPositiveButton_firstRiskPreferenceAlreadyExpanded_keepsExpanded() {
        val firstRiskKey = "certified_build"
        val expandableInformation =
            mapOf(firstRiskKey to OptionData.PlayProtectData(isApproved = false))
        controller.setExpandableInformation(expandableInformation)
        controller.displayPreference(preferenceScreen)
        controller.updateState(preferenceCategory)

        // Ensure firstRiskPreference is already expanded initially
        firstRiskPreference.setExpanded(true)

        val layoutInflater = LayoutInflater.from(context)
        val rootView =
            layoutInflater.inflate(
                riskBannerMessagePreference.layoutResource,
                LinearLayout(context),
                false,
            ) as ViewGroup
        val holder = PreferenceViewHolder.createInstanceForTests(rootView)
        riskBannerMessagePreference.onBindViewHolder(holder)

        // Trigger the click callback on the button directly
        val positiveButton = rootView.findViewById<Button>(R.id.banner_positive_btn)
        positiveButton.performClick()

        // Verify it remains expanded
        assertThat(firstRiskPreference.isExpanded()).isTrue()
    }
}
