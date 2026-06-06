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
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import androidx.recyclerview.widget.RecyclerView
import com.google.android.setupdesign.items.Item
import com.google.android.setupdesign.items.RecyclerItemAdapter
import com.google.android.setupdesign.view.HeaderRecyclerView

/**
 * A helper class to restore keyboard input focus in a [RecyclerView] across configuration changes.
 */
class SudRecyclerViewFocusDelegate(private val recyclerView: RecyclerView) {
    private var focusedItemKey: Int = View.NO_ID
    private var focusedViewId: Int = View.NO_ID

    private val focusChangeListener =
        ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus == null) return@OnGlobalFocusChangeListener
            val containingItemView =
                recyclerView.findContainingItemView(newFocus) ?: return@OnGlobalFocusChangeListener
            val viewHolder =
                recyclerView.getChildViewHolder(containingItemView)
                    ?: return@OnGlobalFocusChangeListener

            saveFocusStateFromViewHolder(viewHolder, newFocus.id)
        }

    init {
        recyclerView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    recyclerView.viewTreeObserver.addOnGlobalFocusChangeListener(
                        focusChangeListener
                    )
                }

                override fun onViewDetachedFromWindow(v: View) {
                    recyclerView.viewTreeObserver.removeOnGlobalFocusChangeListener(
                        focusChangeListener
                    )
                }
            }
        )

        // Attach listener immediately if the view is already attached
        if (recyclerView.isAttachedToWindow) {
            recyclerView.viewTreeObserver.addOnGlobalFocusChangeListener(focusChangeListener)
        }
    }

    private fun saveFocusStateFromViewHolder(viewHolder: RecyclerView.ViewHolder, viewId: Int) {
        val key = getItemKey(viewHolder)

        // Only track items with valid keys (avoiding headers/dividers if key is -1)
        if (key != View.NO_ID) {
            focusedItemKey = key
            focusedViewId = viewId
        }
    }

    fun onSaveInstanceState(outState: Bundle) {
        // Fallback: If focus was acquired before our listener was attached,
        // we can still attempt to capture it directly as a last resort.
        recyclerView.focusedChild?.let { focusedChild ->
            recyclerView.getChildViewHolder(focusedChild)?.let { viewHolder ->
                val actuallyFocused = focusedChild.findFocus()
                saveFocusStateFromViewHolder(viewHolder, actuallyFocused?.id ?: View.NO_ID)
            }
        }

        // We have to save the focus in onSaveInstanceState, otherwise the focused key might
        // get messed up because the onFocusChange is called after onSaveInstanceState is called.
        Log.d(TAG, "onSaveInstanceState: Saving key=$focusedItemKey, viewId=$focusedViewId")
        outState.putInt(EXTRA_FOCUSED_ITEM_KEY, focusedItemKey)
        outState.putInt(EXTRA_FOCUSED_VIEW_ID, focusedViewId)
    }

    fun onRestoreInstanceState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return

        val restoredItemKey = savedInstanceState.getInt(EXTRA_FOCUSED_ITEM_KEY)
        val restoredViewId = savedInstanceState.getInt(EXTRA_FOCUSED_VIEW_ID, View.NO_ID)
        Log.d(TAG, "onRestoreInstanceState: got key=$restoredItemKey, viewId=$restoredViewId")

        if (restoredItemKey != View.NO_ID) {
            // Sync current state
            focusedItemKey = restoredItemKey
            focusedViewId = restoredViewId

            recyclerView.viewTreeObserver.addOnGlobalLayoutListener(
                object : ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        val viewHolder = findViewHolderForKey(restoredItemKey)
                        if (viewHolder != null) {
                            recyclerView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                            val targetView =
                                if (restoredViewId != View.NO_ID) {
                                    viewHolder.itemView.findViewById(restoredViewId)
                                        ?: viewHolder.itemView
                                } else {
                                    viewHolder.itemView
                                }

                            // We wait until the RecyclerView has finished  laying out its children.
                            // This prevents the "focus jump" where the selection starts at the top
                            // of the list and then flashes down to the actual saved target.
                            targetView.post { targetView.requestFocus() }
                        }
                    }
                }
            )
        }
    }

    private fun findViewHolderForKey(key: Int): RecyclerView.ViewHolder? {
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i)
            val viewHolder = recyclerView.getChildViewHolder(child)
            if (getItemKey(viewHolder) == key) return viewHolder
        }
        return null
    }

    private fun getItemKey(viewHolder: RecyclerView.ViewHolder): Int {
        val position = viewHolder.bindingAdapterPosition
        if (position == RecyclerView.NO_POSITION) return View.NO_ID

        val adapter = recyclerView.adapter ?: return View.NO_ID
        val actualAdapter =
            (adapter as? HeaderRecyclerView.HeaderAdapter<*>)?.wrappedAdapter ?: adapter

        if (actualAdapter is RecyclerItemAdapter) {
            // Adjust index based on whether we are using a header adapter
            val headerOffset = if (adapter is HeaderRecyclerView.HeaderAdapter<*>) 1 else 0
            val dataIndex = position - headerOffset

            if (dataIndex >= 0 && dataIndex < actualAdapter.itemCount) {
                val item = actualAdapter.getItem(dataIndex)
                if (item is Item) return item.id
            }
        }
        return View.NO_ID
    }

    companion object {
        private const val TAG = "RecyclerViewFocusDel"
        internal const val EXTRA_FOCUSED_ITEM_KEY = "focused_item_key"
        internal const val EXTRA_FOCUSED_VIEW_ID = "focused_view_id"
    }
}
