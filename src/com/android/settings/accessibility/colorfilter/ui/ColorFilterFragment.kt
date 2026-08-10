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
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.accessibility.Flags
import androidx.preference.Preference
import androidx.viewpager.widget.ViewPager
import com.android.settings.R
import com.android.settings.accessibility.colorcorrection.ui.ColorCorrectionPreviewHelper
import com.android.settings.accessibility.colorcorrection.ui.ViewPagerPreviewPreference
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.search.SearchIndexable
import java.lang.ref.WeakReference

// LINT.IfChange
@SearchIndexable
open class ColorFilterFragment : DashboardFragment() {

    private var controllerRef: WeakReference<PreviewPagerController>? = null
    private var inlinePreviewPreference: ViewPagerPreviewPreference? = null
    private var mainSwitchPreferenceController: ColorFilterMainSwitchPreferenceController? = null
    private var enabledBeforePeeking = false
    private var isPeeking = false

    override fun onAttach(context: Context) {
        super.onAttach(context)
        mainSwitchPreferenceController = use(ColorFilterMainSwitchPreferenceController::class.java)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rootView = activity?.window?.peekDecorView()
        if (rootView != null) {
            rootView.accessibilityPaneTitle =
                getString(R.string.accessibility_display_color_filter_preference_title)
        }
    }

    override fun onStart() {
        super.onStart()
        if (ColorCorrectionPreviewHelper.shouldUseStickyHeader(requireContext())) {
            setupStickyHeader()
        } else {
            setupInlinePreview()
        }
    }

    private fun setupStickyHeader() {
        removeInlinePreview()
        val fragmentView = view ?: return
        val existingPager = fragmentView.findViewById<ViewPager>(R.id.preview_pager)
        val controller = controllerRef?.get()

        if (existingPager == null) {
            val headerView = setPinnedHeaderView(R.layout.color_correction_preview)
            setupPreviewController(headerView)
        } else if (controller == null || controller.viewPager != existingPager) {
            val headerView = (existingPager.parent as? View) ?: fragmentView
            setupPreviewController(headerView)
        } else {
            controller.update()
        }
    }

    private fun removePinnedHeaderView() {
        val pinnedHeader = view?.findViewById<android.view.ViewGroup>(R.id.pinned_header)
        pinnedHeader?.removeAllViews()
    }

    private fun setupInlinePreview() {
        removePinnedHeaderView()
        if (inlinePreviewPreference == null) {

            inlinePreviewPreference =
                ViewPagerPreviewPreference(requireContext()).apply {
                    key = PREVIEW_PREF_KEY
                    order = -1
                    onPeekingChanged = { peeking -> setPeeking(requireContext(), peeking) }
                }
        }
        val screen = preferenceScreen
        if (screen.findPreference<Preference>(PREVIEW_PREF_KEY) == null) {
            screen.addPreference(inlinePreviewPreference!!)
        }
    }

    private fun removeInlinePreview() {
        inlinePreviewPreference?.let { preferenceScreen.removePreference(it) }
    }

    private fun setupPreviewController(headerView: View) {
        controllerRef?.get()?.destroy()
        val controller =
            ColorCorrectionPreviewHelper(requireContext()) { peeking ->
                    setPeeking(requireContext(), peeking)
                }
                .setup(headerView)
        controllerRef = WeakReference(controller)
    }

    override fun onStop() {
        super.onStop()
        setPeeking(requireContext(), false)
    }

    /** Sets the peek comparison state. */
    fun setPeeking(context: Context, peeking: Boolean): Boolean {
        if (peeking) {
            val isEnabled =
                SettingsSecureStore.get(context).getBoolean(ColorFilterDataStore.KEY_ENABLED) ==
                    true
            if (isEnabled) {
                this.isPeeking = true
                enabledBeforePeeking = true
                SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, false)
                mainSwitchPreferenceController?.isPeeking = true
                return true
            }
            return false
        } else {
            this.isPeeking = false
            if (enabledBeforePeeking) {
                SettingsSecureStore.get(context).setBoolean(ColorFilterDataStore.KEY_ENABLED, true)
                enabledBeforePeeking = false
            }
            mainSwitchPreferenceController?.isPeeking = false
            return false
        }
    }

    override fun getMetricsCategory(): Int = SettingsEnums.ACCESSIBILITY_COLOR_FILTER_SETTINGS

    override fun getPreferenceScreenResId(): Int = R.xml.color_filter_settings

    override fun getLogTag(): String = TAG

    companion object {
        private const val TAG = "ColorFilterFragment"
        private const val PREVIEW_PREF_KEY = "preview_preference"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.color_filter_settings) {
                override fun isPageSearchEnabled(context: Context): Boolean {
                    return Flags.enableColorFilter()
                }
            }
    }
}
// LINT.ThenChange(ColorFilterApiScreen.kt)
