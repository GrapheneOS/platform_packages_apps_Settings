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

package com.android.settings.wifi.calling

import android.content.res.Resources
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
@UiThreadTest
class WifiCallingSettingsForSubTest {

    private val EXPLANATION_2 = "explanation_2"

    private val mockResources = mock<Resources>()
    private lateinit var fragment: WifiCallingSettingsForSub

    @Before
    fun setUp() {
        fragment = WifiCallingSettingsForSub()
    }

    @Test
    fun getDescription_initialSdk32_shouldGetExplanation2() {
        mockResources.stub { on { getString(anyInt()) } doReturn EXPLANATION_2 }

        fragment.getDescription(mockResources, 32)

        // Should get explanation 2
        verify(mockResources).getString(anyInt())
        // Get description with explanation 2
        verify(mockResources).getString(anyInt(), eq(EXPLANATION_2))
    }

    @Test
    fun getDescription_initialSdk33_shouldNotGetExplanation2() {
        mockResources.stub { on { getString(anyInt()) } doReturn EXPLANATION_2 }

        fragment.getDescription(mockResources, 33)

        // Should not get explanation 2
        verify(mockResources, never()).getString(anyInt())
        // Get description without explanation 2
        verify(mockResources).getString(anyInt(), eq(""))
    }
}
