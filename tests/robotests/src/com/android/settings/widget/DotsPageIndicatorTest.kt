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

package com.android.settings.widget

import android.app.Activity
import android.content.Context
import android.database.DataSetObserver
import android.widget.FrameLayout
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DotsPageIndicatorTest {

    private lateinit var activity: Activity
    private lateinit var parent: FrameLayout
    private lateinit var context: Context
    private lateinit var indicator: DotsPageIndicator

    private val viewPager = mock<ViewPager>()
    private val pagerAdapter = mock<PagerAdapter>()

    @Before
    fun setUp() {
        activity = Robolectric.setupActivity(Activity::class.java)
        context = activity
        parent = FrameLayout(activity)
        activity.setContentView(parent)
        indicator = DotsPageIndicator(activity)
        parent.addView(indicator)
    }

    @Test
    fun setViewPager_withAdapter_registersObserver() {
        viewPager.stub { on { adapter } doReturn pagerAdapter }
        pagerAdapter.stub { on { count } doReturn 3 }

        indicator.setViewPager(viewPager)

        verify(pagerAdapter).registerDataSetObserver(any<DataSetObserver>())
        assertThat(indicator.pageCount).isEqualTo(3)
    }

    @Test
    fun setViewPager_nullViewPager_unregistersOldObserverAndResetsCount() {
        viewPager.stub { on { adapter } doReturn pagerAdapter }
        pagerAdapter.stub { on { count } doReturn 3 }

        indicator.setViewPager(viewPager)
        assertThat(indicator.pageCount).isEqualTo(3)

        val captor = argumentCaptor<DataSetObserver>()
        verify(pagerAdapter).registerDataSetObserver(captor.capture())
        val registeredObserver = captor.firstValue

        // Detach by passing null
        indicator.setViewPager(null)

        verify(pagerAdapter).unregisterDataSetObserver(registeredObserver)
        assertThat(indicator.pageCount).isEqualTo(0)
    }

    @Test
    fun setViewPager_newViewPager_unregistersOldObserver() {
        val adapter1 = mock<PagerAdapter> { on { count } doReturn 3 }
        val viewPager1 = mock<ViewPager> { on { adapter } doReturn adapter1 }

        indicator.setViewPager(viewPager1)
        assertThat(indicator.pageCount).isEqualTo(3)

        val captor = argumentCaptor<DataSetObserver>()
        verify(adapter1).registerDataSetObserver(captor.capture())
        val observer1 = captor.firstValue

        // Set new ViewPager
        val adapter2 = mock<PagerAdapter> { on { count } doReturn 5 }
        val viewPager2 = mock<ViewPager> { on { adapter } doReturn adapter2 }

        indicator.setViewPager(viewPager2)

        // Verify unregisters from old
        verify(adapter1).unregisterDataSetObserver(observer1)
        // Verify registers on new
        verify(adapter2).registerDataSetObserver(any<DataSetObserver>())
        assertThat(indicator.pageCount).isEqualTo(5)
    }

    @Test
    fun setViewPager_nullAdapter_resetsPageCountToZero() {
        val viewPager = mock<ViewPager> { on { adapter } doReturn null }

        indicator.setViewPager(viewPager)
        assertThat(indicator.pageCount).isEqualTo(0)

        // If we set a non-null adapter first, then set null adapter:
        val adapter1 = mock<PagerAdapter> { on { count } doReturn 3 }
        val viewPager1 = mock<ViewPager> { on { adapter } doReturn adapter1 }

        indicator.setViewPager(viewPager1)
        assertThat(indicator.pageCount).isEqualTo(3)

        val captor = argumentCaptor<DataSetObserver>()
        verify(adapter1).registerDataSetObserver(captor.capture())
        val observer1 = captor.firstValue

        // Now set null adapter viewPager
        val viewPager2 = mock<ViewPager> { on { adapter } doReturn null }

        indicator.setViewPager(viewPager2)
        assertThat(indicator.pageCount).isEqualTo(0)
        verify(adapter1).unregisterDataSetObserver(observer1)
    }

    @Test
    fun adapterReplacement_unregistersOldAndRegistersNew() {
        val adapter1 = mock<PagerAdapter> { on { count } doReturn 3 }
        val adapter2 = mock<PagerAdapter> { on { count } doReturn 5 }
        val viewPager = mock<ViewPager> { on { adapter } doReturn adapter1 }

        val listenerCaptor = argumentCaptor<ViewPager.OnAdapterChangeListener>()

        indicator.setViewPager(viewPager)

        verify(viewPager).addOnAdapterChangeListener(listenerCaptor.capture())
        val listener = listenerCaptor.firstValue

        val observerCaptor = argumentCaptor<DataSetObserver>()
        verify(adapter1).registerDataSetObserver(observerCaptor.capture())
        val observer1 = observerCaptor.firstValue

        // Simulate adapter change
        viewPager.stub { on { adapter } doReturn adapter2 }
        listener.onAdapterChanged(viewPager, adapter1, adapter2)

        verify(adapter1).unregisterDataSetObserver(observer1)
        verify(adapter2).registerDataSetObserver(any<DataSetObserver>())
        assertThat(indicator.pageCount).isEqualTo(5)
    }

    @Test
    fun onDetachedFromWindow_unregistersObserver() {
        viewPager.stub { on { adapter } doReturn pagerAdapter }
        pagerAdapter.stub { on { count } doReturn 3 }

        indicator.setViewPager(viewPager)

        val captor = argumentCaptor<DataSetObserver>()
        verify(pagerAdapter).registerDataSetObserver(captor.capture())
        val observer = captor.firstValue

        parent.removeView(indicator)

        verify(pagerAdapter).unregisterDataSetObserver(observer)
        verify(viewPager).setOnPageChangeListener(null)
        verify(viewPager).removeOnAdapterChangeListener(any<ViewPager.OnAdapterChangeListener>())
    }

    @Test
    fun onAttachedToWindow_reRegistersObserver() {
        viewPager.stub { on { adapter } doReturn pagerAdapter }
        pagerAdapter.stub { on { count } doReturn 3 }

        indicator.setViewPager(viewPager)

        val captor = argumentCaptor<DataSetObserver>()
        verify(pagerAdapter).registerDataSetObserver(captor.capture())
        val observer = captor.firstValue

        parent.removeView(indicator)
        verify(pagerAdapter).unregisterDataSetObserver(observer)

        parent.addView(indicator)

        verify(pagerAdapter, times(2)).registerDataSetObserver(any<DataSetObserver>())
        verify(viewPager, times(2)).setOnPageChangeListener(indicator)
        verify(viewPager, times(2))
            .addOnAdapterChangeListener(any<ViewPager.OnAdapterChangeListener>())
    }

    @Test
    fun setViewPager_beforeAttached_doesNotRegisterObserverButSetsPageCount() {
        val unattachedIndicator = DotsPageIndicator(context)
        viewPager.stub { on { adapter } doReturn pagerAdapter }
        pagerAdapter.stub { on { count } doReturn 3 }

        unattachedIndicator.setViewPager(viewPager)

        // Verify observer is NOT registered yet
        verify(pagerAdapter, times(0)).registerDataSetObserver(any<DataSetObserver>())
        assertThat(unattachedIndicator.pageCount).isEqualTo(3)

        // Now attach it
        parent.addView(unattachedIndicator)

        // Verify observer IS registered now
        verify(pagerAdapter).registerDataSetObserver(any<DataSetObserver>())
        verify(viewPager).setOnPageChangeListener(unattachedIndicator)
        verify(viewPager).addOnAdapterChangeListener(any<ViewPager.OnAdapterChangeListener>())
    }
}
