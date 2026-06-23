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

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.ImageButton
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.android.settings.widget.DotsPageIndicator
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Tests for [PreviewPagerController]. */
@RunWith(RobolectricTestRunner::class)
class PreviewPagerControllerTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    private lateinit var context: Context

    @Mock private lateinit var viewPager: ViewPager
    @Mock private lateinit var pageIndicator: DotsPageIndicator
    @Mock private lateinit var leftButton: ImageButton
    @Mock private lateinit var rightButton: ImageButton
    @Mock private lateinit var pagerAdapter: PagerAdapter

    @Before
    fun setUp() {
        val activity = Robolectric.setupActivity(FragmentActivity::class.java)
        context = activity

        doReturn(context).`when`(viewPager).context
        doReturn(pagerAdapter).`when`(viewPager).adapter
        doReturn(3).`when`(pagerAdapter).count
    }

    @Test
    fun constructor_bindsPageIndicatorAndSetsClipToOutline() {
        createController()

        verify(viewPager, times(1)).clipToOutline = true
        verify(pageIndicator, times(1)).setViewPager(viewPager)
    }

    @Test
    fun constructor_countGreaterThanOne_showsIndicator() {
        doReturn(3).`when`(pagerAdapter).count

        createController()

        verify(pageIndicator, times(1)).visibility = View.VISIBLE
    }

    @Test
    fun constructor_countIsOne_hidesIndicator() {
        doReturn(1).`when`(pagerAdapter).count

        createController()

        verify(pageIndicator, times(1)).visibility = View.GONE
    }

    @Test
    fun leftButtonClick_decrementsPageInNonRtl() {
        setLocale(Locale.ENGLISH)
        doReturn(1).`when`(viewPager).currentItem

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(leftButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(leftButton)

        verify(viewPager).currentItem = 0
    }

    @Test
    fun rightButtonClick_incrementsPageInNonRtl() {
        setLocale(Locale.ENGLISH)
        doReturn(1).`when`(viewPager).currentItem

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(rightButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(rightButton)

        verify(viewPager).currentItem = 2
    }

    @Test
    fun leftButtonClick_incrementsPageInRtl() {
        setLocale(Locale("ar"))
        doReturn(1).`when`(viewPager).currentItem

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(leftButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(leftButton)

        // In RTL, physical left acts as next (increment)
        verify(viewPager).currentItem = 2
    }

    @Test
    fun rightButtonClick_decrementsPageInRtl() {
        setLocale(Locale("ar"))
        doReturn(1).`when`(viewPager).currentItem

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(rightButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(rightButton)

        // In RTL, physical right acts as prev (decrement)
        verify(viewPager).currentItem = 0
    }

    @Test
    fun pageChangeListener_positionZero_leftDisabledRightEnabled() {
        setLocale(Locale.ENGLISH)
        doReturn(0).`when`(viewPager).currentItem

        createController()

        verify(leftButton).visibility = View.VISIBLE
        verify(rightButton).visibility = View.VISIBLE
        verify(leftButton).isEnabled = false
        verify(rightButton).isEnabled = true
        verify(leftButton).alpha = 0.5f
        verify(rightButton).alpha = 1.0f
    }

    @Test
    fun pageChangeListener_positionLast_leftEnabledRightDisabled() {
        setLocale(Locale.ENGLISH)
        doReturn(2).`when`(viewPager).currentItem

        createController()

        verify(leftButton).visibility = View.VISIBLE
        verify(rightButton).visibility = View.VISIBLE
        verify(leftButton).isEnabled = true
        verify(rightButton).isEnabled = false
        verify(leftButton).alpha = 1.0f
        verify(rightButton).alpha = 0.5f
    }

    @Test
    fun constructor_withStateKey_restoresSavedIndex() {
        val stateKey = "test_state_key"
        val viewModel = PreviewPagerViewModel.get(context)!!
        viewModel.setPageIndex(stateKey, 2)

        createController(stateKey)

        verify(viewPager).currentItem = 2
    }

    @Test
    fun constructor_withStateKey_noSavedIndex_restoresRtlDefault() {
        setLocale(Locale("ar"))
        doReturn(3).`when`(pagerAdapter).count
        val stateKey = "test_state_key"
        val viewModel = PreviewPagerViewModel.get(context)!!
        assertThat(viewModel.getPageIndex(stateKey)).isNull()

        createController(stateKey)

        verify(viewPager).currentItem = 2
        assertThat(viewModel.getPageIndex(stateKey)).isEqualTo(2)
    }

    @Test
    fun constructor_withStateKey_noSavedIndex_restoresLtrDefault() {
        setLocale(Locale.ENGLISH)
        doReturn(3).`when`(pagerAdapter).count
        val stateKey = "test_state_key"
        val viewModel = PreviewPagerViewModel.get(context)!!
        assertThat(viewModel.getPageIndex(stateKey)).isNull()

        createController(stateKey)

        verify(viewPager).currentItem = 0
        assertThat(viewModel.getPageIndex(stateKey)).isEqualTo(0)
    }

    @Test
    fun constructor_noStateKey_appliesRtlDefault() {
        setLocale(Locale("ar"))
        doReturn(3).`when`(pagerAdapter).count
        doReturn(0).`when`(viewPager).currentItem

        createController(stateKey = null)

        verify(viewPager).currentItem = 2
    }

    @Test
    fun pageChangeListener_withStateKey_savesIndexOnPageSelected() {
        val stateKey = "test_state_key"
        val viewModel = PreviewPagerViewModel.get(context)!!
        viewModel.setPageIndex(stateKey, 0)

        createController(stateKey)

        val listenerCaptor = ArgumentCaptor.forClass(ViewPager.OnPageChangeListener::class.java)
        verify(pageIndicator).setOnPageChangeListener(listenerCaptor.capture())

        val pageChangeListener = listenerCaptor.value
        pageChangeListener.onPageSelected(1)

        assertThat(viewModel.getPageIndex(stateKey)).isEqualTo(1)
    }

    private fun setLocale(locale: Locale) {
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }

    @Test
    fun leftButtonClick_atBoundary_doesNotDecrementPage() {
        setLocale(Locale.ENGLISH)
        doReturn(0).`when`(viewPager).currentItem

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(leftButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(leftButton)

        // Should not set currentItem to -1
        verify(viewPager, times(0)).currentItem = -1
    }

    @Test
    fun rightButtonClick_atBoundary_doesNotIncrementPage() {
        setLocale(Locale.ENGLISH)
        doReturn(2).`when`(viewPager).currentItem
        doReturn(3).`when`(pagerAdapter).count

        createController()

        val clickCaptor = ArgumentCaptor.forClass(View.OnClickListener::class.java)
        verify(rightButton).setOnClickListener(clickCaptor.capture())
        clickCaptor.value.onClick(rightButton)

        // Should not set currentItem to 3
        verify(viewPager, times(0)).currentItem = 3
    }

    @Test
    fun bind_withNewStateKey_restoresSavedIndex() {
        val controller = createController(stateKey = null)
        val stateKey = "new_test_state_key"
        val viewModel = PreviewPagerViewModel.get(context)!!
        viewModel.setPageIndex(stateKey, 1)

        controller.bind(stateKey)

        verify(viewPager).currentItem = 1
    }

    private fun createController(stateKey: String? = null): PreviewPagerController {
        return PreviewPagerController(
            viewPager = viewPager,
            pageIndicator = pageIndicator,
            leftButton = leftButton,
            rightButton = rightButton,
            stateKey = stateKey,
        )
    }

    @Test
    fun constructor_withStateKey_nullViewModel_appliesDefaultIndex() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        doReturn(appContext).`when`(viewPager).context

        val stateKey = "test_state_key"

        createController(stateKey)

        verify(viewPager).currentItem = 0
    }
}
