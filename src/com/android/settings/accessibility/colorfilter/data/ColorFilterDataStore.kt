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
import android.provider.Settings
import android.util.Log
import com.android.settings.R
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedDataObservable
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore

/**
 * DataStore for accessibility color filter modes.
 *
 * Provides type-safe read and write access to color filter predefined mode settings.
 *
 * @param context The application context used to access system resources and secure settings.
 */
open class ColorFilterDataStore(private val context: Context) :
    KeyValueStore, KeyedDataObservable<String>(), KeyedObserver<String> {

    protected val secureStore = SettingsSecureStore.get(context)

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

    protected fun getBaseColor(combinedValue: Int): Int {
        return combinedValue and MASK_RGB_COLOR
    }

    /**
     * Checks whether the given key is supported by this data store.
     *
     * @param key The setting or mode key to check.
     * @return `true` if the key is supported, `false` otherwise.
     */
    override fun contains(key: String): Boolean {
        return modeColorMap.containsKey(key)
    }

    /**
     * Returns the default value for the specified setting or mode key.
     *
     * @param key The setting or mode key to retrieve the default value for.
     * @param valueType The expected type class of the return value.
     * @return The default value cast to [T], or `null` if the key is unsupported or type
     *   mismatches.
     */
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getDefaultValue(key: String, valueType: Class<T>): T? {
        if (modeColorMap.containsKey(key)) {
            return (modeColorMap[key] == DEFAULT_COLOR) as? T
        }
        return null
    }

    /**
     * Retrieves the current persisted value for the specified setting or mode key.
     *
     * @param key The setting or mode key to retrieve.
     * @param valueType The expected type class of the return value.
     * @return The current value cast to [T], or `null` if unsupported or not set.
     */
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getValue(key: String, valueType: Class<T>): T? {
        val currentValue = colorFilterValue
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

    /**
     * Sets or updates the value for the specified setting or mode key.
     *
     * @param key The setting or mode key to modify.
     * @param valueType The expected type class of the value being set.
     * @param value The new value to persist.
     */
    override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) {
        if (modeColorMap.containsKey(key)) {
            if (value == null || value == false) {
                val currentValue = colorFilterValue
                val currentBaseColor =
                    if (currentValue != null) getBaseColor(currentValue) else DEFAULT_COLOR
                if (currentBaseColor == modeColorMap[key]) {
                    colorFilterValue = 0
                }
                return
            }
            if (value !is Boolean) return
            val selectedBaseColor = modeColorMap[key] ?: 0
            colorFilterValue = selectedBaseColor
            return
        }
        Log.w(TAG, "Unsupported key: $key")
    }

    override fun onKeyChanged(key: String, reason: Int) {}

    companion object {
        private const val TAG = "ColorFilterDataStore"

        // Bitmask for extracting the 24-bit RGB base color from a combined color filter value.
        internal const val MASK_RGB_COLOR = 0x00FFFFFF
        // Bitmask to set the alpha channel to opaque (255).
        internal const val MASK_OPAQUE_ALPHA = 0xFF000000.toInt()

        // TODO (b/531454847): Move to default in config, now using local value for default color
        // for accessibility color filter (Blue, 0x0000FF).
        private const val DEFAULT_COLOR = 0x0000FF

        internal const val KEY_COLOR_FILTER = Settings.Secure.ACCESSIBILITY_COLOR_FILTER
    }
}
