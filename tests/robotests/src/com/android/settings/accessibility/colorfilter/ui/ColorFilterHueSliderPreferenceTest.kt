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

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameter
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.shadows.ShadowLooper

/** Tests for [ColorFilterHueSliderPreference]. */
@RunWith(RobolectricTestParameterInjector::class)
class ColorFilterHueSliderPreferenceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var preference: ColorFilterHueSliderPreference

    @Before
    fun setUp() {
        preference = ColorFilterHueSliderPreference(context)
    }

    @Test
    fun init_configuresMinAndMaxBounds() {
        assertThat(preference.min).isEqualTo(ColorFilterHueSliderPreference.HUE_MIN)
        assertThat(preference.max).isEqualTo(ColorFilterHueSliderPreference.HUE_MAX)
    }

    @Test
    fun setValue_withinBounds_updatesValue() {
        val testHue = 180
        preference.value = testHue

        assertThat(preference.value).isEqualTo(testHue)
    }

    @Test
    fun onBindViewHolder_setsAccessibilityDelegate() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)

        preference.onBindViewHolder(holder)

        val slider = preference.getSlider()
        assertThat(slider).isNotNull()
        assertThat(slider!!.accessibilityDelegate).isNotNull()
    }

    @Test
    fun onBindViewHolder_hidesTicksAndSetsTransparentTint() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        assertThat(slider.isTickVisible).isFalse()
        assertThat(slider.tickTintList).isEqualTo(ColorStateList.valueOf(Color.TRANSPARENT))
        assertThat(slider.tickActiveTintList).isEqualTo(ColorStateList.valueOf(Color.TRANSPARENT))
        assertThat(slider.tickInactiveTintList).isEqualTo(ColorStateList.valueOf(Color.TRANSPARENT))
    }

    @Test
    fun accessibilityDelegate_performActionScrollForward_updatesHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        slider.value = 0f
        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
                null,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(30f)
    }

    @Test
    fun accessibilityDelegate_performActionScrollBackward_updatesHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        slider.value = 60f
        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
                null,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(30f)
    }

    @Test
    fun accessibilityNodeProvider_performActionSetProgress_updatesToTargetHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!
        slider.value = 0f
        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val args =
            Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 120f) }
        val result =
            provider.performAction(
                0, // ID 0 targets the material slider thumb natively
                android.R.id.accessibilityActionSetProgress,
                args,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(120f)
    }

    @Test
    fun accessibilityNodeProvider_performActionScrollForward_updatesHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!
        slider.value = 0f
        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val result =
            provider.performAction(
                0, // ID 0 targets the material slider thumb natively
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
                null,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(30f)
    }

    @Test
    fun setValue_updatesStateDescriptionToMatchHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        val expectedNames = context.resources.getStringArray(R.array.color_filter_mode_names)
        if (expectedNames.isNotEmpty()) {
            val step = 360f / expectedNames.size

            // Test first bucket
            slider.value = 0f
            assertThat(slider.stateDescription).isEqualTo(expectedNames[0])

            // Test second bucket
            slider.value = step
            assertThat(slider.stateDescription).isEqualTo(expectedNames[1])
        }
    }

    @Test
    fun accessibilityDelegate_performActionScrollForward_changeListenerReturnsFalse_doesNotUpdateHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        slider.value = 0f
        preference.setOnPreferenceChangeListener { _, _ -> false }

        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
                null,
            )

        assertThat(result).isFalse()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(0f) // unchanged
    }

    @Test
    fun accessibilityDelegate_performActionScrollForward_atMax_coercesToMax() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        slider.value = ColorFilterHueSliderPreference.HUE_MAX.toFloat()
        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
                null,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(ColorFilterHueSliderPreference.HUE_MAX.toFloat())
    }

    @Test
    fun accessibilityDelegate_performActionScrollBackward_atMin_coercesToMin() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        slider.value = ColorFilterHueSliderPreference.HUE_MIN.toFloat()
        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
                null,
            )

        assertThat(result).isTrue()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(ColorFilterHueSliderPreference.HUE_MIN.toFloat())
    }

    @Test
    fun accessibilityDelegate_performActionScrollBackward_changeListenerReturnsFalse_doesNotUpdateHue() {
        val inflater = LayoutInflater.from(context)
        val view =
            inflater.inflate(
                R.layout.color_filter_color_spectrum_preference_slider,
                LinearLayout(context),
                false,
            )
        val holder = PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        val slider = preference.getSlider()!!

        preference.value = 60
        slider.value = 60f
        preference.setOnPreferenceChangeListener { _, _ -> false }

        val delegate = slider.accessibilityDelegate!!
        val result =
            delegate.performAccessibilityAction(
                slider,
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
                null,
            )

        assertThat(result).isFalse()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(60f) // unchanged
    }

    @Test
    fun accessibilityNodeProvider_scrollAction_changeListenerReturnsFalse_doesNotUpdateHue(
        @TestParameter param: ScrollActionEdgeCase
    ) {
        val slider = setupSlider()
        preference.value = param.initialHue.toInt()
        slider.value = param.initialHue
        preference.setOnPreferenceChangeListener { _, _ -> false }

        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val result = provider.performAction(0, param.action, null)

        assertThat(result).isTrue()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(param.initialHue)
    }

    @Test
    fun accessibilityNodeProvider_performActionSetProgress_changeListenerReturnsFalse_doesNotUpdateHue() {
        val slider = setupSlider()
        preference.value = 0
        slider.value = 0f
        preference.setOnPreferenceChangeListener { _, _ -> false }

        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val args =
            android.os.Bundle().apply {
                putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 120f)
            }
        val result =
            provider.performAction(
                0, // ID 0 targets the material slider thumb natively
                android.R.id.accessibilityActionSetProgress,
                args,
            )

        assertThat(result).isTrue()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(0f)
    }

    @Test
    fun accessibilityNodeProvider_scrollAction_atLimit_coercesToLimit(
        @TestParameter param: ScrollActionLimit
    ) {
        val slider = setupSlider()
        slider.value = param.limitHue
        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val result = provider.performAction(0, param.action, null)

        assertThat(result).isFalse()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(param.limitHue)
    }

    @Test
    fun accessibilityNodeProvider_performAction_unsupportedAction_returnsFalse() {
        val slider = setupSlider()
        slider.value = 120f
        val delegate = slider.accessibilityDelegate!!
        val provider = delegate.getAccessibilityNodeProvider(slider)!!

        val result = provider.performAction(0, AccessibilityNodeInfo.ACTION_CLICK, null)

        assertThat(result).isFalse()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertThat(slider.value).isEqualTo(120f)
    }

    private fun setupSlider(): com.google.android.material.slider.Slider {
        val inflater = android.view.LayoutInflater.from(context)
        val view =
            inflater.inflate(
                com.android.settings.R.layout.color_filter_color_spectrum_preference_slider,
                android.widget.LinearLayout(context),
                false,
            )
        val holder = androidx.preference.PreferenceViewHolder.createInstanceForTests(view)
        preference.onBindViewHolder(holder)
        return preference.getSlider()!!
    }

    companion object {
        enum class ScrollActionEdgeCase(val action: Int, val initialHue: Float) {
            FORWARD(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, 0f),
            BACKWARD(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, 60f),
        }

        enum class ScrollActionLimit(val action: Int, val limitHue: Float) {
            MAX(
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
                ColorFilterHueSliderPreference.HUE_MAX.toFloat(),
            ),
            MIN(
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
                ColorFilterHueSliderPreference.HUE_MIN.toFloat(),
            ),
        }
    }
}
