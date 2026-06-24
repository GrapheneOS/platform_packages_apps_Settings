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
import androidx.fragment.app.FragmentTransaction
import com.google.android.setupcompat.partnerconfig.PartnerConfigHelper
import com.google.android.setupdesign.R
import com.google.android.setupdesign.util.ThemeHelper

/**
 * Sets the transition animations for a [FragmentTransaction] based on the current Setup Wizard
 * theme configurations. It will use the shared X-axis transition if theme-controlled transitions
 * are enabled, otherwise it falls back to the standard slide animations.
 */
internal fun FragmentTransaction.setSetupWizardTransition(context: Context): FragmentTransaction {
    if (PartnerConfigHelper.isGlifThemeControlledTransitionApplied(context)) {
        val useDynamicColor = ThemeHelper.shouldApplyDynamicColor(context)
        val openEnter =
            if (useDynamicColor) {
                R.anim.shared_x_axis_activity_open_enter_dynamic_color
            } else {
                R.anim.shared_x_axis_activity_open_enter
            }
        val openExit = R.anim.shared_x_axis_activity_open_exit
        val closeEnter =
            if (useDynamicColor) {
                R.anim.shared_x_axis_activity_close_enter_dynamic_color
            } else {
                R.anim.shared_x_axis_activity_close_enter
            }
        val closeExit = R.anim.shared_x_axis_activity_close_exit

        return this.setCustomAnimations(openEnter, openExit, closeEnter, closeExit)
    } else {
        return this.setCustomAnimations(
            R.anim.sud_slide_next_in,
            R.anim.sud_slide_next_out,
            R.anim.sud_slide_back_in,
            R.anim.sud_slide_back_out,
        )
    }
}
