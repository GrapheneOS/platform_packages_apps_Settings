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
import android.os.SystemClock
import android.provider.Settings
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.testing.EmptyFragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel
import com.android.settings.widget.DotsPageIndicator
import com.android.settingslib.datastore.SettingsSecureStore
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameter
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestParameterInjector::class)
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

    private var lastPeekingArg: Boolean? = null
    private lateinit var peekingCallback: (Boolean) -> Boolean

    @Before
    fun setUp() {
        lastPeekingArg = null
        scenario = ActivityScenario.launch(EmptyFragmentActivity::class.java)
        scenario.onActivity { act ->
            activity = act
            context = act
            peekingCallback = { peeking ->
                lastPeekingArg = peeking
                SettingsSecureStore.get(context)
                    .getBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED) == true
            }
            helper = ColorCorrectionPreviewHelper(context, peekingCallback)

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
    fun setup_adapterHasPageTitles_andViewsHaveContentDescription() {
        helper.setup(headerView)
        val adapter = viewPager.adapter!!

        assertThat(adapter.getPageTitle(0))
            .isEqualTo(context.getString(R.string.color_correction_preview_photo_title))
        assertThat(adapter.getPageTitle(1))
            .isEqualTo(context.getString(R.string.color_correction_preview_map_title))
        assertThat(adapter.getPageTitle(2))
            .isEqualTo(context.getString(R.string.color_correction_preview_email_title))

        val photoView = adapter.instantiateItem(viewPager, 0) as View
        val mapView = adapter.instantiateItem(viewPager, 1) as View
        val emailView = adapter.instantiateItem(viewPager, 2) as View

        assertThat(photoView.contentDescription)
            .isEqualTo(context.getString(R.string.color_correction_preview_photo_title))
        assertThat(mapView.contentDescription)
            .isEqualTo(context.getString(R.string.color_correction_preview_map_title))
        assertThat(emailView.contentDescription)
            .isEqualTo(context.getString(R.string.color_correction_preview_email_title))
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

    @Test
    fun touchPeek_longPressStarts_notifiesPeekingStart() {
        helper.setup(headerView)

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f

        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(lastPeekingArg).isEqualTo(true)
    }

    @Test
    fun touchPeek_longPressEnds_notifiesPeekingEnd() {
        helper.setup(headerView)

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f

        // Trigger the peeking start
        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        val upTime = downTime + ViewConfiguration.getLongPressTimeout()
        val upEvent =
            MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(upEvent)
        upEvent.recycle()
        ShadowLooper.idleMainLooper()

        assertThat(lastPeekingArg).isEqualTo(false)
    }

    @Test
    fun touchPeek_secondPointerDown_cancelsPeekingStart() {
        helper.setup(headerView)

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f

        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()

        // Second finger touches down before long press timeout
        val pointerDownEvent =
            MotionEvent.obtain(
                downTime,
                downTime + 100,
                MotionEvent.ACTION_POINTER_DOWN,
                centerX,
                centerY,
                0,
            )
        viewPager.dispatchTouchEvent(pointerDownEvent)
        pointerDownEvent.recycle()

        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(lastPeekingArg).isNull()
    }

    @Test
    fun viewPagerDetached_isPeeking_notifiesPeekingEnd() {
        helper.setup(headerView)

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f

        // Trigger the peeking start
        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )
        assertThat(lastPeekingArg).isEqualTo(true)

        // Detach the view pager from its parent view group
        val parent = viewPager.parent as ViewGroup
        parent.removeView(viewPager)
        ShadowLooper.idleMainLooper()

        // Verify that it automatically triggered peeking end
        assertThat(lastPeekingArg).isEqualTo(false)
    }

    @Test
    fun touchPeek_onEmailPage_longPressStarts_notifiesPeekingStart() {
        helper.setup(headerView)
        // Swipe to email page (2)
        viewPager.setCurrentItem(2, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f

        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(lastPeekingArg).isEqualTo(true)
    }

    @Test
    fun touchPeek_moveExceedingTouchSlop_doesNotStartPeeking() {
        helper.setup(headerView)

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()

        // Move beyond touch slop
        val moveEvent =
            MotionEvent.obtain(
                downTime,
                downTime + 10,
                MotionEvent.ACTION_MOVE,
                centerX + touchSlop + 1,
                centerY,
                0,
            )
        viewPager.dispatchTouchEvent(moveEvent)
        moveEvent.recycle()

        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(lastPeekingArg).isNull()
    }

    @Test
    fun setup_colorCorrectionState_setsAccessibleHoldActionOnPreviewPages(
        @TestParameter isEnabled: Boolean
    ) {
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, isEnabled)

        helper.setup(headerView)
        val page = viewPager.adapter?.instantiateItem(viewPager, 0) as View

        verifyA11yHoldActionExisting(viewPager, expectedExisting = isEnabled)
    }

    @Test
    fun observer_colorCorrectionStateChanged_updatesAccessibleHoldActionOnPreviewPages(
        @TestParameter wasEnabled: Boolean
    ) {
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, wasEnabled)
        helper.setup(headerView)
        val page = viewPager.adapter?.instantiateItem(viewPager, 0) as View

        val newEnabled = !wasEnabled
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, newEnabled)
        ShadowLooper.idleMainLooper()

        verifyA11yHoldActionExisting(page, expectedExisting = newEnabled)
    }

    @Test
    fun detached_unregistersObserver() {
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, false)
        helper.setup(headerView)
        val page = viewPager.adapter?.instantiateItem(viewPager, 0) as View

        (viewPager.parent as ViewGroup).removeView(viewPager)

        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, true)
        ShadowLooper.idleMainLooper()

        // Because the observer was unregistered on detach, the page action list is unchanged
        verifyA11yHoldActionExisting(page, expectedExisting = false)
    }

    @Test
    fun touchPeek_activePeeking_keepsAccessibleHoldActionAttached() {
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, true)
        helper.setup(headerView)
        val page = viewPager.adapter?.instantiateItem(viewPager, 0) as View

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f
        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        // During peek hold, setting is temporarily set to false, but action remains attached
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, false)
        ShadowLooper.idleMainLooper()

        verifyA11yHoldActionExisting(page, expectedExisting = true)
    }

    @Test
    fun touchPeek_colorCorrectionDisabled_doesNotStartPeekingOrAttachHoldAction() {
        SettingsSecureStore.get(context)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, false)
        helper.setup(headerView)
        val page = viewPager.adapter?.instantiateItem(viewPager, 0) as View

        val centerX = viewPager.width / 2f
        val centerY = viewPager.height / 2f
        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(peekingCallback(true)).isFalse()
        verifyA11yHoldActionExisting(page, expectedExisting = false)
    }

    private fun verifyA11yHoldActionExisting(page: View, expectedExisting: Boolean) {
        val info = AccessibilityNodeInfo.obtain()
        page.onInitializeAccessibilityNodeInfo(info)
        val hasHoldAction =
            info.actionList.any {
                it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK.id &&
                    it.label ==
                        context.getString(R.string.color_correction_preview_hold_action_description)
            }

        assertThat(hasHoldAction).isEqualTo(expectedExisting)
    }

    private fun layoutView(view: View, width: Int, height: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
    }
}
