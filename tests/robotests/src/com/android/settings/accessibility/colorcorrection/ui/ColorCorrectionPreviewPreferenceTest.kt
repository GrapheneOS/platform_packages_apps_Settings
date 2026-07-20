/*
 * Copyright (C) 2025 The Android Open Source Project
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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager.widget.ViewPager
import com.android.graphics.surfaceflinger.flags.Flags as SurfaceFlingerFlags
import com.android.settings.R
import com.android.settings.accessibility.PaletteListPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class ColorCorrectionPreviewPreferenceTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val preference = ColorCorrectionPreviewPreference()

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun createWidget_flagOff_isPaletteListPreference() {
        val widget = preference.createWidget(appContext)

        assertThat(widget).isInstanceOf(PaletteListPreference::class.java)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun createWidget_flagOn_isViewPagerPreviewPreference() {
        val widget = preference.createWidget(appContext)

        assertThat(widget).isInstanceOf(ViewPagerPreviewPreference::class.java)
    }

    @Test
    fun bindWidget_widgetIsNotSelectable() {
        val widget = preference.createWidget(appContext)

        assertThat(widget.isSelectable).isFalse()
    }

    @Test
    fun isIndexable_returnFalse() {
        assertThat(preference.indexable).isFalse()
    }

    @Test
    fun getKey_returnsCorrectValue() {
        assertThat(preference.key).isEqualTo(ColorCorrectionPreviewPreference.KEY)
    }

    @Test
    fun onBindViewHolder_setsUpViewPager() {
        val viewPagerPreference = ViewPagerPreviewPreference(appContext)
        val inflater = LayoutInflater.from(appContext)
        val view = inflater.inflate(R.layout.color_correction_preview, null)
        val holder = PreferenceViewHolder.createInstanceForTests(view)

        viewPagerPreference.onBindViewHolder(holder)

        val viewPager = view.findViewById<ViewPager>(R.id.preview_pager)
        assertThat(viewPager).isNotNull()
        assertThat(viewPager.adapter).isNotNull()
    }

    @Test
    fun onBindViewHolder_setsUpViewPager_triggerPeek_notifiesCallback() {
        val viewPagerPreference = ViewPagerPreviewPreference(appContext)
        var peekingResult: Boolean? = null
        viewPagerPreference.onPeekingChanged = { peeking ->
            peekingResult = peeking
            peeking
        }

        val inflater = LayoutInflater.from(appContext)
        val view = inflater.inflate(R.layout.color_correction_preview, null)
        val holder = PreferenceViewHolder.createInstanceForTests(view)

        viewPagerPreference.onBindViewHolder(holder)

        val viewPager = view.findViewById<ViewPager>(R.id.preview_pager)
        val centerX = 100f
        val centerY = 100f

        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()

        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        assertThat(peekingResult).isTrue()

        val upTime = downTime + ViewConfiguration.getLongPressTimeout()
        val upEvent =
            MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, centerX, centerY, 0)
        viewPager.dispatchTouchEvent(upEvent)
        upEvent.recycle()
        ShadowLooper.idleMainLooper()

        assertThat(peekingResult).isFalse()
    }
}
