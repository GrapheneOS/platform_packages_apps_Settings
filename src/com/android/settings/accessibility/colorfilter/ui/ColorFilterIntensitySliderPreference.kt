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
import android.util.AttributeSet
import com.android.settingslib.widget.SliderPreference

class ColorFilterIntensitySliderPreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    SliderPreference(context, attrs, defStyleAttr) {

    init {
        updatesContinuously = true
        setTickVisible(false)
        setMax(INTENSITY_MAX)
        setMin(INTENSITY_MIN)
    }

    companion object {
        internal const val INTENSITY_MIN = 20
        internal const val INTENSITY_MAX = 100
    }
}
