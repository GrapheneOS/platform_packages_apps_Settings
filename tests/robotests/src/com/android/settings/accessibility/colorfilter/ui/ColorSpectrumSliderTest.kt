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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.android.material.slider.TickVisibilityMode
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** Tests for [ColorSpectrumSlider]. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ColorSpectrumSliderTest(private val layoutDirection: Int) {

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private lateinit var slider: ColorSpectrumSlider
    private val originalLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        val themeContext =
            ContextThemeWrapper(
                appContext,
                com.google.android.material.R.style.Theme_MaterialComponents_DayNight,
            )

        val locale =
            if (layoutDirection == View.LAYOUT_DIRECTION_RTL) Locale("ar") else Locale.ENGLISH
        Locale.setDefault(locale)

        val config =
            themeContext.resources.configuration.apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
        themeContext.resources.updateConfiguration(config, themeContext.resources.displayMetrics)

        slider = ColorSpectrumSlider(themeContext)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun init_setsDefaultSpectrumColorsBasedOnModeKeys() {
        val keysCount = appContext.resources.getStringArray(R.array.color_filter_mode_keys).size
        val expectedSize = keysCount + 1

        assertThat(slider.spectrumColors.size).isEqualTo(expectedSize)
        assertThat(slider.spectrumColors.first())
            .isEqualTo(Color.HSVToColor(floatArrayOf(0f, 1f, 1f)))
        assertThat(slider.spectrumColors.last())
            .isEqualTo(Color.HSVToColor(floatArrayOf(360f, 1f, 1f)))
    }

    @Test
    fun init_configuresTransparentTrackAndTicks() {
        assertThat(slider.tickVisibilityMode).isEqualTo(TickVisibilityMode.TICK_VISIBILITY_HIDDEN)
        assertThat(slider.trackActiveTintList?.defaultColor).isEqualTo(Color.TRANSPARENT)
        assertThat(slider.trackInactiveTintList?.defaultColor).isEqualTo(Color.TRANSPARENT)
        assertThat(slider.tickTintList?.defaultColor).isEqualTo(Color.TRANSPARENT)
        assertThat(slider.tickActiveTintList?.defaultColor).isEqualTo(Color.TRANSPARENT)
        assertThat(slider.tickInactiveTintList?.defaultColor).isEqualTo(Color.TRANSPARENT)
    }

    @Test
    fun setSpectrumColors_updatesColors() {
        val customColors = intArrayOf(Color.RED, Color.GREEN, Color.BLUE)

        slider.spectrumColors = customColors

        assertThat(slider.spectrumColors).isEqualTo(customColors)
    }

    @Test
    fun draw_validDimensions_rendersOnCanvasWithoutException() {
        val testValues = listOf(0f, 180f, 360f)
        slider.valueFrom = 0f
        slider.valueTo = 360f

        for (sliderValue in testValues) {
            slider.value = sliderValue
            layoutAndIdle(slider, width = 500, height = 100)

            val (bitmap, canvas) = createBitmapCanvas(width = 500, height = 100)
            slider.draw(canvas)

            assertThat(slider.width).isEqualTo(500)
            assertThat(slider.height).isEqualTo(100)
        }
    }

    @Test
    fun draw_zeroWidth_returnsEarlyWithoutDrawing() {
        slider.valueFrom = 0f
        slider.valueTo = 360f
        slider.value = 180f
        layoutAndIdle(slider, width = 0, height = 0)

        val (bitmap, canvas) = createBitmapCanvas(width = 1, height = 1)
        slider.draw(canvas)

        assertThat(slider.width).isEqualTo(0)
        assertThat(slider.height).isEqualTo(0)
        assertThat(bitmap.getPixel(0, 0)).isEqualTo(Color.TRANSPARENT)
    }

    private fun layoutAndIdle(view: View, width: Int, height: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        ShadowLooper.idleMainLooper()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun createBitmapCanvas(width: Int, height: Int): Pair<Bitmap, Canvas> {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return Pair(bitmap, Canvas(bitmap))
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "direction={0}")
        fun data() = listOf(arrayOf(View.LAYOUT_DIRECTION_LTR), arrayOf(View.LAYOUT_DIRECTION_RTL))
    }
}
