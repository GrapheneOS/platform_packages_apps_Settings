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

package com.android.settings.accessibility.textreading.ui

import android.content.Context
import android.view.Display
import android.view.View
import com.android.settings.R
import com.android.settings.accessibility.TextReadingPreviewPreference
import com.android.settings.accessibility.textreading.data.DisplaySize
import com.android.settings.accessibility.textreading.data.FontSize
import com.android.settings.display.PreviewPagerAdapter
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.PreferenceBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal class TextReadingPreview(
    displaySizeProvider: () -> Flow<DisplaySize>,
    fontSizeProvider: () -> Flow<FontSize>,
) :
    PreferenceMetadata,
    PreferenceBinding,
    PreferenceLifecycleProvider,
    PreferenceAvailabilityProvider {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.preview_purpose

    private var previewPagerAdapter: PreviewPagerAdapter? = null
    private val displaySize: Flow<DisplaySize> by lazy { displaySizeProvider.invoke() }
    private val fontSize: Flow<FontSize> by lazy { fontSizeProvider.invoke() }

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun createWidget(context: Context) =
        TextReadingPreviewPreference(context, /* attrs= */ null).apply { isSelectable = false }

    override fun onCreate(context: PreferenceLifecycleContext) {
        super.onCreate(context)
        val previewPreference = context.findPreference<TextReadingPreviewPreference>(KEY)
        if (previewPreference != null) {
            context.lifecycleScope.launch {
                combine(displaySize, fontSize) { displaySizeData, fontSizeData ->
                        updatePreviewPagerConfigIndex(
                            previewPreference,
                            fontSizeData,
                            displaySizeData,
                        )
                    }
                    .collect()
            }
        }
    }

    private fun updatePreviewPagerConfigIndex(
        previewPreference: TextReadingPreviewPreference,
        fontSize: FontSize,
        displaySize: DisplaySize,
    ) {
        val updatedPagerIndex = TextReadingPreviewHelper.calculatePagerIndex(fontSize, displaySize)

        if (previewPagerAdapter == null) {
            previewPagerAdapter =
                TextReadingPreviewHelper.createPreviewPagerAdapter(
                        previewPreference.context,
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
                previewPreference.context.resources.configuration.layoutDirection ==
                    View.LAYOUT_DIRECTION_RTL
            previewPreference.setPreviewAdapter(previewPagerAdapter)
            previewPreference.setCurrentItem(
                if (isLayoutRtl) previewPagerAdapter!!.count - 1 else 0
            )
            previewPreference.setLastLayerIndex(updatedPagerIndex)
        } else {
            previewPreference.notifyPreviewPagerChanged(updatedPagerIndex)
        }
    }

    override val availabilityDescription = UI_ONLY_PREFERENCE

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context): Boolean {
        // TODO(b/428700479): Preview preference is hidden in non default displays as preview is
        //  created via default display density configuration which results in unrealistic
        //  preview in other displays.
        return context.getDisplayId() == Display.DEFAULT_DISPLAY
    }

    companion object {
        const val KEY = "preview"
    }
}
