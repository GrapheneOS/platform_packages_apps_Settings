/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.input.gamecontroller

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** Base class for game controller mapping preferences. */
sealed class MappingPreference {
    abstract val key: String
    @get:StringRes abstract val nameResId: Int
    @get:DrawableRes abstract val iconResId: Int
}

/** Mapping preference for a gamepad button. */
data class ButtonMappingPreference(
    override val key: String,
    @StringRes override val nameResId: Int,
    @DrawableRes override val iconResId: Int,
    val button: Int,
) : MappingPreference()

/** Mapping preference for gamepad motion axes. */
data class AxisMappingPreference(
    override val key: String,
    @StringRes override val nameResId: Int,
    @DrawableRes override val iconResId: Int,
    val axes: Array<Int>,
) : MappingPreference() {
    // Required to compare the `axes` array by content instead of by reference.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as AxisMappingPreference

        if (key != other.key) return false
        if (nameResId != other.nameResId) return false
        if (iconResId != other.iconResId) return false
        if (!axes.contentEquals(other.axes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + nameResId
        result = 31 * result + iconResId
        result = 31 * result + axes.contentHashCode()
        return result
    }
}

