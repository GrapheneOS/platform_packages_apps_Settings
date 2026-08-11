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

package com.android.settings.accessibility.colorfilter.ui

import android.app.settings.SettingsEnums
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.accessibility.Flags
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.testing.FragmentScenario
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settingslib.datastore.SettingsSecureStore
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests for [ColorFilterFragment]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var fragScenario: FragmentScenario<ColorFilterFragment>? = null
    private var fragment: ColorFilterFragment? = null

    @Before
    fun setUp() {
        fragScenario =
            FragmentScenario.launch(
                    ColorFilterFragment::class.java,
                    /* fragArgs= */ null,
                    androidx.appcompat.R.style.Theme_AppCompat,
                    null as FragmentFactory?,
                )
                .moveToState(Lifecycle.State.RESUMED)
        fragScenario!!.onFragment { frag -> fragment = frag }
    }

    @After
    fun tearDown() {
        fragScenario?.close()
    }

    @Test
    fun onViewCreated_setsAccessibilityPaneTitle() {
        val rootView = fragment?.activity?.window?.peekDecorView()
        assertThat(rootView?.accessibilityPaneTitle)
            .isEqualTo(
                context.getString(R.string.accessibility_display_color_filter_preference_title)
            )
    }

    @Test
    fun getMetricsCategory_returnsColorFiltersSettings() {
        assertThat(fragment?.getMetricsCategory())
            .isEqualTo(SettingsEnums.ACCESSIBILITY_COLOR_FILTER_SETTINGS)
    }

    @Test
    fun getPreferenceScreenResId_returnsColorFilterSettingsResId() {
        assertThat(TestFragment().testGetPreferenceScreenResId())
            .isEqualTo(R.xml.color_filter_settings)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun onStart_setsPinnedHeaderViewWithPreviewPager() {
        val viewPager =
            fragment?.view?.findViewById<androidx.viewpager.widget.ViewPager>(R.id.preview_pager)
        assertThat(viewPager).isNotNull()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun onStart_subPageNavigation_doesNotDuplicatePinnedHeader() {
        var pinnedHeaderChildCount = 0
        fragScenario?.onFragment { frag ->
            val pinnedHeader = frag.view?.findViewById<android.view.ViewGroup>(R.id.pinned_header)
            pinnedHeaderChildCount = pinnedHeader?.childCount ?: 0
        }
        assertThat(pinnedHeaderChildCount).isEqualTo(1)

        // Navigation: onStop (moves to CREATED state)
        fragScenario?.moveToState(Lifecycle.State.STARTED)
        // Returns from sub-page: onStart (moves to RESUMED state)
        fragScenario?.moveToState(Lifecycle.State.RESUMED)

        fragScenario?.onFragment { frag ->
            val pinnedHeader = frag.view?.findViewById<android.view.ViewGroup>(R.id.pinned_header)
            pinnedHeaderChildCount = pinnedHeader?.childCount ?: 0
        }

        // Still 1, did not add another pinned header child
        assertThat(pinnedHeaderChildCount).isEqualTo(1)
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp")
    fun onStart_whenHeightIsLimited_usesInlinePreference() {
        fragScenario?.onFragment { frag ->
            val inlinePref =
                frag.preferenceScreen.findPreference<androidx.preference.Preference>(
                    "preview_preference"
                )
            assertThat(inlinePref).isNotNull()

            val existingPager =
                frag.view?.findViewById<androidx.viewpager.widget.ViewPager>(R.id.preview_pager)
            assertThat(existingPager).isNull() // Pinned header should not be present
        }
    }

    @Test
    fun startsPeeking_disablesSettings() {
        SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, true)

        fragment?.setPeeking(context, true)

        assertThat(isSettingEnabled()).isEqualTo(false)
    }

    @Test
    fun startsPeeking_colorFilterOff_doesNotEnablePeeking() {
        SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, false)

        fragment?.setPeeking(context, true)

        assertThat(isSettingEnabled()).isEqualTo(false)
    }

    @Test
    fun endsPeeking_restoresSettings() {
        SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, true)
        fragment?.setPeeking(context, true)

        fragment?.setPeeking(context, false)

        assertThat(isSettingEnabled()).isEqualTo(true)
    }

    @Test
    fun onStop_isPeeking_endsPeekingAndRestoresSettings() {
        SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, true)
        fragment?.setPeeking(context, true)

        fragScenario?.moveToState(Lifecycle.State.CREATED)

        assertThat(isSettingEnabled()).isEqualTo(true)
    }

    private fun isSettingEnabled(): Boolean? =
        SettingsSecureStore.get(context).getBoolean(ColorFilterDataStore.KEY_ENABLED)

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun searchIndexProvider_flagEnabled_doesNotSuppressKeys() {
        val nonIndexableKeys =
            ColorFilterFragment.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(context)
        assertThat(nonIndexableKeys).doesNotContain(ColorFilterDataStore.PREF_KEY_ENABLED)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun searchIndexProvider_flagDisabled_suppressesAllKeys() {
        val nonIndexableKeys =
            ColorFilterFragment.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(context)
        assertThat(nonIndexableKeys).contains(ColorFilterDataStore.PREF_KEY_ENABLED)
    }

    private class TestFragment : ColorFilterFragment() {
        fun testGetPreferenceScreenResId(): Int = getPreferenceScreenResId()
    }
}
