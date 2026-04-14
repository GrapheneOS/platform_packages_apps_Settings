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
import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Tests for [TextReadingPreviewItem]. */
@RunWith(RobolectricTestRunner::class)
class TextReadingPreviewItemTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val textReadingPreviewItem: TextReadingPreviewItem = TextReadingPreviewItem()
    private val rootView: View =
        LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)

    @Test
    fun getLayoutResource_returnsCorrectLayout() {
        assertThat(textReadingPreviewItem.layoutResource)
            .isEqualTo(R.layout.setup_items_text_reading_preview)
    }

    @Test
    fun isGroupDivider_returnsTrue() {
        assertThat(textReadingPreviewItem.isGroupDivider).isTrue()
    }

    @Test
    fun isEnabled_default_returnsTrue() {
        assertThat(textReadingPreviewItem.isEnabled).isTrue()
    }

    @Test
    fun isEnabled_setAttributeFalse_returnsFalse() {
        val attrs: AttributeSet =
            Robolectric.buildAttributeSet().addAttribute(android.R.attr.enabled, "false").build()

        val itemWithAttrs = TextReadingPreviewItem(context, attrs)

        assertThat(itemWithAttrs.isEnabled).isFalse()
    }

    @Test
    fun onBindView_setsViewNonClickable() {
        rootView.isClickable = true

        textReadingPreviewItem.onBindView(rootView)

        assertThat(rootView.isClickable).isFalse()
    }
}
