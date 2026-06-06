/*
 * Copyright 2025 The Android Open Source Project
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

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.VisibleForTesting
import com.android.settings.R

/** View representation to manage display topology arrangement */
open class DisplayTopologyPreferenceView(
    uiContext: Context,
    val injector: ConnectedDisplayInjector,
    private val initialSelectedDisplayId: Int? = injector.displayTopology?.primaryDisplayId,
) : FocusAwareFrameLayout(uiContext) {

    @VisibleForTesting
    internal val controller =
        DisplayTopologyPreferenceController(uiContext, injector.context, injector)

    init {
        LayoutInflater.from(uiContext)
            .inflate(R.layout.display_topology_preference, this, /* attachToRoot= */ true)
    }

    public override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        controller.bindViews(
            findViewById(R.id.display_topology_pane_holder),
            findViewById(R.id.display_topology_pane_content),
            findViewById(R.id.topology_hint),
        )
        controller.attach()
        initialSelectedDisplayId?.let { controller.selectDisplay(it) }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        controller.detach()
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        val nodes = getLogicalNodes()
        // Focus is entering from outside. Add first node to focus on when entering both from
        // above (back button -> topology hint), and below (display size settings -> display block)
        if (isMovingBackward(direction)) {
            nodes.lastOrNull()?.let { views.add(it) }
        } else {
            nodes.firstOrNull()?.let { views.add(it) }
        }
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        if (focused == null) {
            return super.focusSearch(focused, direction)
        }
        val nodes = getLogicalNodes()
        if (nodes.isEmpty()) {
            return super.focusSearch(focused, direction)
        }

        val currentNode =
            nodes.find { it === focused } ?: return super.focusSearch(focused, direction)
        val currentIndex = nodes.indexOf(currentNode)
        val isTopologyHint = currentIndex == 0

        // Please refer to DisplayTopologyPreferenceViewTest for a comprehensive list of cases
        // covered.
        return when (direction) {
            // Forward navigation (Right or Tab). Down has special handling below
            FOCUS_RIGHT,
            FOCUS_FORWARD -> {
                if (currentIndex < nodes.size - 1) {
                    nodes[currentIndex + 1]
                } else {
                    findNextFocusFallback(focused, direction)
                }
            }
            // Vertical forward navigation (Down)
            FOCUS_DOWN -> {
                // Down from topology hint should go to display block.
                // Down from display block (or its arrow navigation) should directly go to the
                // selected display settings (e.g. display size / mirroring).
                // Context: Focusing display block with dpad / tab / shift-tab will select the
                // display block it moved to (selecting here means selecting like in the toolbar).
                // This is done to avoid 2 different blocks highlighted (selected and focused).
                // Therefore, if user pressed down from the 1st display block, and it goes to 2nd
                // display block instead of directly going to settings, user will never be able to
                // navigate to settings of the 1st display block.
                if (isTopologyHint && nodes.size > 1) {
                    nodes[currentIndex + 1]
                } else {
                    findNextFocusFallback(focused, direction)
                }
            }
            // Backward navigation (Left, Tab backward, or Up)
            FOCUS_LEFT,
            FOCUS_BACKWARD,
            FOCUS_UP -> {
                if (currentIndex > 0) {
                    nodes[currentIndex - 1]
                } else {
                    findNextFocusFallback(focused, direction)
                }
            }
            else -> super.focusSearch(focused, direction)
        }
    }

    /** Fallback to handoff navigation to the focus finder if available. */
    private fun findNextFocusFallback(focused: View, direction: Int): View? {
        val nextFocus = getNextFocusFinder()?.findNextFocus(focused, direction)
        return if (nextFocus != null && nextFocus !== focused) nextFocus else null
    }

    /**
     * Returns the ordered sequence of interactive elements within this container. This follows a
     * logical 1D flow: Hint -> (Display 1 -> (Arrows)) -> (Display 2 -> (Arrows))
     */
    @VisibleForTesting
    internal open fun getLogicalNodes(): List<View> {
        val nodes = ArrayList<View>()
        findViewById<View>(R.id.topology_hint)?.let { nodes.add(it) }
        findDisplayBlocks(nodes)
        return nodes
    }

    private fun findDisplayBlocks(result: MutableList<View>) {
        val paneContent = findViewById<ViewGroup>(R.id.display_topology_pane_content) ?: return
        for (i in 0 until paneContent.childCount) {
            val child = paneContent.getChildAt(i)
            if (child is DisplayBlock) {
                result.add(child)
                result.addAll(child.focusableArrows)
            }
        }
    }

    open fun setOnDisplayBlockSelectedListener(
        listener: DisplayTopologyPreferenceController.OnDisplayBlockSelectedListener
    ) {
        controller.onDisplayBlockSelectedListener = listener
    }

    open fun removeOnDisplayBlockSelectedListener() {
        controller.onDisplayBlockSelectedListener = null
    }

    open fun selectDisplay(displayId: Int) {
        controller.selectDisplay(displayId)
    }
}
