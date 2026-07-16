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

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settings.widget.DotsPageIndicator
import kotlin.math.abs

/** Helper class to set up and manage the rich preview ViewPager for Color Correction. */
@SuppressLint("ClickableViewAccessibility")
class ColorCorrectionPreviewHelper(
    private val context: Context,
    private val onPeekingChanged: (Boolean) -> Unit,
) {

    fun setup(headerView: View): PreviewPagerController? {
        val viewPager = headerView.findViewById<ViewPager>(R.id.preview_pager)
        val pageIndicator = headerView.findViewById<DotsPageIndicator>(R.id.page_indicator)
        val leftButton = headerView.findViewById<ImageButton>(R.id.preview_left_button)
        val rightButton = headerView.findViewById<ImageButton>(R.id.preview_right_button)

        if (
            viewPager != null && pageIndicator != null && leftButton != null && rightButton != null
        ) {
            val peekDetector =
                PeekGestureDetector(
                    context = context,
                    onPeekStart = { onPeekingChanged(true) },
                    onPeekEnd = { onPeekingChanged(false) },
                )
            viewPager.setOnTouchListener(peekDetector)

            viewPager.setBackgroundResource(R.drawable.accessibility_color_correction_preview)
            viewPager.clipToOutline = true
            viewPager.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            viewPager.adapter = PreviewAdapter(context, peekDetector)

            viewPager.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}

                    override fun onViewDetachedFromWindow(v: View) {
                        onPeekingChanged(false)
                        peekDetector.reset()
                    }
                }
            )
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

    private class PreviewAdapter(
        private val context: Context,
        private val peekDetector: View.OnTouchListener,
    ) : PagerAdapter() {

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
            page.contentDescription = getPageTitle(position)
            page.setOnTouchListener(peekDetector)
            container.addView(page)
            return page
        }

        override fun destroyItem(container: ViewGroup, position: Int, `object`: Any) {
            val page = `object` as View
            page.setOnTouchListener(null)
            container.removeView(page)
        }

        override fun getCount(): Int = PreviewPage.count

        override fun isViewFromObject(view: View, `object`: Any): Boolean = view === `object`

        override fun getPageTitle(position: Int): CharSequence =
            when (PreviewPage.fromPosition(position)) {
                PreviewPage.ARCH -> context.getString(R.string.color_correction_preview_photo_title)
                PreviewPage.MAP -> context.getString(R.string.color_correction_preview_map_title)
                PreviewPage.EMAIL ->
                    context.getString(R.string.color_correction_preview_email_title)
            }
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

/** A custom touch listener that detects a custom long press (press-and-hold) gesture. */
@SuppressLint("ClickableViewAccessibility")
private class PeekGestureDetector(
    context: Context,
    private val onPeekStart: () -> Unit,
    private val onPeekEnd: () -> Unit,
) : View.OnTouchListener {
    private val handler = Handler(Looper.getMainLooper())
    private var runnable: Runnable? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var originallyTriggered = false

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                originallyTriggered = false

                runnable?.let { handler.removeCallbacks(it) }
                val peekRunnable = Runnable {
                    originallyTriggered = true
                    onPeekStart()
                }
                runnable = peekRunnable
                handler.postDelayed(peekRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaX = abs(event.x - downX)
                val deltaY = abs(event.y - downY)
                if (deltaX > touchSlop || deltaY > touchSlop) {
                    cancel()
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                cancel()
                if (originallyTriggered) {
                    onPeekEnd()
                    originallyTriggered = false
                }
            }
        }

        // return false so users can still do swipes
        return false
    }

    private fun cancel() {
        runnable?.let {
            handler.removeCallbacks(it)
            runnable = null
        }
    }

    fun reset() {
        cancel()
        originallyTriggered = false
    }
}
