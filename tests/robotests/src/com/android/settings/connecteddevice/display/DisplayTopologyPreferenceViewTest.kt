/*
 * Copyright 2026 The Android Open Source Project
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
import android.content.Context
import android.view.View
import android.view.View.FOCUS_BACKWARD
import android.view.View.FOCUS_DOWN
import android.view.View.FOCUS_FORWARD
import android.view.View.FOCUS_LEFT
import android.view.View.FOCUS_RIGHT
import android.view.View.FOCUS_UP
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.whenever
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric

@RunWith(ParameterizedRobolectricTestRunner::class)
class DisplayTopologyPreferenceViewTest(private val params: TestParams) :
    ExternalDisplayTestBase() {

    private lateinit var activity: Activity
    private lateinit var topologyView: TestableDisplayTopologyPreferenceView
    private lateinit var nodes: List<View>

    data class TestParams(
        val focusedNodeIdx: Int?,
        val direction: Int,
        val expectedNodeIdx: Int?,
        val description: String,
    ) {
        override fun toString() = description
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun data() =
            listOf(
                    // Focus came from outside the DisplayTopologyPreferenceView
                    TestParams(null, FOCUS_FORWARD, 0, "Entry Forward -> Hint"),
                    TestParams(null, FOCUS_RIGHT, 0, "Entry Right -> Hint"),
                    TestParams(null, FOCUS_DOWN, 0, "Entry Down -> Hint"),
                    TestParams(null, FOCUS_BACKWARD, 4, "Entry Backward -> Block 2 (Last)"),
                    TestParams(null, FOCUS_LEFT, 4, "Entry Left -> Block 2 (Last)"),
                    TestParams(null, FOCUS_UP, 4, "Entry Up -> Block 2 (Last)"),

                    // Focus starting from DisplayTopology text hint
                    TestParams(0, FOCUS_FORWARD, 1, "Hint: Forward -> Block 1"),
                    TestParams(0, FOCUS_RIGHT, 1, "Hint: Right -> Block 1"),
                    TestParams(0, FOCUS_DOWN, 1, "Hint: Down -> Block 1 (Vertical Shortcut)"),
                    TestParams(0, FOCUS_BACKWARD, null, "Hint: Backward -> Exit"),
                    TestParams(0, FOCUS_LEFT, null, "Hint: Left -> Exit"),
                    TestParams(0, FOCUS_UP, null, "Hint: Up -> Exit"),

                    // Focus starting from 1st block in DisplayTopology pane
                    TestParams(1, FOCUS_FORWARD, 2, "Block 1: Forward -> Arrow 1"),
                    TestParams(1, FOCUS_RIGHT, 2, "Block 1: Right -> Arrow 1"),
                    TestParams(1, FOCUS_DOWN, null, "Block 1: Down -> Exit"),
                    TestParams(1, FOCUS_BACKWARD, 0, "Block 1: Backward -> Hint"),
                    TestParams(1, FOCUS_LEFT, 0, "Block 1: Left -> Hint"),
                    TestParams(1, FOCUS_UP, 0, "Block 1: Up -> Hint (Vertical Reverse)"),

                    // Focus starting from 1st arrow of 1st block in DisplayTopology pane
                    TestParams(2, FOCUS_FORWARD, 3, "Arrow 1: Forward -> Arrow 2"),
                    TestParams(2, FOCUS_RIGHT, 3, "Arrow 1: Right -> Arrow 2"),
                    TestParams(2, FOCUS_DOWN, null, "Arrow 1: Down -> Exit"),
                    TestParams(2, FOCUS_BACKWARD, 1, "Arrow 1: Backward -> Block 1"),
                    TestParams(2, FOCUS_LEFT, 1, "Arrow 1: Left -> Block 1"),
                    TestParams(2, FOCUS_UP, 1, "Arrow 1: Up -> Block 1"),

                    // Focus starting from 2nd arrow of 1st block in DisplayTopology pane
                    TestParams(3, FOCUS_FORWARD, 4, "Arrow 2: Forward -> Block 2"),
                    TestParams(3, FOCUS_RIGHT, 4, "Arrow 2: Right -> Block 2"),
                    TestParams(3, FOCUS_DOWN, null, "Arrow 2: Down -> Exit"),
                    TestParams(3, FOCUS_BACKWARD, 2, "Arrow 2: Backward -> Arrow 1"),
                    TestParams(3, FOCUS_LEFT, 2, "Arrow 2: Left -> Arrow 1"),
                    TestParams(3, FOCUS_UP, 2, "Arrow 2: Up -> Arrow 1"),

                    // Focus starting from 2nd block in DisplayTopology pane
                    TestParams(4, FOCUS_FORWARD, null, "Block 2: Forward -> Exit"),
                    TestParams(4, FOCUS_RIGHT, null, "Block 2: Right -> Exit"),
                    TestParams(4, FOCUS_DOWN, null, "Block 2: Down -> Exit"),
                    TestParams(4, FOCUS_BACKWARD, 3, "Block 2: Backward -> Arrow 2"),
                    TestParams(4, FOCUS_LEFT, 3, "Block 2: Left -> Arrow 2"),
                    TestParams(4, FOCUS_UP, 3, "Block 2: Up -> Arrow 2"),
                )
                .map { arrayOf(it) }
    }

    @Before
    override fun setUp() {
        super.setUp()
        MockitoAnnotations.openMocks(this)

        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        whenever(mMockedInjector.context).thenReturn(activity.applicationContext)

        topologyView = TestableDisplayTopologyPreferenceView(activity, mMockedInjector)

        val hint =
            View(activity).apply {
                id = R.id.topology_hint
                isFocusable = true
            }
        val block1 = DisplayBlock(activity, mMockedInjector).apply { isFocusable = true }
        val arrow1 = View(activity).apply { isFocusable = true }
        val arrow2 = View(activity).apply { isFocusable = true }
        val block2 = DisplayBlock(activity, mMockedInjector).apply { isFocusable = true }

        nodes = listOf(hint, block1, arrow1, arrow2, block2)
        nodes.forEach { topologyView.addView(it) }
        topologyView.setTestNodes(nodes)

        activity.setContentView(topologyView)
    }

    @Test
    fun focusSearch_exhaustive() {
        // When focusedNode is null, it will go to addFocusables first, and is tested below
        if (params.focusedNodeIdx == null) return

        val focusedNode = nodes[params.focusedNodeIdx]
        val expectedNode = params.expectedNodeIdx?.let { nodes[it] }

        val result = topologyView.focusSearch(focusedNode, params.direction)

        if (expectedNode == null) {
            // Exit logic: results in null in this test because NextFocusFinder is not set
            assertThat(result).isNull()
        } else {
            assertThat(result).isEqualTo(expectedNode)
        }
    }

    @Test
    fun addFocusables_exhaustive() {
        // When focusedNode is not null, it will directly go to focusSearch, and is tested above
        if (params.focusedNodeIdx != null) return

        val focusables = ArrayList<View>()
        topologyView.addFocusables(focusables, params.direction)

        val expectedNode = nodes[params.expectedNodeIdx!!]
        assertThat(focusables).containsExactly(expectedNode)
    }

    class TestableDisplayTopologyPreferenceView(
        context: Context,
        injector: ConnectedDisplayInjector,
    ) : DisplayTopologyPreferenceView(context, injector, /* initialSelectedDisplayId= */ 0) {
        private var testNodes: List<View> = emptyList()

        fun setTestNodes(nodes: List<View>) {
            testNodes = nodes
        }

        override fun getLogicalNodes(): List<View> = testNodes
    }
}
