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

package com.android.settings.binarytransparency

import android.content.Context
import android.text.Spanned
import android.text.style.TtsSpan
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccessibilityUtilsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun getAccessibleImeiSummary_singleImei_hasCorrectSpans() {
        val imei = "123456789012345"
        val result = AccessibilityUtils.getAccessibleImeiSummary(context, imei)

        assertThat(result.toString()).isEqualTo(imei)
        assertThat(result).isInstanceOf(Spanned::class.java)

        val spanned = result as Spanned
        val spans = spanned.getSpans(0, spanned.length, TtsSpan::class.java)
        assertThat(spans).hasLength(1)

        val ttsSpan = spans[0]
        assertThat(spanned.getSpanStart(ttsSpan)).isEqualTo(0)
        assertThat(spanned.getSpanEnd(ttsSpan)).isEqualTo(imei.length)
        assertThat(ttsSpan.type).isEqualTo(TtsSpan.TYPE_DIGITS)
    }

    @Test
    fun getAccessibleImeiSummary_dualImei_hasCorrectSpans() {
        val imei1 = "123456789012345"
        val imei2 = "987654321098765"
        val input = "$imei1\n$imei2"
        val result = AccessibilityUtils.getAccessibleImeiSummary(context, input)

        assertThat(result.toString()).isEqualTo(input)
        assertThat(result).isInstanceOf(Spanned::class.java)

        val spanned = result as Spanned
        val spans = spanned.getSpans(0, spanned.length, TtsSpan::class.java)
        // There should be 3 spans: digits for imei1, text for and_conjunction, digits for imei2.
        assertThat(spans).hasLength(3)

        // Find and verify the digits spans and text span
        val firstImeiSpan = spans.first { spanned.getSpanStart(it) == 0 }
        assertThat(spanned.getSpanEnd(firstImeiSpan)).isEqualTo(imei1.length)
        assertThat(firstImeiSpan.type).isEqualTo(TtsSpan.TYPE_DIGITS)

        val newlineSpan = spans.first { spanned.getSpanStart(it) == imei1.length }
        assertThat(spanned.getSpanEnd(newlineSpan)).isEqualTo(imei1.length + 1)
        assertThat(newlineSpan.type).isEqualTo(TtsSpan.TYPE_TEXT)

        val secondImeiSpan = spans.first { spanned.getSpanStart(it) == imei1.length + 1 }
        assertThat(spanned.getSpanEnd(secondImeiSpan)).isEqualTo(spanned.length)
        assertThat(secondImeiSpan.type).isEqualTo(TtsSpan.TYPE_DIGITS)
    }
}
