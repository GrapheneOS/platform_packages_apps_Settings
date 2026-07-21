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

package com.android.settings.accessibility.colorcorrection.ui

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import androidx.viewpager.widget.ViewPager
import com.android.graphics.surfaceflinger.flags.Flags
import com.android.settings.R
import com.android.settings.accessibility.PaletteListPreference
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.preference.PreferenceBinding
import java.lang.ref.WeakReference

class ColorCorrectionPreviewPreference : PreferenceMetadata, PreferenceBinding {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.daltonizer_preview_purpose

    override val indexable
        get() = false

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun createWidget(context: Context): Preference {
        return if (Flags.improveColorCorrectionNonDesktop()) {
            ViewPagerPreviewPreference(context)
        } else {
            PaletteListPreference(context, null).apply { isSelectable = false }
        }
    }

    companion object {
        const val KEY = "daltonizer_preview"
    }
}

class ViewPagerPreviewPreference(context: Context) : Preference(context) {
    private var controllerRef: WeakReference<PreviewPagerController>? = null
    var onPeekingChanged: ((Boolean) -> Boolean)? = null

    init {
        layoutResource = R.layout.color_correction_preview
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val headerView = holder.itemView
        val viewPager = headerView.findViewById<ViewPager>(R.id.preview_pager)
        if (viewPager != null) {
            var controller = controllerRef?.get()
            if (controller == null || controller.viewPager != viewPager) {
                controller?.destroy()
                controller =
                    ColorCorrectionPreviewHelper(context) { peeking ->
                            onPeekingChanged?.invoke(peeking) ?: false
                        }
                        .setup(headerView)
                controllerRef = WeakReference(controller)
            } else {
                controller.update()
            }
        }
    }
}
