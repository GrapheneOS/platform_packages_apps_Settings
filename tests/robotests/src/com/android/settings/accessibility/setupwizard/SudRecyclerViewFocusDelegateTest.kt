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

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.android.settings.EmptySetupWizardActivity
import com.android.settings.accessibility.setupwizard.SudRecyclerViewFocusDelegate.Companion.EXTRA_FOCUSED_ITEM_KEY
import com.android.settings.accessibility.setupwizard.SudRecyclerViewFocusDelegate.Companion.EXTRA_FOCUSED_VIEW_ID
import com.google.android.setupdesign.R as SetupR
import com.google.android.setupdesign.items.Item
import com.google.android.setupdesign.items.ItemGroup
import com.google.android.setupdesign.items.RecyclerItemAdapter
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** Tests for [SudRecyclerViewFocusDelegate]. */
@RunWith(RobolectricTestRunner::class)
class SudRecyclerViewFocusDelegateTest {

    @get:Rule val activityScenarioRule = ActivityScenarioRule(EmptySetupWizardActivity::class.java)

    private lateinit var recyclerView: RecyclerView
    private lateinit var delegate: SudRecyclerViewFocusDelegate
    private val testItem =
        Item().apply {
            id = 101
            title = "Item 1"
        }

    @Before
    fun setUp() {
        activityScenarioRule.scenario.onActivity { activity ->
            activity.setTheme(SetupR.style.SudThemeGlifV4_DayNight)

            recyclerView =
                RecyclerView(activity).apply {
                    layoutManager = LinearLayoutManager(activity)
                    adapter = RecyclerItemAdapter(ItemGroup().apply { addChild(testItem) })
                    activity.setContentView(this)
                }

            delegate = SudRecyclerViewFocusDelegate(recyclerView)

            // Force layout so children are accessible
            recyclerView.measure(0, 0)
            recyclerView.layout(0, 0, 1000, 1000)
            ShadowLooper.idleMainLooper()
        }
    }

    @Test
    fun onSaveInstanceState_withActiveFocus_savesCorrectMetadata() {
        activityScenarioRule.scenario.onActivity {
            val firstChild = recyclerView.getChildAt(0)
            firstChild.requestFocus()

            val outState = Bundle()
            delegate.onSaveInstanceState(outState)

            assertThat(outState.containsKey(EXTRA_FOCUSED_ITEM_KEY)).isTrue()
            assertThat(outState.getInt(EXTRA_FOCUSED_VIEW_ID)).isEqualTo(firstChild.id)
        }
    }

    @Test
    fun onRestoreInstanceState_preservesStateForLaterFocusRestoration() {
        val expectedFocusedItemKey = 1234
        val expectedViewId = 12345
        val savedState =
            Bundle().apply {
                putInt(EXTRA_FOCUSED_ITEM_KEY, expectedFocusedItemKey)
                putInt(EXTRA_FOCUSED_VIEW_ID, expectedViewId)
            }

        activityScenarioRule.scenario.onActivity {
            delegate.onRestoreInstanceState(savedState)

            val outState = Bundle()
            delegate.onSaveInstanceState(outState)

            assertThat(outState.getInt(EXTRA_FOCUSED_ITEM_KEY)).isEqualTo(expectedFocusedItemKey)
            assertThat(outState.getInt(EXTRA_FOCUSED_VIEW_ID)).isEqualTo(expectedViewId)
        }
    }

    @Test
    fun onSaveInstanceState_noFocus_savesDefaultValues() {
        activityScenarioRule.scenario.onActivity {
            recyclerView.clearFocus()
            val outState = Bundle()
            delegate.onSaveInstanceState(outState)

            assertThat(outState.getString(EXTRA_FOCUSED_ITEM_KEY)).isNull()
            assertThat(outState.getInt(EXTRA_FOCUSED_VIEW_ID)).isEqualTo(View.NO_ID)
        }
    }

    @Test
    fun onRestoreInstanceState_nullBundle_doesNotCrash() {
        activityScenarioRule.scenario.onActivity { delegate.onRestoreInstanceState(null) }
    }
}
