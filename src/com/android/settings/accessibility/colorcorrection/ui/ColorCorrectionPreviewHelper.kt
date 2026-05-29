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
import android.text.Html
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settings.widget.DotsPageIndicator

/** Helper class to set up and manage the rich preview ViewPager for Color Correction. */
class ColorCorrectionPreviewHelper(private val context: Context) {

    fun setup(headerView: View): PreviewPagerController? {
        val viewPager = headerView.findViewById<ViewPager>(R.id.preview_pager)
        val pageIndicator = headerView.findViewById<DotsPageIndicator>(R.id.page_indicator)
        val leftButton = headerView.findViewById<ImageButton>(R.id.preview_left_button)
        val rightButton = headerView.findViewById<ImageButton>(R.id.preview_right_button)

        if (
            viewPager != null && pageIndicator != null && leftButton != null && rightButton != null
        ) {
            viewPager.setBackgroundResource(R.drawable.accessibility_color_correction_preview)
            viewPager.clipToOutline = true
            viewPager.adapter = PreviewAdapter()

            return PreviewPagerController(
                viewPager = viewPager,
                pageIndicator = pageIndicator,
                leftButton = leftButton,
                rightButton = rightButton,
                stateKey = "ColorCorrectionPreview",
            )
        }
        return null
    }

    private enum class PreviewPage {
        ARCH,
        MAP,
        EMAIL;

        companion object {
            private val VALS = entries.toTypedArray()

            fun fromPosition(position: Int): PreviewPage = VALS[position]

            val count: Int = VALS.size
        }
    }

    private class PreviewAdapter : PagerAdapter() {

        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            val page =
                when (PreviewPage.fromPosition(position)) {
                    PreviewPage.ARCH ->
                        LayoutInflater.from(container.context)
                            .inflate(R.layout.color_mode_view1, container, false)
                    PreviewPage.MAP ->
                        LayoutInflater.from(container.context)
                            .inflate(R.layout.color_correction_preview_map, container, false)
                    PreviewPage.EMAIL ->
                        LayoutInflater.from(container.context)
                            .inflate(R.layout.color_correction_preview_email, container, false)
                            .apply {
                                val textView = findViewById<TextView>(R.id.preview_text_with_links)
                                textView.text =
                                    Html.fromHtml(
                                        container.context.getString(
                                            R.string.color_correction_preview_email_body
                                        ),
                                        Html.FROM_HTML_MODE_COMPACT,
                                    )
                            }
                }
            container.addView(page)
            return page
        }

        override fun destroyItem(container: ViewGroup, position: Int, `object`: Any) {
            val page = `object` as View
            container.removeView(page)
        }

        override fun getCount(): Int = PreviewPage.count

        override fun isViewFromObject(view: View, `object`: Any): Boolean = view === `object`
    }

    companion object {
        /**
         * Returns true if the screen is tall enough to show the preview as a sticky header.
         *
         * Does not check feature flags.
         */
        @JvmStatic
        fun shouldUseStickyHeader(context: Context): Boolean {
            try {
                val metrics = context.resources.displayMetrics
                val inflater = LayoutInflater.from(context)
                val view = inflater.inflate(R.layout.color_correction_preview, null)

                val widthSpec =
                    View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.AT_MOST)
                val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                view.measure(widthSpec, heightSpec)

                val measuredHeight = view.measuredHeight
                // Ensures the sticky header occupies less than half the screen height, leaving
                // ample space for settings content below.
                return metrics.heightPixels >= measuredHeight * 2
            } catch (_: Exception) {
                // Do not use sticky header if failing to calculate the height
                return false
            }
        }
    }
}
