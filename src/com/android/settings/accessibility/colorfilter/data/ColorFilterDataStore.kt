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

package com.android.settings.accessibility.colorfilter.data

import android.content.Context
import android.graphics.Color
import android.provider.Settings
import android.util.Log
import com.android.settings.R
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedDataObservable
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore
import kotlin.math.roundToInt

/**
 * DataStore for accessibility color filter modes.
 *
 * Provides type-safe read and write access to color filter settings, handling base color and
 * intensity (persisted in the alpha channel of the system color filter setting), and custom hue.
 *
 * Note: Base color 0 is reserved as a sentinel meaning 'no mode selected'. It should not be used as
 * a valid color in R.array.color_filter_type_values. When base color is 0, we still pack intensity
 * to preserve the user's intensity preference when toggling modes.
 *
 * @param context The application context used to access system resources and secure settings.
 */
open class ColorFilterDataStore(private val context: Context) :
    KeyValueStore, KeyedDataObservable<String>(), KeyedObserver<String> {

    protected val secureStore = SettingsSecureStore.get(context)

    private val defaultColor = DEFAULT_COLOR

    private val defaultHue: Int by lazy {
        val hsv = FloatArray(3)
        Color.colorToHSV(defaultColor or MASK_OPAQUE_ALPHA, hsv)
        hsv[0].roundToInt() % 360
    }

    private val modeColorMap: Map<String, Int> by lazy {
        val keys = context.resources.getStringArray(R.array.color_filter_mode_keys)
        val values = context.resources.getIntArray(R.array.color_filter_type_values)
        require(keys.size == values.size) { "Key and value arrays must have the same size." }
        keys.zip(values.asList()).toMap()
    }

    /**
     * Returns the color associated with the given mode key. The returned color is opaque (alpha set
     * to 255).
     *
     * @param key The mode key from R.array.color_filter_mode_keys.
     * @return The color as an Int, or null if the key is not found.
     */
    fun getColor(key: String): Int? {
        val color = modeColorMap[key] ?: return null
        return color or MASK_OPAQUE_ALPHA
    }

    protected var colorFilterValue: Int?
        get() = secureStore.getInt(KEY_COLOR_FILTER)
        set(value) {
            secureStore.setInt(KEY_COLOR_FILTER, value)
        }

    protected fun getStoredBaseColor(): Int {
        val currentValue = colorFilterValue ?: return 0
        return getBaseColor(currentValue)
    }

    protected fun getStoredIntensity(): Int {
        val currentValue = colorFilterValue ?: return DEFAULT_INTENSITY
        return getIntensity(currentValue)
    }

    /**
     * Combines the base color with the intensity. Correctly packs intensity (20-100) into the alpha
     * channel (0x14 to 0x64).
     */
    protected fun getCombinedColorFilterValue(baseColor: Int, intensity: Int): Int {
        // Base color 0 is allowed to preserve intensity when no mode is selected.
        // Allow 0 to pass through without clamping to preserve 'default' sentinel.
        val packedIntensity =
            if (intensity == 0) 0 else intensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
        return ((packedIntensity and MASK_ALPHA_CHANNEL) shl SHIFT_ALPHA) or
            (baseColor and MASK_RGB_COLOR)
    }

    protected fun getBaseColor(combinedValue: Int): Int {
        return combinedValue and MASK_RGB_COLOR
    }

    /** Extracts alpha. Falls back to [DEFAULT_INTENSITY] if alpha is 0. */
    protected fun getIntensity(combinedValue: Int): Int {
        val intensity = (combinedValue ushr SHIFT_ALPHA) and MASK_ALPHA_CHANNEL
        return if (intensity == 0) DEFAULT_INTENSITY else intensity
    }

    protected fun updateSystemColorFilter(baseColor: Int, intensity: Int) {
        colorFilterValue = getCombinedColorFilterValue(baseColor, intensity)
    }

    override fun contains(key: String): Boolean {
        return key == KEY_INTENSITY || key == KEY_HUE || modeColorMap.containsKey(key)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getDefaultValue(key: String, valueType: Class<T>): T? {
        if (key == KEY_INTENSITY) {
            return DEFAULT_INTENSITY as? T
        }
        if (key == KEY_HUE) {
            return defaultHue as? T
        }
        if (modeColorMap.containsKey(key)) {
            return (modeColorMap[key] == DEFAULT_COLOR) as? T
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getValue(key: String, valueType: Class<T>): T? {
        val currentValue = colorFilterValue
        if (key == KEY_INTENSITY) {
            if (currentValue == null) return null
            val intensity = getIntensity(currentValue)
            return intensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY) as? T
        }
        if (key == KEY_HUE) {
            if (currentValue == null) return null
            val currentBaseColor = getBaseColor(currentValue)

            // Try to use stored hue if it matches the current base color (or if no base color is
            // selected)
            val storedHue = secureStore.getInt(KEY_HUE)
            if (storedHue != null) {
                if (currentBaseColor == 0) {
                    return storedHue as? T
                }
                val expectedColor =
                    Color.HSVToColor(floatArrayOf(storedHue.toFloat(), 1.0f, 1.0f)) and
                        MASK_RGB_COLOR
                if (expectedColor == currentBaseColor) {
                    return storedHue as? T
                }
            }

            val baseColor = if (currentBaseColor == 0) DEFAULT_COLOR else currentBaseColor
            val hsv = FloatArray(3)
            Color.colorToHSV(baseColor or MASK_OPAQUE_ALPHA, hsv)
            return (hsv[0].roundToInt() % 360) as? T
        }
        if (modeColorMap.containsKey(key)) {
            if (currentValue == null) return null
            val baseColor = getBaseColor(currentValue)
            if (baseColor == 0) {
                return false as? T
            }
            return (baseColor == modeColorMap[key]) as? T
        }
        return null
    }

    override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) {
        if (key == KEY_INTENSITY) {
            if (value == null) {
                updateSystemColorFilter(getStoredBaseColor(), DEFAULT_INTENSITY)
                return
            }
            if (value !is Int) return
            updateSystemColorFilter(getStoredBaseColor(), value)
            return
        }
        if (key == KEY_HUE) {
            if (value == null) {
                secureStore.setInt(KEY_HUE, null)
                return
            }
            if (value !is Int) return
            val hsv = floatArrayOf(value.toFloat(), 1.0f, 1.0f)
            val selectedBaseColor = Color.HSVToColor(hsv) and MASK_RGB_COLOR
            secureStore.setInt(KEY_HUE, value)
            updateSystemColorFilter(selectedBaseColor, getStoredIntensity())
            return
        }
        if (modeColorMap.containsKey(key)) {
            if (value == null || value == false) {
                val currentValue = colorFilterValue
                val currentBaseColor =
                    if (currentValue != null) getBaseColor(currentValue) else DEFAULT_COLOR
                if (currentBaseColor == modeColorMap[key]) {
                    updateSystemColorFilter(0, getStoredIntensity())
                }
                return
            }
            if (value !is Boolean) return
            val selectedBaseColor = modeColorMap[key] ?: 0
            updateSystemColorFilter(selectedBaseColor, getStoredIntensity())
            return
        }
        Log.w(TAG, "Unsupported key: $key")
    }

    override fun onKeyChanged(key: String, reason: Int) {}

    companion object {
        private const val TAG = "ColorFilterDataStore"

        // Bitmask for extracting the 24-bit RGB base color from a combined color filter value.
        internal const val MASK_RGB_COLOR = 0x00FFFFFF
        // Bitmask for extracting the 8-bit alpha/intensity channel.
        internal const val MASK_ALPHA_CHANNEL = 0xFF
        // Bit shift amount for the alpha/intensity channel in an ARGB integer.
        internal const val SHIFT_ALPHA = 24
        // Bitmask to set the alpha channel to opaque (255).
        internal const val MASK_OPAQUE_ALPHA = 0xFF000000.toInt()

        // TODO (b/531454847): Move to default in config, now using local value for default color
        // for accessibility color filter (Blue, 0x0000FF).
        private const val DEFAULT_COLOR = 0x0000FF
        // TODO (b/531454847): Move to default in config, now using local value for intensity level
        // for accessibility color filter (40%).
        internal const val DEFAULT_INTENSITY = 40

        internal const val MIN_INTENSITY = 20
        internal const val MAX_INTENSITY = 100

        internal const val KEY_COLOR_FILTER = Settings.Secure.ACCESSIBILITY_COLOR_FILTER

        // The color_filter_intensity is not an official setting. It is a local preference key
        // used by this data store to expose the intensity value, which is packed into the alpha
        // channel of ACCESSIBILITY_COLOR_FILTER.
        internal const val KEY_INTENSITY = "color_filter_intensity"
        // The color_filter_hue is a transient secure setting (not an official Setting, not part
        // of Backup & Restore) and is only used for temporary 360 boundary preservation.
        internal const val KEY_HUE = "color_filter_hue"
    }
}
