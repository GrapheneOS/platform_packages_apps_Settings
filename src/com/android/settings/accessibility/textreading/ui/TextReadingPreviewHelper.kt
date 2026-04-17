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

package com.android.settings.accessibility.textreading.ui // Or a common package

import android.content.Context
import android.content.res.Configuration
import android.view.View
import com.android.settings.R
import com.android.settings.accessibility.textreading.data.DisplaySize
import com.android.settings.accessibility.textreading.data.FontSize
import com.android.settings.display.PreviewPagerAdapter

/** Helper containing common logic for creating and managing text reading previews. */
object TextReadingPreviewHelper {

    /** Creates a [PreviewPagerAdapter] for the text reading preview. */
    fun createPreviewPagerAdapter(
        context: Context,
        fontSizes: FloatArray,
        displaySizes: IntArray,
    ): PreviewPagerAdapter {
        val isLayoutRtl =
            context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return PreviewPagerAdapter(
            context,
            isLayoutRtl,
            getPreviewSamples(context),
            createConfigurations(context.resources.configuration, fontSizes, displaySizes),
        )
    }

    /** Calculates the index for the pager based on the current font and display size indices. */
    // LINT.IfChange(calculate_config_index)
    fun calculatePagerIndex(fontSize: FontSize, displaySize: DisplaySize): Int {
        if (displaySize.values.isEmpty()) {
            return 0
        }
        return fontSize.currentIndex * displaySize.values.size + displaySize.currentIndex
    }

    // LINT.ThenChange(:configuration_order)

    /** Returns an array of resource IDs for preview layouts. */
    private fun getPreviewSamples(context: Context): IntArray {
        return try {
            val previews =
                context.resources.obtainTypedArray(R.array.config_text_reading_preview_samples)
            val previewSamples =
                if (previews.length() > 0) {
                    IntArray(previews.length()) { index ->
                        previews.getResourceId(index, R.layout.screen_zoom_preview_1)
                    }
                } else {
                    intArrayOf(R.layout.screen_zoom_preview_1)
                }
            previews.recycle()
            previewSamples
        } catch (e: Exception) {
            // Consider logging the exception
            intArrayOf(R.layout.screen_zoom_preview_1)
        }
    }

    /**
     * Creates an array of [Configuration] objects based on an original configuration, a set of font
     * sizes, and a set of display sizes.
     *
     * Each generated [Configuration] in the array represents a unique combination of a font size
     * and a display size. The font scale and density DPI of the original configuration are
     * overridden with values from the input arrays.
     *
     * The total number of configurations generated will be `fontSizes.size * displaySizes.size`.
     * The configurations are ordered such that all display size variations for the first font size
     * are listed, then all display size variations for the second font size, and so on.
     *
     * For example, if `fontSizes = [1.0f, 1.5f]` and `displaySizes = [240, 320]`, the generated
     * configurations would apply:
     * 1. fontScale = 1.0f, densityDpi = 240
     * 2. fontScale = 1.0f, densityDpi = 320
     * 3. fontScale = 1.5f, densityDpi = 240
     * 4. fontScale = 1.5f, densityDpi = 320
     *
     * @param origConfig The base [Configuration] to be copied for each new variant. Its `fontScale`
     *   and `densityDpi` will be replaced.
     * @param fontSizes An array of font scale multipliers.
     * @param displaySizes An array of display density DPI values.
     * @return An array of [Configuration] objects, each representing a unique combination of a font
     *   size and display size.
     */
    // LINT.IfChange(configuration_order)
    private fun createConfigurations(
        origConfig: Configuration,
        fontSizes: FloatArray,
        displaySizes: IntArray,
    ): Array<Configuration> {
        val totalConfigurationSize = fontSizes.size * displaySizes.size
        return Array(totalConfigurationSize) { index ->
            Configuration(origConfig).apply {
                fontScale = fontSizes[index / displaySizes.size]
                densityDpi = displaySizes[index % displaySizes.size]
            }
        }
    }
    // LINT.ThenChange(:calculate_config_index)
}
