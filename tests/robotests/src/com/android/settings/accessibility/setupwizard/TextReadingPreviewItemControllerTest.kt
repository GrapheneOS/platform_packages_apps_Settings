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

package com.android.settings.accessibility.setupwizard

import android.content.Context
import android.os.Bundle
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.android.settings.EmptySetupWizardActivity
import com.android.settings.accessibility.setupwizard.TextReadingPreviewItemController.Companion.KEY_CURRENT_ITEM
import com.android.settings.accessibility.setupwizard.items.TextReadingPreviewItem
import com.android.settings.accessibility.textreading.data.DisplaySize
import com.android.settings.accessibility.textreading.data.FontSize
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [TextReadingPreviewItemController]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TextReadingPreviewItemControllerTest {

    @get:Rule val activityScenarioRule = ActivityScenarioRule(EmptySetupWizardActivity::class.java)

    private lateinit var context: Context
    private lateinit var previewItem: TextReadingPreviewItem
    private val fontSizeFlow =
        MutableStateFlow(
            FontSize(
                currentIndex = 1,
                values = floatArrayOf(0.85f, 1.0f, 1.15f),
                defaultValue = 1.0f,
            )
        )
    private val displaySizeFlow =
        MutableStateFlow(
            DisplaySize(currentIndex = 1, values = intArrayOf(160, 240, 320), defaultValue = 160)
        )
    private lateinit var controller: TextReadingPreviewItemController
    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setUp() {
        activityScenarioRule.scenario.onActivity { activity ->
            context = activity
            previewItem = TextReadingPreviewItem()
            controller =
                TextReadingPreviewItemController(
                    context = context,
                    item = previewItem,
                    coroutineScope = testScope,
                    displaySizeProvider = { displaySizeFlow },
                    fontSizeProvider = { fontSizeFlow },
                )
        }
    }

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun onDataChanged_updatesPreviewPager() {
        controller.bindData(previewItem)
        // Initial index: (FontSizeIndex 1 * DisplaySizeCount 3) + DisplaySizeIndex 1 = 4
        assertThat(previewItem.lastLayerIndex).isEqualTo(4)

        fontSizeFlow.value =
            FontSize(
                currentIndex = 2,
                values = floatArrayOf(0.85f, 1.0f, 1.15f),
                defaultValue = 1.0f,
            )

        // Expected new index: (FontSizeIndex 2 * DisplaySizeCount 3) + DisplaySizeIndex 1 = 7
        // If this fails, TextReadingPreviewItem.notifyPreviewPagerChanged() likely doesn't
        // update the layer index internally.
        assertThat(previewItem.lastLayerIndex).isEqualTo(7)
    }

    @Test
    fun bindData_emptyData_doesNotInitializeAdapter() {
        fontSizeFlow.value =
            FontSize(currentIndex = 0, values = floatArrayOf(), defaultValue = 1.0f)

        controller.bindData(previewItem)

        assertThat(previewItem.previewAdapter).isNull()
    }

    @Test
    fun onSaveInstanceState_savesCurrentItem() {
        previewItem.currentItem = 2
        val bundle = Bundle()
        controller.onSaveInstanceState(bundle)

        assertThat(bundle.getInt(KEY_CURRENT_ITEM)).isEqualTo(2)
    }

    @Test
    fun onRestoreInstanceState_restoresCurrentItem() {
        val bundle = Bundle()
        bundle.putInt(KEY_CURRENT_ITEM, 2)
        controller.onRestoreInstanceState(bundle)

        controller.bindData(previewItem)

        assertThat(previewItem.currentItem).isEqualTo(2)
    }
}
