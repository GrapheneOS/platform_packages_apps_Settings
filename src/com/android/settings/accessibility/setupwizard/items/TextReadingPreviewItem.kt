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
import android.widget.ImageButton
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.display.PreviewPagerAdapter
import com.android.settings.widget.DotsPageIndicator
import com.google.android.setupdesign.items.AbstractItem

/** A custom item acting as a preview for text reading settings within a Setup Wizard page. */
class TextReadingPreviewItem : AbstractItem {
    private var isItemEnabled = true

    var currentItem = 0

    var lastLayerIndex = 0

    var previewAdapter: PreviewPagerAdapter? = null
        set(value) {
            if (field != value) {
                field = value
                notifyItemChanged()
            }
        }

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

        val viewPager =
            view.findViewById<ViewPager>(R.id.preview_pager).apply {
                clearOnPageChangeListeners()
                addOnPageChangeListener(createPageChangeListener(view, this))
            }

        val pageIndicator = view.findViewById<DotsPageIndicator>(R.id.page_indicator)
        updateAdapterIfNeeded(viewPager, pageIndicator)
        updatePagerAndIndicator(viewPager, pageIndicator)

        setupNavigationButtons(view, viewPager)
    }

    private fun updateAdapterIfNeeded(viewPager: ViewPager, indicator: DotsPageIndicator) {
        if (viewPager.adapter == previewAdapter) return

        viewPager.adapter = previewAdapter
        if (previewAdapter != null) {
            indicator.setViewPager(viewPager)
        } else {
            currentItem = 0
        }
    }

    private fun updatePagerAndIndicator(viewPager: ViewPager, indicator: DotsPageIndicator) {
        val adapter = viewPager.adapter ?: return
        if (viewPager.currentItem != currentItem) {
            viewPager.setCurrentItem(currentItem, false)
        }
        indicator.visibility = if (adapter.count > 1) View.VISIBLE else View.GONE
    }

    private fun createPageChangeListener(view: View, viewPager: ViewPager) =
        object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                currentItem = position
                updateNavigationButtons(view, viewPager)
            }
        }

    private fun updateNavigationButtons(view: View, viewPager: ViewPager) {
        val isRtl = view.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val (prevId, nextId) = getNavigationButtonIds(isRtl)

        val adapter = viewPager.adapter ?: return
        val count = adapter.count
        view.findViewById<View>(prevId)?.isEnabled = currentItem > 0
        view.findViewById<View>(nextId)?.isEnabled = currentItem < count - 1
    }

    private fun setupNavigationButtons(view: View, viewPager: ViewPager) {
        val isRtl = view.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val (prevId, nextId) = getNavigationButtonIds(isRtl)

        view.findViewById<ImageButton>(prevId)?.apply {
            setOnClickListener { viewPager.currentItem = currentItem - 1 }
            contentDescription = context.getString(R.string.preview_pager_previous_button)
        }

        view.findViewById<ImageButton>(nextId)?.apply {
            setOnClickListener { viewPager.currentItem = currentItem + 1 }
            contentDescription = context.getString(R.string.preview_pager_next_button)
        }

        updateNavigationButtons(view, viewPager)
    }

    fun notifyPreviewPagerChanged(pagerIndex: Int) {
        val adapter = previewAdapter ?: return
        if (pagerIndex != lastLayerIndex) {
            adapter.setPreviewLayer(pagerIndex, lastLayerIndex, currentItem, false)
        }
        lastLayerIndex = pagerIndex
    }

    override fun isEnabled(): Boolean = isItemEnabled

    /**
     * Set as a GroupDivider to suppress default list backgrounds and ensure the preceding item is
     * styled correctly as the last element in its group.
     */
    override fun isGroupDivider(): Boolean = true

    companion object {
        fun getNavigationButtonIds(isRtl: Boolean): Pair<Int, Int> {
            return if (isRtl) {
                R.id.preview_right_button to R.id.preview_left_button
            } else {
                R.id.preview_left_button to R.id.preview_right_button
            }
        }
    }
}
