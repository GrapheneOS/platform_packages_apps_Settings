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
import android.text.Html
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityFooterPreferenceController

class ColorFilterFooterPreferenceController(context: Context, key: String) :
    AccessibilityFooterPreferenceController(context, key) {

    init {
        setIntroductionTitle(mContext.getString(R.string.accessibility_color_filter_about_title))
        setSummary(
            Html.fromHtml(
                mContext.getString(R.string.accessibility_display_color_filter_preference_subtitle),
                Html.FROM_HTML_MODE_COMPACT,
                /* imageGetter= */ null,
                /* tagHandler= */ null,
            )
        )
    }
}
