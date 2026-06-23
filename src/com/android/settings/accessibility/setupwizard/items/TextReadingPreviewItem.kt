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
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel
import com.android.settings.display.PreviewPagerAdapter
import com.android.settings.widget.DotsPageIndicator
import com.google.android.setupdesign.items.AbstractItem
import java.lang.ref.WeakReference

/** A custom item acting as a preview for text reading settings within a Setup Wizard page. */
class TextReadingPreviewItem : AbstractItem {
    private var isItemEnabled = true
    private var controllerRef: WeakReference<PreviewPagerController>? = null
    private var contextRef: WeakReference<Context>? = null

    private val currentItem: Int
        get() =
            controllerRef?.get()?.viewPager?.currentItem
                ?: contextRef?.get()?.let { ctx ->
                    PreviewPagerViewModel.get(ctx)?.getPageIndex(javaClass.simpleName)
                }
                ?: 0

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
        contextRef = WeakReference(view.context)

        /**
         * We explicitly set isClickable to false that prevents the theme from triggering accidental
         * visual feedback, such as ripple effects or highlights, which can occur even if no
         * ClickListener is attached.
         */
        view.isClickable = false

        val viewPager = view.findViewById<ViewPager>(R.id.preview_pager)
        val pageIndicator = view.findViewById<DotsPageIndicator>(R.id.page_indicator)
        val leftButton = view.findViewById<ImageButton>(R.id.preview_left_button)
        val rightButton = view.findViewById<ImageButton>(R.id.preview_right_button)

        updateAdapterIfNeeded(viewPager)

        if (viewPager.adapter != null) {
            var controller = controllerRef?.get()
            if (controller == null || controller.viewPager != viewPager) {
                controller?.destroy()
                controller =
                    PreviewPagerController(
                        viewPager = viewPager,
                        pageIndicator = pageIndicator,
                        leftButton = leftButton,
                        rightButton = rightButton,
                        stateKey = javaClass.simpleName,
                    )
                controllerRef = WeakReference(controller)
            } else {
                controller.update()
            }
        }
    }

    private fun updateAdapterIfNeeded(viewPager: ViewPager) {
        if (viewPager.adapter == previewAdapter) return

        viewPager.adapter = previewAdapter
        if (previewAdapter == null) {
            contextRef?.get()?.let { ctx ->
                PreviewPagerViewModel.get(ctx)?.setPageIndex(javaClass.simpleName, 0)
            }
        }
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
}
