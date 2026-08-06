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
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settingslib.widget.SliderPreference
import com.google.android.material.slider.Slider
import com.google.android.material.slider.TickVisibilityMode
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class ColorFilterHueSliderPreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) : SliderPreference(context, attrs) {

    private val modeNames: Array<String> by lazy {
        context.resources.getStringArray(R.array.color_filter_mode_names)
    }

    private val modeHues: FloatArray by lazy {
        val count = modeNames.size
        if (count == 0) return@lazy floatArrayOf()
        val step = 360f / count
        FloatArray(count) { i -> i * step }
    }

    private val degreesPerBucket: Int by lazy {
        val count = if (modeNames.isNotEmpty()) modeNames.size else DEFAULT_BUCKET_COUNT
        360 / count
    }

    init {
        layoutResource = R.layout.color_filter_color_spectrum_preference_slider
        updatesContinuously = true
        setMax(HUE_MAX)
        setMin(HUE_MIN)

        setLabelFormater { value -> getColorName(value.toInt()) }
        setExtraChangeListener { slider, value, _ ->
            val description = getColorName(value.toInt())
            slider.stateDescription = description
            setSliderStateDescription(description)
        }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        getSlider()?.let { slider ->
            slider.tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
            slider.tickTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            slider.tickActiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            slider.tickInactiveTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            val description = getColorName(value)
            slider.stateDescription = description
            setSliderStateDescription(description)
            slider.accessibilityDelegate =
                HueAccessibilityDelegate(slider, slider.accessibilityDelegate)
        }
    }

    /**
     * Material [Slider] internally implements AccessibilityNodeProvider via ExploreByTouchHelper to
     * render its thumb(s) as individual focusable virtual nodes. We must wrap BOTH the standard
     * [View.AccessibilityDelegate] (to intercept actions on the host frame) and the nested
     * [AccessibilityNodeProvider] (to intercept actions sent directly to the thumb's virtual node).
     * Removing the NodeProvider logic would abandon the native ExploreByTouchHelper behavior,
     * causing TalkBack's focus cursor to wrap the entire track instead of properly snapping to the
     * thumb.
     */
    private inner class HueAccessibilityDelegate(
        private val slider: Slider,
        private val existingDelegate: View.AccessibilityDelegate?,
    ) : View.AccessibilityDelegate() {
        override fun getAccessibilityNodeProvider(host: View): AccessibilityNodeProvider? {
            val provider =
                existingDelegate?.getAccessibilityNodeProvider(host)
                    ?: super.getAccessibilityNodeProvider(host)
                    ?: return null
            return HueAccessibilityNodeProvider(provider, slider)
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            return handlePerformAction(slider, action, args)
                ?: existingDelegate?.performAccessibilityAction(host, action, args)
                ?: super.performAccessibilityAction(host, action, args)
        }
    }

    private inner class HueAccessibilityNodeProvider(
        private val delegate: AccessibilityNodeProvider,
        private val slider: Slider,
    ) : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? =
            delegate.createAccessibilityNodeInfo(virtualViewId)

        override fun findAccessibilityNodeInfosByText(
            text: String,
            virtualViewId: Int,
        ): MutableList<AccessibilityNodeInfo>? =
            delegate.findAccessibilityNodeInfosByText(text, virtualViewId)

        override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            return handlePerformAction(slider, action, arguments, delegate, virtualViewId)
                ?: delegate.performAction(virtualViewId, action, arguments)
        }
    }

    private fun handlePerformAction(
        slider: Slider,
        action: Int,
        arguments: Bundle?,
        delegate: AccessibilityNodeProvider? = null,
        virtualViewId: Int = View.NO_ID,
    ): Boolean? {
        return when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ->
                handleScroll(slider, delegate, true, virtualViewId)
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD ->
                handleScroll(slider, delegate, false, virtualViewId)
            android.R.id.accessibilityActionSetProgress ->
                null // Let the native Slider handle it natively
            else -> null
        }
    }

    private fun updateHue(slider: Slider, newHue: Int): Boolean {
        val current = slider.value.roundToInt()
        if (newHue == current) return true

        if (!callChangeListener(newHue)) {
            return false
        }

        slider.value = newHue.toFloat()
        value = newHue

        return true
    }

    private fun handleScroll(
        slider: Slider,
        delegate: AccessibilityNodeProvider?,
        forward: Boolean,
        virtualViewId: Int,
    ): Boolean {
        val current = slider.value.roundToInt()
        val currentIndex = (current + (degreesPerBucket / 2)) / degreesPerBucket
        val targetIndex = if (forward) currentIndex + 1 else currentIndex - 1
        val newHue = (targetIndex * degreesPerBucket).coerceIn(HUE_MIN, HUE_MAX)

        return if (delegate != null && virtualViewId != View.NO_ID) {
            val args =
                Bundle().apply {
                    putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, newHue.toFloat())
                }
            delegate.performAction(virtualViewId, android.R.id.accessibilityActionSetProgress, args)
        } else {
            updateHue(slider, newHue)
        }
    }

    private fun getColorName(hue: Int): String {
        if (modeNames.isEmpty() || modeNames.size != modeHues.size) {
            return ""
        }
        var bestIndex = 0
        var minDiff = Float.MAX_VALUE
        for (i in modeHues.indices) {
            val diff = abs(hue - modeHues[i]).let { min(it, 360f - it) }
            if (diff < minDiff) {
                minDiff = diff
                bestIndex = i
            }
        }
        return modeNames[bestIndex]
    }

    companion object {
        internal const val HUE_MIN = 0
        internal const val HUE_MAX = 359
        private const val DEFAULT_BUCKET_COUNT = 12
    }
}
