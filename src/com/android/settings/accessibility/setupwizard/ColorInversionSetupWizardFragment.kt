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

package com.android.settings.accessibility.setupwizard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.android.settings.R
import com.android.settings.accessibility.AccessibilitySetupWizardUtils
import com.android.settings.accessibility.setupwizard.items.FooterItem
import com.android.settings.accessibility.setupwizard.items.IllustrationItem
import com.android.settings.accessibility.setupwizard.items.TwoTargetItem
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.items.RecyclerItemAdapter

/** Color inversion for Setup Wizard. */
class ColorInversionSetupWizardFragment : BaseSetupWizardFragment() {

    override fun createControllers(adapter: RecyclerItemAdapter): Map<Int, BaseItemController<*>> =
        buildMap {
            val context = requireContext()
            findItem<IllustrationItem>(adapter, R.id.color_inversion_illustration_in_suw)?.let {
                put(
                    R.id.color_inversion_illustration_in_suw,
                    ColorInversionIllustrationItemController(context, it),
                )
            }
            findItem<TwoTargetItem>(adapter, R.id.color_inversion_shortcut_in_suw)?.let {
                put(
                    R.id.color_inversion_shortcut_in_suw,
                    ColorInversionShortcutTwoTargetItemController.create(
                        context,
                        it,
                        childFragmentManager,
                    ),
                )
            }
            findItem<FooterItem>(adapter, R.id.color_inversion_footer_in_suw)?.let {
                put(
                    R.id.color_inversion_footer_in_suw,
                    ColorInversionFooterItemController(context, it),
                )
            }
        }

    override val fragmentLayoutResId: Int = R.layout.color_inversion_suw_screen

    override val glifLayoutId: Int = R.id.color_inversion_suw_screen_layout

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? =
        super.onCreateView(inflater, container, savedInstanceState).also { view ->
            val glifLayout = view as? GlifLayout ?: return@also
            val mixin = glifLayout.getMixin(FooterBarMixin::class.java)

            // Set Primary Button
            AccessibilitySetupWizardUtils.setPrimaryButton(requireContext(), mixin, R.string.done) {
                parentFragmentManager.popBackStack()
            }
        }
}
