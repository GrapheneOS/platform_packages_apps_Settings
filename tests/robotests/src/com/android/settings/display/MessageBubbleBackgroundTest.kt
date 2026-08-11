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

package com.android.settings.display

import android.content.Context
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageBubbleBackgroundTest {

    private lateinit var context: Context
    private lateinit var messageBubbleBackground: MessageBubbleBackground
    private var snapWidthPixels: Int = 0

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        // This attribute set will just be null for testing since it just calls super.
        messageBubbleBackground = MessageBubbleBackground(context, /* attrs= */ null)

        snapWidthPixels =
            context.resources.getDimensionPixelSize(R.dimen.conversation_bubble_width_snap)
    }

    @Test
    fun onMeasure_roundsUpWidthToNextSnap() {
        // Given an expected width smaller than snap width but greater than 0
        val initialWidth = snapWidthPixels / 2
        val maxWidth = snapWidthPixels * 2
        val height = 100

        // Construct measure specs
        val widthMeasureSpec = MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.AT_MOST)
        val heightMeasureSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)

        // Let's set a fake measured width in the bubble to force it to use initialWidth
        messageBubbleBackground.minimumWidth = initialWidth

        // When we call onMeasure
        messageBubbleBackground.measure(widthMeasureSpec, heightMeasureSpec)

        // Then width should be snapped to snapWidthPixels since initialWidth < snap
        assertThat(messageBubbleBackground.measuredWidth).isEqualTo(snapWidthPixels)
    }
}
