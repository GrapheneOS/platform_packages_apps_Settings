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
import androidx.fragment.app.FragmentActivity
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel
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

    private val originalLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        val activity = Robolectric.setupActivity(FragmentActivity::class.java)
        context = activity
        val locale = if (direction == View.LAYOUT_DIRECTION_RTL) Locale("ar") else Locale.ENGLISH
        Locale.setDefault(locale)
        val config = context.resources.configuration
        config.setLocale(locale)
        // Establishes LTR (0) or RTL (1) layout properties
        config.setLayoutDirection(locale)
        context.resources.updateConfiguration(config, context.resources.displayMetrics)

        textReadingPreviewItem = TextReadingPreviewItem()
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
    fun setPreviewAdapter_updatesAdapterOnBinding() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }

        textReadingPreviewItem.previewAdapter = mockAdapter
        val localView =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        textReadingPreviewItem.onBindView(localView)

        val viewPager = localView.findViewById<ViewPager>(R.id.preview_pager)
        assertThat(viewPager.adapter).isEqualTo(mockAdapter)
    }

    @Test
    fun onBindView_noSavedState_defaultsToRtlAwareIndex() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }
        textReadingPreviewItem.previewAdapter = mockAdapter

        val localView =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        textReadingPreviewItem.onBindView(localView)

        val viewPager = localView.findViewById<ViewPager>(R.id.preview_pager)
        val expectedPage = if (direction == View.LAYOUT_DIRECTION_RTL) 2 else 0
        assertThat(viewPager.currentItem).isEqualTo(expectedPage)
    }

    @Test
    fun onBindView_pagerIndicatorVisibility_dependsOnAdapterCount() {
        val mockAdapter = mock<PreviewPagerAdapter> { on { count } doReturn 3 }

        mockAdapter.stub { on { count } doReturn 2 }
        textReadingPreviewItem.previewAdapter = mockAdapter
        val viewForTwo =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        textReadingPreviewItem.onBindView(viewForTwo)
        val indicatorForTwo = viewForTwo.findViewById<View>(R.id.page_indicator)
        assertThat(indicatorForTwo.visibility).isEqualTo(View.VISIBLE)

        mockAdapter.stub { on { count } doReturn 1 }
        textReadingPreviewItem.previewAdapter = mockAdapter
        val viewForOne =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        textReadingPreviewItem.onBindView(viewForOne)
        val indicatorForOne = viewForOne.findViewById<View>(R.id.page_indicator)
        assertThat(indicatorForOne.visibility).isEqualTo(View.GONE)
    }

    @Test
    fun onBindView_setsViewNonClickable() {
        val localView =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        localView.isClickable = true

        textReadingPreviewItem.onBindView(localView)

        assertThat(localView.isClickable).isFalse()
    }

    @Test
    fun onBindView_navigationButtons_isEnabledDependsOnCurrentItem() {
        // Page 0: prev disabled, next enabled
        val (_, prevButton0, nextButton0) = bindViewWithAdapter(count = 3, initialPage = 0)
        assertThat(prevButton0.isEnabled).isFalse()
        assertThat(prevButton0.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton0.isEnabled).isTrue()
        assertThat(nextButton0.visibility).isEqualTo(View.VISIBLE)

        // Page 1: prev enabled, next enabled
        val (_, prevButton1, nextButton1) = bindViewWithAdapter(count = 3, initialPage = 1)
        assertThat(prevButton1.isEnabled).isTrue()
        assertThat(prevButton1.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton1.isEnabled).isTrue()
        assertThat(nextButton1.visibility).isEqualTo(View.VISIBLE)

        // Page 2: prev enabled, next disabled
        val (_, prevButton2, nextButton2) = bindViewWithAdapter(count = 3, initialPage = 2)
        assertThat(prevButton2.isEnabled).isTrue()
        assertThat(prevButton2.visibility).isEqualTo(View.VISIBLE)
        assertThat(nextButton2.isEnabled).isFalse()
        assertThat(nextButton2.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun onPageSelected_updatesNavigationButtons() {
        val (viewPager, prevButton, nextButton) = bindViewWithAdapter(count = 3)

        // Initial state (Page 0)
        assertThat(prevButton.isEnabled).isFalse()
        assertThat(nextButton.isEnabled).isTrue()

        // Page 1
        viewPager.setCurrentItem(1, false)
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(nextButton.isEnabled).isTrue()

        // Page 2
        viewPager.setCurrentItem(2, false)
        assertThat(prevButton.isEnabled).isTrue()
        assertThat(nextButton.isEnabled).isFalse()
    }

    @Test
    fun navigationButtons_click_updatesCurrentItem() {
        val (viewPager, prevButton, nextButton) = bindViewWithAdapter(count = 3, initialPage = 1)

        // Click prev
        prevButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(0)

        // Click next
        nextButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(1)

        nextButton.performClick()
        assertThat(viewPager.currentItem).isEqualTo(2)
    }

    private fun bindViewWithAdapter(
        count: Int,
        initialPage: Int = 0,
    ): Triple<ViewPager, View, View> {
        val localRootView =
            LayoutInflater.from(context).inflate(textReadingPreviewItem.layoutResource, null)
        (context as FragmentActivity).setContentView(localRootView)
        val viewModel = PreviewPagerViewModel.get(context)!!
        viewModel.setPageIndex("TextReadingPreviewItem", initialPage)

        val mockAdapter = mock<PreviewPagerAdapter> { on { this.count } doReturn count }
        textReadingPreviewItem.previewAdapter = mockAdapter
        textReadingPreviewItem.onBindView(localRootView)
        val viewPager = localRootView.findViewById<ViewPager>(R.id.preview_pager)
        val isRtl = direction == View.LAYOUT_DIRECTION_RTL
        val (prevId, nextId) = getNavigationButtonIds(isRtl)
        return Triple(
            viewPager,
            localRootView.findViewById(prevId),
            localRootView.findViewById(nextId),
        )
    }

    private fun getNavigationButtonIds(isRtl: Boolean): Pair<Int, Int> {
        return if (isRtl) {
            R.id.preview_right_button to R.id.preview_left_button
        } else {
            R.id.preview_left_button to R.id.preview_right_button
        }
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
