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

package com.android.settings.accessibility.colorcorrection.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.testing.EmptyFragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel
import com.android.settings.widget.DotsPageIndicator
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class ColorCorrectionPreviewHelperTest {
    private lateinit var scenario: ActivityScenario<EmptyFragmentActivity>
    private lateinit var activity: FragmentActivity
    private lateinit var context: Context
    private lateinit var helper: ColorCorrectionPreviewHelper
    private lateinit var headerView: View
    private lateinit var viewPager: ViewPager
    private lateinit var pageIndicator: DotsPageIndicator
    private lateinit var leftButton: ImageButton
    private lateinit var rightButton: ImageButton

    @Before
    fun setUp() {
        scenario = ActivityScenario.launch(EmptyFragmentActivity::class.java)
        scenario.onActivity { act ->
            activity = act
            context = act
            helper = ColorCorrectionPreviewHelper(context)

            // Inflate the real redesign preview layout
            headerView =
                LayoutInflater.from(context).inflate(R.layout.color_correction_preview, null)
            activity.setContentView(headerView)
            viewPager = headerView.findViewById(R.id.preview_pager)
            pageIndicator = headerView.findViewById(R.id.page_indicator)
            leftButton = headerView.findViewById(R.id.preview_left_button)
            rightButton = headerView.findViewById(R.id.preview_right_button)

            // Measure and layout the view so ViewPager has non-zero width to process page changes
            layoutView(headerView, 1080, 1920)
        }
    }

    @After
    fun tearDown() {
        if (::scenario.isInitialized) {
            scenario.close()
        }
    }

    @Test
    fun setup_bindsAdapter_createsThreePages() {
        helper.setup(headerView)

        assertThat(viewPager.adapter).isNotNull()
        assertThat(viewPager.adapter!!.count).isEqualTo(3)
        assertThat(viewPager.clipToOutline).isTrue()
        assertThat(viewPager.background).isNotNull()
    }

    @Test
    fun setup_initialPageIsZero_leftButtonIsInvisible_rightButtonIsVisible() {
        helper.setup(headerView)

        assertThat(viewPager.currentItem).isEqualTo(0)
        assertThat(leftButton.isEnabled).isFalse()
        assertThat(leftButton.alpha).isEqualTo(0.5f)
        assertThat(rightButton.isEnabled).isTrue()
        assertThat(rightButton.alpha).isEqualTo(1.0f)
    }

    @Test
    fun setup_swipeToPageOne_bothButtonsAreVisible() {
        helper.setup(headerView)

        // Swipe programmatically to page 1
        viewPager.setCurrentItem(1, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(leftButton.isEnabled).isTrue()
        assertThat(leftButton.alpha).isEqualTo(1.0f)
        assertThat(rightButton.isEnabled).isTrue()
        assertThat(rightButton.alpha).isEqualTo(1.0f)
    }

    @Test
    fun setup_swipeToPageTwo_leftButtonIsVisible_rightButtonIsInvisible() {
        helper.setup(headerView)

        // Swipe programmatically to page 2
        viewPager.setCurrentItem(2, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(leftButton.isEnabled).isTrue()
        assertThat(leftButton.alpha).isEqualTo(1.0f)
        assertThat(rightButton.isEnabled).isFalse()
        assertThat(rightButton.alpha).isEqualTo(0.5f)
    }

    @Test
    fun rightButtonClick_swipesToPageOne() {
        helper.setup(headerView)

        assertThat(viewPager.currentItem).isEqualTo(0)

        // Perform click on the right navigation button
        rightButton.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(viewPager.currentItem).isEqualTo(1)
        assertThat(leftButton.isEnabled).isTrue()
        assertThat(leftButton.alpha).isEqualTo(1.0f)
        assertThat(rightButton.isEnabled).isTrue()
        assertThat(rightButton.alpha).isEqualTo(1.0f)
    }

    @Test
    fun leftButtonClick_swipesBackToPageZero() {
        helper.setup(headerView)
        viewPager.setCurrentItem(1, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(viewPager.currentItem).isEqualTo(1)

        // Perform click on the left navigation button
        leftButton.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(viewPager.currentItem).isEqualTo(0)
        assertThat(leftButton.isEnabled).isFalse()
        assertThat(leftButton.alpha).isEqualTo(0.5f)
        assertThat(rightButton.isEnabled).isTrue()
        assertThat(rightButton.alpha).isEqualTo(1.0f)
    }

    @Test
    @Config(qualifiers = "h800dp")
    fun shouldUseStickyHeader_screenTallEnough_returnsTrue() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 800dp here to ensure it's tall enough.
        val result = ColorCorrectionPreviewHelper.shouldUseStickyHeader(context)
        assertThat(result).isTrue()
    }

    @Test
    @Config(qualifiers = "h300dp")
    fun shouldUseStickyHeader_screenTooShort_returnsFalse() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 300dp here to ensure it's too short.
        val result = ColorCorrectionPreviewHelper.shouldUseStickyHeader(context)
        assertThat(result).isFalse()
    }

    @Test
    fun shouldUseStickyHeader_onException_returnsFalse() {
        val mockContext =
            mock<Context> {
                on { getSystemService(any()) } doThrow RuntimeException("Mock inflation fail")
            }

        val result = ColorCorrectionPreviewHelper.shouldUseStickyHeader(mockContext)

        assertThat(result).isFalse()
    }

    @Test
    fun setup_withViewModel_restoresIndex() {
        val viewModel = ViewModelProvider(activity).get(PreviewPagerViewModel::class.java)
        viewModel.setPageIndex("ColorCorrectionPreview", 2)

        helper.setup(headerView)

        assertThat(viewPager.currentItem).isEqualTo(2)
    }

    @Test
    fun setup_withViewModel_savesIndexOnPageChange() {
        val viewModel = ViewModelProvider(activity).get(PreviewPagerViewModel::class.java)
        viewModel.setPageIndex("ColorCorrectionPreview", 0)

        helper.setup(headerView)

        // Programmatically swipe to page 1
        viewPager.setCurrentItem(1, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertThat(viewModel.getPageIndex("ColorCorrectionPreview")).isEqualTo(1)
    }

    @Test
    fun setup_instantiatesCorrectPagesAndViews() {
        helper.setup(headerView)

        // Force ViewPager to instantiate all items by setting offscreenPageLimit to max
        viewPager.offscreenPageLimit = 2
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        // Page 0 (ARCH) should have R.id.image1
        assertThat(viewPager.findViewById<View>(R.id.image1)).isNotNull()
        // Page 1 (MAP) should have R.id.preview_map
        assertThat(viewPager.findViewById<View>(R.id.preview_map)).isNotNull()
        // Page 2 (EMAIL) should have R.id.preview_text_with_links
        val emailBody = viewPager.findViewById<TextView>(R.id.preview_text_with_links)
        assertThat(emailBody).isNotNull()
        assertThat(emailBody.text.toString()).contains("shared document")
    }

    @Test
    fun setup_missingViewPager_returnsNull() {
        val incompleteHeaderView = View(context)
        val controller = helper.setup(incompleteHeaderView)
        assertThat(controller).isNull()
    }

    private fun layoutView(view: View, width: Int, height: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
    }
}
