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

package com.android.settings.accessibility.shared.utils

import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.widget.DotsPageIndicator

/**
 * A shared controller that manages the connection and navigation logic between a ViewPager, a
 * DotsPageIndicator, and left/right navigation buttons. Automatically handles RTL layout directions
 * and supports either disabling or hiding the buttons at page boundaries.
 */
class PreviewPagerController(
    val viewPager: ViewPager,
    private val pageIndicator: DotsPageIndicator,
    leftButton: ImageButton,
    rightButton: ImageButton,
    private var stateKey: String? = null,
) {
    private val isRtl =
        viewPager.context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    private val prevButton = if (isRtl) rightButton else leftButton
    private val nextButton = if (isRtl) leftButton else rightButton

    private val pageChangeListener =
        object : ViewPager.OnPageChangeListener {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int,
            ) {}

            override fun onPageSelected(position: Int) {
                val currentCount = viewPager.adapter?.count ?: 0
                updatePagerButtons(position, currentCount, prevButton, nextButton)
                val key = stateKey
                if (key != null) {
                    PreviewPagerViewModel.get(viewPager.context)?.setPageIndex(key, position)
                }
            }

            override fun onPageScrollStateChanged(state: Int) {}
        }

    init {
        viewPager.clipToOutline = true
        pageIndicator.setViewPager(viewPager)

        if (shouldShowFocusRingsInSuw(viewPager.context)) {
            viewPager.isFocusable = false
            viewPager.isFocusableInTouchMode = false
            viewPager.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }

        prevButton.setOnClickListener {
            if (viewPager.currentItem > 0) {
                viewPager.currentItem -= 1
            }
        }
        prevButton.contentDescription =
            viewPager.context.getString(R.string.preview_pager_previous_button)
        nextButton.setOnClickListener {
            val count = viewPager.adapter?.count ?: 0
            if (viewPager.currentItem < count - 1) {
                viewPager.currentItem += 1
            }
        }
        nextButton.contentDescription =
            viewPager.context.getString(R.string.preview_pager_next_button)

        pageIndicator.setOnPageChangeListener(pageChangeListener)

        bind(stateKey)

        update()
    }

    fun bind(stateKey: String?) {
        this.stateKey = stateKey
        val key = stateKey
        if (key != null) {
            val viewModel = PreviewPagerViewModel.get(viewPager.context)
            if (viewModel != null) {
                val savedIndex = viewModel.getPageIndex(key)
                if (savedIndex != null) {
                    viewPager.currentItem = savedIndex
                } else {
                    setDefaultIndex(key, viewModel)
                }
            } else {
                setDefaultIndex(key)
            }
        } else if (isRtl && viewPager.currentItem == 0) {
            val count = viewPager.adapter?.count ?: 0
            if (count > 0) {
                viewPager.currentItem = count - 1
            }
        }
    }

    private fun setDefaultIndex(key: String, viewModel: PreviewPagerViewModel? = null) {
        val count = viewPager.adapter?.count ?: 0
        val defaultIndex = if (isRtl && count > 0) count - 1 else 0
        viewPager.currentItem = defaultIndex
        viewModel?.setPageIndex(key, defaultIndex)
    }

    fun update() {
        val count = viewPager.adapter?.count ?: 0
        pageIndicator.visibility = if (count > 1) View.VISIBLE else View.GONE
        updatePagerButtons(viewPager.currentItem, count, prevButton, nextButton)
    }

    fun destroy() {
        pageIndicator.setOnPageChangeListener(null)
        pageIndicator.setViewPager(null)
        prevButton.setOnClickListener(null)
        nextButton.setOnClickListener(null)
    }

    private fun updatePagerButtons(
        position: Int,
        count: Int,
        prevButton: ImageButton,
        nextButton: ImageButton,
    ) {
        updateButton(prevButton, position > 0)
        updateButton(nextButton, position < count - 1)
    }

    private fun updateButton(button: ImageButton, enabled: Boolean) {
        button.visibility = View.VISIBLE
        button.isEnabled = enabled
        button.alpha = if (enabled) 1.0f else 0.5f
    }
}
