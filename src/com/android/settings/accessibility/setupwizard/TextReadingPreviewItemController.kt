/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.android.org/licenses/LICENSE-2.0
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
import android.view.View
import androidx.fragment.app.FragmentActivity
import com.android.settings.accessibility.setupwizard.items.TextReadingPreviewItem
import com.android.settings.accessibility.textreading.data.DisplaySize
import com.android.settings.accessibility.textreading.data.FontSize
import com.android.settings.accessibility.textreading.ui.TextReadingPreviewHelper
import com.android.settings.display.PreviewPagerAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Controller for the TextReading item in the Accessibility Setup Wizard. */
class TextReadingPreviewItemController(
    private val context: Context,
    item: TextReadingPreviewItem,
    private val coroutineScope: CoroutineScope,
    private val displaySizeProvider: () -> Flow<DisplaySize>,
    private val fontSizeProvider: () -> Flow<FontSize>,
) : BaseItemController<TextReadingPreviewItem>(item) {

    private var previewPagerAdapter: PreviewPagerAdapter? = null
    private var collectJob: Job? = null
    private var savedCurrentItem: Int? = null

    private val displaySize: Flow<DisplaySize> by lazy { displaySizeProvider.invoke() }
    private val fontSize: Flow<FontSize> by lazy { fontSizeProvider.invoke() }

    override fun bindData(item: TextReadingPreviewItem) {
        // Cancel any existing collection to avoid multiple jobs running if bindData is re-called
        collectJob?.cancel()

        collectJob =
            coroutineScope.launch {
                combine(displaySize, fontSize) { displaySizeData, fontSizeData ->
                        updatePreviewPagerConfigIndex(item, fontSizeData, displaySizeData)
                    }
                    .collect()
            }
    }

    override fun onItemSelected(activity: FragmentActivity) {
        // Previews are usually non-selectable in SUW
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_CURRENT_ITEM, targetItem.currentItem)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        if (savedInstanceState.containsKey(KEY_CURRENT_ITEM)) {
            savedCurrentItem = savedInstanceState.getInt(KEY_CURRENT_ITEM)
        }
    }

    private fun updatePreviewPagerConfigIndex(
        previewItem: TextReadingPreviewItem,
        fontSize: FontSize,
        displaySize: DisplaySize,
    ) {
        if (fontSize.values.isEmpty() || displaySize.values.isEmpty()) {
            return
        }

        val updatedPagerIndex = TextReadingPreviewHelper.calculatePagerIndex(fontSize, displaySize)

        if (previewPagerAdapter == null) {
            previewPagerAdapter =
                TextReadingPreviewHelper.createPreviewPagerAdapter(
                        context,
                        fontSize.values,
                        displaySize.values,
                    )
                    .apply {
                        setPreviewLayer(
                            /* newLayerIndex= */ updatedPagerIndex,
                            /* currentLayerIndex= */ 0,
                            /* currentFrameIndex= */ 0,
                            /* animate= */ false,
                        )
                    }

            val isLayoutRtl =
                context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            previewItem.currentItem =
                savedCurrentItem
                    ?: if (isLayoutRtl) {
                        previewPagerAdapter!!.count - 1
                    } else {
                        0
                    }
            previewItem.previewAdapter = previewPagerAdapter
            previewItem.lastLayerIndex = updatedPagerIndex
            savedCurrentItem = null
        } else {
            previewItem.notifyPreviewPagerChanged(updatedPagerIndex)
        }
    }

    companion object {
        internal const val KEY_CURRENT_ITEM = "current_item"
    }
}
