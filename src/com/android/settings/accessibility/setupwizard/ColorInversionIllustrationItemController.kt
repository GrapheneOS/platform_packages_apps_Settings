/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.accessibility.setupwizard

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.accessibility.colorinversion.ui.ColorInversionIllustrationPreference
import com.android.settings.accessibility.setupwizard.items.IllustrationItem

/** Controller for the color inversion illustration item in the Accessibility Setup Wizard. */
class ColorInversionIllustrationItemController(
    private val context: Context,
    item: IllustrationItem,
) : BaseItemController<IllustrationItem>(item) {

    private val colorInversionIllustrationMetadata = ColorInversionIllustrationPreference()

    override fun bindData(item: IllustrationItem) {
        item.imageResId = R.raw.accessibility_color_inversion_banner
        item.contentDescription = colorInversionIllustrationMetadata.getContentDescription(context)
    }

    override fun onItemSelected(activity: FragmentActivity) {}
}
