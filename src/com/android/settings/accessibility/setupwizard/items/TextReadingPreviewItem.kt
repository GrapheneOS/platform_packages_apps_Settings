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

package com.android.settings.accessibility.setupwizard.items

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.android.settings.R
import com.google.android.setupdesign.items.AbstractItem

/** A custom item acting as a preview for text reading settings within a Setup Wizard page. */
class TextReadingPreviewItem : AbstractItem {

    private var isItemEnabled = true

    constructor() : super()

    constructor(context: Context, attrs: AttributeSet) : super(context, attrs) {
        context.obtainStyledAttributes(attrs, R.styleable.TextReadingPreviewItem).use { a ->
            isItemEnabled =
                a.getBoolean(R.styleable.TextReadingPreviewItem_android_enabled, isItemEnabled)
        }
    }

    override fun getLayoutResource(): Int = R.layout.setup_items_text_reading_preview

    override fun onBindView(view: View) {
        /**
         * We explicitly set isClickable to false that prevents the theme from triggering accidental
         * visual feedback, such as ripple effects or highlights, which can occur even if no
         * ClickListener is attached.
         */
        view.isClickable = false
    }

    override fun isEnabled(): Boolean = isItemEnabled

    /**
     * Set as a GroupDivider to suppress default list backgrounds and ensure the preceding item is
     * styled correctly as the last element in its group.
     */
    override fun isGroupDivider(): Boolean = true
}
