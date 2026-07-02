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

package com.android.settings.accessibility.setupwizard

import android.app.Application
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.TextReadingPreferenceFragment
import com.android.settings.accessibility.setupwizard.items.SliderItem
import com.android.settings.accessibility.textreading.data.DisplaySizeDataStore
import com.android.settings.accessibility.textreading.ui.DisplaySizePreference
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.display.DisplayDensityUtils
import com.google.android.material.slider.Slider
import com.google.common.truth.Truth.assertThat
import java.text.NumberFormat
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock

/** Tests for [DisplaySizeSliderItemController]. */
@RunWith(RobolectricTestRunner::class)
class DisplaySizeSliderItemControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    @get:Rule val settingsStoreRule = SettingsStoreRule()

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val item = SliderItem()
    private lateinit var metadata: DisplaySizePreference
    private lateinit var controller: DisplaySizeSliderItemController
    private lateinit var displayStore: DisplaySizeDataStore
    private lateinit var displaySizes: IntArray

    @Before
    fun setUp() {
        val mockDisplayDensityUtils = mock<DisplayDensityUtils>()
        mockDisplayDensityUtils.stub {
            on { currentIndex } doReturn 1
            on { values } doReturn intArrayOf(320, 420, 480)
            on { defaultDensity } doReturn 420
        }

        displayStore =
            DisplaySizeDataStore(
                context,
                mockDisplayDensityUtils,
                TextReadingPreferenceFragment.EntryPoint.SUW_VISION_SETTINGS,
            )
        displaySizes = displayStore.displaySizeData.value.values

        metadata =
            DisplaySizePreference(
                context,
                TextReadingPreferenceFragment.EntryPoint.SUW_VISION_SETTINGS,
                /* isUiOnly= */ true,
                displayStore,
            )
        controller = DisplaySizeSliderItemController(context, item, metadata)
    }

    @Test
    fun bindData_withSingleSize_hidesSliderAndSetsFallback() {
        assumeTrue("Environment has only one display size", displaySizes.size <= 1)

        controller.bindData(item)

        assertThat(item.isVisible).isFalse()
        assertThat(item.min).isEqualTo(0)
        assertThat(item.max).isEqualTo(1)
        assertThat(item.sliderIncrement).isEqualTo(1)
    }

    @Test
    fun bindData_withMultipleSizes_initializesSliderRange() {
        assumeTrue("Environment must support multiple display sizes", displaySizes.size > 1)
        val expectedMax = metadata.getMaxValue(context)
        val expectedMin = metadata.getMinValue(context)
        val expectedIncrement = metadata.getIncrementStep(context)
        val expectedIndex = displayStore.displaySizeData.value.currentIndex
        controller.bindData(item)

        assertThat(item.isVisible).isTrue()
        assertThat(item.min).isEqualTo(expectedMin)
        assertThat(item.max).isEqualTo(expectedMax)
        assertThat(item.sliderIncrement).isEqualTo(expectedIncrement)
        assertThat(item.sliderValue).isEqualTo(expectedIndex)
    }

    @Test
    fun onValueChange_withMultipleSizesWhenNotDragging_commitsWithButtonDelay() {
        assumeTrue("Environment must support multiple display sizes", displaySizes.size > 1)
        controller.bindData(item)
        val mockSlider = mock<Slider>()
        val originalIndex = displayStore.getInt(metadata.key)
        val newIndex = if (originalIndex == 0) 1 else 0

        item.extraChangeListener?.onValueChange(mockSlider, newIndex.toFloat(), true)
        ShadowLooper.idleMainLooper()
        triggerFrame()

        assertThat(displayStore.getInt(metadata.key)).isEqualTo(newIndex)
    }

    @Test
    fun onValueChange_withMultipleSizesWhileDragging_doesNotCommitImmediately() {
        assumeTrue("Environment must support multiple display sizes", displaySizes.size > 1)
        controller.bindData(item)
        val mockSlider = mock<Slider>()
        val originalIndex = displayStore.getInt(metadata.key)
        val newIndex = if (originalIndex == 0) 1 else 0

        item.extraTouchListener?.onStartTrackingTouch(mockSlider)
        item.extraChangeListener?.onValueChange(mockSlider, newIndex.toFloat(), true)
        ShadowLooper.idleMainLooper()
        triggerFrame()

        assertThat(displayStore.getInt(metadata.key)).isEqualTo(originalIndex)
    }

    @Test
    fun onStopTrackingTouch_withMultipleSizes_commitsWithSliderDelay() {
        assumeTrue("Environment must support multiple display sizes", displaySizes.size > 1)
        controller.bindData(item)
        val mockSlider = mock<Slider>()
        val originalIndex = displayStore.getInt(metadata.key)
        val newIndex = if (originalIndex == 0) 1 else 0
        mockSlider.stub { on { value } doReturn newIndex.toFloat() }

        item.extraTouchListener?.onStartTrackingTouch(mockSlider)
        item.extraTouchListener?.onStopTrackingTouch(mockSlider)
        ShadowLooper.idleMainLooper()
        triggerFrame()

        assertThat(displayStore.getInt(metadata.key)).isEqualTo(newIndex)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_DISPLAY_SIZE_SLIDER_STATE_DESCRIPTION)
    fun bindData_flagEnabled_setsSliderStateDescriptionProvider() {
        controller.bindData(item)

        val provider = item.sliderStateDescriptionProvider
        assertThat(provider).isNotNull()

        val defaultValue =
            displayStore.getDefaultValue(metadata.key, Int::class.javaObjectType) ?: 0
        val expectedStateDesc =
            NumberFormat.getPercentInstance(context.resources.configuration.locales.get(0))
                .format(1.0)

        assertThat(provider!!.getStateDescription(defaultValue).toString())
            .isEqualTo(expectedStateDesc)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_DISPLAY_SIZE_SLIDER_STATE_DESCRIPTION)
    fun bindData_flagDisabled_doesNotSetSliderStateDescriptionProvider() {
        controller.bindData(item)

        val provider = item.sliderStateDescriptionProvider
        assertThat(provider).isNull()
    }

    private fun triggerFrame() {
        // Advance the system clock by the frame delay (usually 16ms)
        ShadowSystemClock.advanceBy(ShadowChoreographer.getFrameDelay())
        // Execute the tasks scheduled on the main looper
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }
}
