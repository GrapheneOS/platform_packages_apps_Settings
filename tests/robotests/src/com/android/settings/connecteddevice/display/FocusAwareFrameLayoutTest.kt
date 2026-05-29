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
package com.android.settings.connecteddevice.display

import android.app.Activity
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class FocusAwareFrameLayoutTest {

    private lateinit var activity: Activity
    private lateinit var layout: FocusAwareFrameLayout
    private lateinit var child1: View
    private lateinit var child2: View
    private lateinit var externalView: View

    @Mock private lateinit var nextFocusFinder: FocusAwareFrameLayout.NextFocusFinder

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        externalView = View(activity).apply { isFocusable = true }

        layout = FocusAwareFrameLayout(activity)
        layout.setNextFocusFinder(nextFocusFinder)

        child1 = View(activity).apply { isFocusable = true }
        child2 = View(activity).apply { isFocusable = true }

        layout.addView(child1)
        layout.addView(child2)

        activity.setContentView(layout)
    }

    @Test
    fun isMovingForward_checkDirections() {
        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_FORWARD)).isTrue()
        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_RIGHT)).isTrue()
        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_DOWN)).isTrue()

        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_BACKWARD)).isFalse()
        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_LEFT)).isFalse()
        assertThat(FocusAwareFrameLayout.isMovingForward(View.FOCUS_UP)).isFalse()
    }

    @Test
    fun isMovingBackward_checkDirections() {
        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_BACKWARD)).isTrue()
        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_LEFT)).isTrue()
        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_UP)).isTrue()

        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_FORWARD)).isFalse()
        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_RIGHT)).isFalse()
        assertThat(FocusAwareFrameLayout.isMovingBackward(View.FOCUS_DOWN)).isFalse()
    }

    @Test
    fun focusSearch_internal_doesNotUseFinder() {
        // Since we are using standard FrameLayout behavior for internal search now,
        // we just verify it doesn't trigger the finder if it stays within bounds.

        layout.focusSearch(child1, View.FOCUS_FORWARD)
        verify(nextFocusFinder, never()).findNextFocus(any(), anyInt())
    }

    @Test
    fun focusSearch_boundaryForward_usesFinder() {
        // Moving forward from the last child (child2) is a boundary exit.
        `when`(nextFocusFinder.findNextFocus(child2, View.FOCUS_FORWARD)).thenReturn(externalView)

        val result = layout.focusSearch(child2, View.FOCUS_FORWARD)

        verify(nextFocusFinder).findNextFocus(child2, View.FOCUS_FORWARD)
        assertThat(result).isEqualTo(externalView)
    }

    @Test
    fun focusSearch_boundaryBackward_usesFinder() {
        // Moving backward from the first child (child1) is a boundary exit.
        `when`(nextFocusFinder.findNextFocus(child1, View.FOCUS_BACKWARD)).thenReturn(externalView)

        val result = layout.focusSearch(child1, View.FOCUS_BACKWARD)

        verify(nextFocusFinder).findNextFocus(child1, View.FOCUS_BACKWARD)
        assertThat(result).isEqualTo(externalView)
    }
}
