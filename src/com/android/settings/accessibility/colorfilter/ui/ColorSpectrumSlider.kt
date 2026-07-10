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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.android.settings.R
import com.google.android.material.slider.Slider
import com.google.android.material.slider.TickVisibilityMode

/**
 * A custom [Slider] that displays a color spectrum gradient along its track.
 *
 * The track is custom-drawn with a [LinearGradient] shader representing spectrum colors (defaulting
 * to HSV hue values from 0 to 360). It dynamically splits the track around the thumb with rounded
 * outer corners and sharper inner corners facing the thumb gap.
 */
class ColorSpectrumSlider
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.sliderStyle,
) : Slider(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    var spectrumColors: IntArray = getDefaultHueColors(context)
        set(value) {
            field = value
            cachedWidth = -1
            cachedPadding = -1
            paint.shader = null
            invalidate()
        }

    private var cachedWidth = -1
    private var cachedPadding = -1
    private var cachedIsRtl = false

    init {
        trackActiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        trackInactiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        tickTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        tickActiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        tickInactiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
    }

    override fun onDraw(canvas: Canvas) {
        drawGradientTrack(canvas)
        super.onDraw(canvas)
    }

    private fun drawGradientTrack(canvas: Canvas) {
        val currentPadding = trackSidePadding
        val trackWidth = width - (currentPadding * 2)
        if (trackWidth <= 0) return

        val isRtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        updateGradientShaderIfNeeded(currentPadding, isRtl)

        val rOuter = trackCornerSize.toFloat()
        val rInner = trackInsideCornerSize.toFloat()

        val rawNormalizedValue =
            if (valueTo > valueFrom) (value - valueFrom) / (valueTo - valueFrom) else 0f
        // Natively, Slider thumb position is inverted in RTL
        val normalizedValue = if (isRtl) 1f - rawNormalizedValue else rawNormalizedValue
        val thumbX = currentPadding + (normalizedValue * trackWidth)
        val gap = thumbTrackGapSize.toFloat()
        val top = (height - trackHeight) / 2f
        val bottom = (height + trackHeight) / 2f

        // Physical Left Section
        if (normalizedValue > 0f) {
            val leftBound1 = currentPadding - rOuter
            val rightBound1 = thumbX - gap
            drawRoundedTrackSection(
                canvas,
                leftBound1,
                rightBound1,
                top,
                bottom,
                rOuter,
                rInner,
                roundLeft = true,
            )
        }

        // Physical Right Section
        if (normalizedValue < 1f) {
            val leftBound2 = thumbX + gap
            val rightBound2 = width - currentPadding + rOuter
            drawRoundedTrackSection(
                canvas,
                leftBound2,
                rightBound2,
                top,
                bottom,
                rOuter,
                rInner,
                roundLeft = false,
            )
        }
    }

    private fun updateGradientShaderIfNeeded(currentPadding: Int, isRtl: Boolean) {
        if (
            width != cachedWidth ||
                currentPadding != cachedPadding ||
                isRtl != cachedIsRtl ||
                paint.shader == null
        ) {
            cachedWidth = width
            cachedPadding = currentPadding
            cachedIsRtl = isRtl

            // The gradient start/end physically span the entire track length including corners
            val gradientStart = (currentPadding - trackCornerSize).toFloat()
            val gradientEnd = (width - currentPadding + trackCornerSize).toFloat()

            // Invert the physical spectrum for RTL
            val colors = if (isRtl) spectrumColors.reversedArray() else spectrumColors

            // CLAMP extends the edge colors. This ensures any rounded tips are filled
            // with the start/end colors of the spectrum.
            paint.shader =
                LinearGradient(
                    gradientStart,
                    0f,
                    gradientEnd,
                    0f,
                    colors,
                    null,
                    Shader.TileMode.CLAMP,
                )
        }
    }

    private fun getRadii(roundLeft: Boolean, rOuter: Float, rInner: Float): FloatArray {
        return if (roundLeft) {
            floatArrayOf(rOuter, rOuter, rInner, rInner, rInner, rInner, rOuter, rOuter)
        } else {
            floatArrayOf(rInner, rInner, rOuter, rOuter, rOuter, rOuter, rInner, rInner)
        }
    }

    private fun drawRoundedTrackSection(
        canvas: Canvas,
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        rOuter: Float,
        rInner: Float,
        roundLeft: Boolean,
    ) {
        if (right <= left) return

        val radii = getRadii(roundLeft, rOuter, rInner)

        val path =
            Path().apply { addRoundRect(RectF(left, top, right, bottom), radii, Path.Direction.CW) }
        canvas.drawPath(path, paint)
    }

    companion object {
        private const val DEFAULT_HUE_STEPS = 12

        private fun getDefaultHueColors(context: Context): IntArray {
            // Ensure the controller maps slider values to color_filter_mode_keys correctly,
            // as the keys in R.array.color_filter_mode_keys might be in a different order.
            val keysCount = context.resources.getStringArray(R.array.color_filter_mode_keys).size
            val count = if (keysCount > 0) keysCount else DEFAULT_HUE_STEPS
            val step = 360f / count
            return IntArray(count + 1).apply {
                for (i in 0..count) {
                    this[i] = Color.HSVToColor(floatArrayOf(i * step, 1f, 1f))
                }
            }
        }
    }
}
