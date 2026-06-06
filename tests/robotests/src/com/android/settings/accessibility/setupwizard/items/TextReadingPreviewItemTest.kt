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
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.display.PreviewPagerAdapter
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric

/** Tests for [TextReadingPreviewItem]. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class TextReadingPreviewItemTest(private val direction: Int) {

    private lateinit var context: Context
    private lateinit var textReadingPreviewItem: TextReadingPreviewItem
    private lateinit var rootView: View

    private val originalLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val locale = if (direction == View.LAYOUT_DIRECTION_RTL) Locale("ar") else Locale.ENGLISH
        Locale.setDefault(locale)
        val config = context.resources.configuration
        config.setLocale(locale)
        // Establishes LTR (0) or RTL (1) layout properties
        config.setLayoutDirection(locale)
        context.resources.updateConfiguration(config, context.resources.displayMetrics)

        textReadingPreviewItem = TextReadingPreviewItem()
        rootView = LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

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
    fun setCurrentItem_updatesValueAndTriggersChange() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }
        textReadingPreviewItem.previewAdapter = mockAdapter
        val newItemIndex = 2

        textReadingPreviewItem.currentItem = newItemIndex
        textReadingPreviewItem.onBindView(rootView)

        val viewPager = rootView.findViewById<ViewPager>(R.id.preview_pager)
        assertThat(viewPager.currentItem).isEqualTo(newItemIndex)
    }

    @Test
    fun setPreviewAdapter_updatesAdapterOnBinding() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }

        textReadingPreviewItem.previewAdapter = mockAdapter
        textReadingPreviewItem.onBindView(rootView)

        val viewPager = rootView.findViewById<ViewPager>(R.id.preview_pager)
        assertThat(viewPager.adapter).isEqualTo(mockAdapter)
    }

    @Test
    fun onBindView_pagerIndicatorVisibility_dependsOnAdapterCount() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }
        val indicator = rootView.findViewById<View>(R.id.page_indicator)

        mockAdapter.stub { on { count } doReturn 2 }
        textReadingPreviewItem.previewAdapter = mockAdapter
        textReadingPreviewItem.onBindView(rootView)
        assertThat(indicator.visibility).isEqualTo(View.VISIBLE)

        mockAdapter.stub { on { count } doReturn 1 }
        textReadingPreviewItem.previewAdapter = mockAdapter
        textReadingPreviewItem.onBindView(rootView)
        assertThat(indicator.visibility).isEqualTo(View.GONE)
    }

    @Test
    fun onBindView_setsViewNonClickable() {
        rootView.isClickable = true

        textReadingPreviewItem.onBindView(rootView)

        assertThat(rootView.isClickable).isFalse()
    }

    @Test
    fun onBindView_navigationButtons_isEnabledDependsOnCurrentItem() {
        val (viewPager, prevButton, nextButton) = bindViewWithAdapter(count = 3)

        // Page 0: prev disabled, next enabled
        textReadingPreviewItem.currentItem = 0
        textReadingPreviewItem.onBindView(rootView)
        assertThat(prevButton.isEnabled).isFalse()
        assertThat(prevButton.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton.isEnabled).isTrue()
        assertThat(nextButton.visibility).isEqualTo(View.VISIBLE)

        // Page 1: prev enabled, next enabled
        textReadingPreviewItem.currentItem = 1
        textReadingPreviewItem.onBindView(rootView)
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(prevButton.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton.isEnabled).isTrue()
        assertThat(nextButton.visibility).isEqualTo(View.VISIBLE)

        // Page 2: prev enabled, next disabled
        textReadingPreviewItem.currentItem = 2
        textReadingPreviewItem.onBindView(rootView)
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(prevButton.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton.isEnabled).isFalse()
        assertThat(nextButton.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun onPageSelected_updatesNavigationButtons() {
        val (viewPager, prevButton, nextButton) = bindViewWithAdapter(count = 3)

        // Initial state (Page 0)
        assertThat(prevButton.isEnabled).isFalse()
        assertThat(nextButton.isEnabled).isTrue()

        // Page 1
        viewPager.currentItem = 1
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(nextButton.isEnabled).isTrue()

        // Page 2
        viewPager.currentItem = 2
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(nextButton.isEnabled).isFalse()
    }

    @Test
    fun navigationButtons_click_updatesCurrentItem() {
        val (viewPager, prevButton, nextButton) = bindViewWithAdapter(count = 3)

        // Start at Page 1
        textReadingPreviewItem.currentItem = 1
        textReadingPreviewItem.onBindView(rootView)

        // Click prev
        prevButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(0)

        // Click next
        nextButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(1)

        nextButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(2)
    }

    private fun bindViewWithAdapter(count: Int): Triple<ViewPager, View, View> {
        val mockAdapter = mock<PreviewPagerAdapter> { on { this.count } doReturn count }
        textReadingPreviewItem.previewAdapter = mockAdapter
        textReadingPreviewItem.onBindView(rootView)
        val viewPager = rootView.findViewById<ViewPager>(R.id.preview_pager)
        val isRtl = direction == View.LAYOUT_DIRECTION_RTL
        val (prevId, nextId) = TextReadingPreviewItem.getNavigationButtonIds(isRtl)
        return Triple(viewPager, rootView.findViewById(prevId), rootView.findViewById(nextId))
    }

    companion object {
        @JvmStatic
        // Names the output name={0}, pointing to the first item in the arra
        @ParameterizedRobolectricTestRunner.Parameters(name = "direction={0}")
        fun data() =
            listOf(
                arrayOf(View.LAYOUT_DIRECTION_LTR), // This passes 0 -> direction = 0
                arrayOf(View.LAYOUT_DIRECTION_RTL), // This passes 1 -> direction = 1
            )
    }
}
