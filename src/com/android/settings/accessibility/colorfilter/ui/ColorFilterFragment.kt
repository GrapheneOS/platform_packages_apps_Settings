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

package com.android.settings.accessibility.colorfilter.ui

import android.app.settings.SettingsEnums
import android.os.Bundle
import android.view.View
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment

// LINT.IfChange
open class ColorFilterFragment : DashboardFragment() {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rootView = activity?.window?.peekDecorView()
        if (rootView != null) {
            rootView.accessibilityPaneTitle =
                getString(R.string.accessibility_display_color_filter_preference_title)
        }
    }

    override fun getMetricsCategory(): Int = SettingsEnums.ACCESSIBILITY_COLOR_FILTER_SETTINGS

    override fun getPreferenceScreenResId(): Int = 0

    override fun getLogTag(): String = TAG

    companion object {
        private const val TAG = "ColorFilterFragment"
    }
}
// LINT.ThenChange(ColorFilterApiScreen.kt)
