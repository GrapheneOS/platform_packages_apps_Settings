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

package com.android.settings.connecteddevice.display

import android.app.settings.SettingsEnums
import android.os.Bundle
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import com.android.app.displaylib.wireless.shared.model.WirelessDisplay
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayConnectionStatus
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayType
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.dashboard.DashboardFragment
import kotlinx.coroutines.launch

/** Settings fragment that shows available wireless displays to connect to. */
class AvailableWirelessDisplaysFragment : DashboardFragment() {

    @VisibleForTesting var testFactory: ViewModelProvider.Factory? = null

    @get:VisibleForTesting
    val viewModel: WirelessDisplaysPreferenceViewModel by viewModels {
        testFactory ?: WirelessDisplaysPreferenceViewModel.Factory
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> updateDisplayPreferences(state.displays) }
                }
                launch {
                    viewModel.event.collect { event ->
                        when (event) {
                            is WirelessDisplaysPreferenceViewModel.UiEvent.NavigateToSettings -> {
                                launchTabbedDisplaySettings(event.displayId)
                                activity?.finish()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.startDiscovery()
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopDiscovery()
    }

    override fun getPreferenceScreenResId() = R.xml.available_wireless_displays_settings

    override fun getLogTag() = TAG

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    @VisibleForTesting
    fun updateDisplayPreferences(displays: List<WirelessDisplay>) {
        val screen = preferenceScreen ?: return
        val zeroStatePref = screen.findPreference<Preference>(KEY_NO_AVAILABLE_DISPLAYS_PLACEHOLDER)
        val category =
            screen.findPreference<PreferenceCategory>(KEY_AVAILABLE_DISPLAYS_CATEGORY) ?: return

        if (displays.isEmpty()) {
            zeroStatePref?.isVisible = true
            category.isVisible = false
            category.removeAll()
            return
        }

        zeroStatePref?.isVisible = false
        category.isVisible = true

        val currentKeys = displays.map { getPreferenceKey(it) }.toSet()
        removeStalePreferences(category, currentKeys)
        addOrUpdateDisplayPreferences(category, displays)
    }

    private fun removeStalePreferences(category: PreferenceCategory, currentKeys: Set<String>) {
        for (i in category.preferenceCount - 1 downTo 0) {
            val pref = category.getPreference(i)
            if (pref.key !in currentKeys) {
                category.removePreference(pref)
            }
        }
    }

    private fun addOrUpdateDisplayPreferences(
        category: PreferenceCategory,
        displays: List<WirelessDisplay>,
    ) {
        for (display in displays) {
            val key = getPreferenceKey(display)
            var pref = category.findPreference<Preference>(key)
            if (pref == null) {
                pref = Preference(category.context).apply { this.key = key }
                category.addPreference(pref)
            }
            pref.setIcon(getDisplayIconRes(display.type))
            pref.title = display.name
            pref.summary = getDisplayStatusSummary(display)
            pref.isEnabled = display.connectionStatus != WirelessDisplayConnectionStatus.CONNECTING
            pref.setOnPreferenceClickListener {
                viewModel.connectToDisplay(display.id)
                true
            }
        }
    }

    private fun launchTabbedDisplaySettings(displayId: Int) {
        val context = context ?: return
        SubSettingLauncher(context)
            .setDestination(TabbedDisplayPreferenceFragment::class.java.name)
            .setTitleRes(R.string.external_display_settings_title)
            .setSourceMetricsCategory(metricsCategory)
            .setArguments(
                Bundle().apply {
                    putInt(ExternalDisplaySettingsConfiguration.DISPLAY_ID_ARG, displayId)
                }
            )
            .launch()
    }

    private fun getPreferenceKey(display: WirelessDisplay): String =
        "wireless_display_${display.id}"

    @DrawableRes
    private fun getDisplayIconRes(type: WirelessDisplayType): Int =
        when (type) {
            WirelessDisplayType.ANDROID_TABLET -> R.drawable.ic_tablet
            WirelessDisplayType.ANDROID_LAPTOP -> R.drawable.ic_laptop
            WirelessDisplayType.TV -> R.drawable.ic_tv
            WirelessDisplayType.UNKNOWN -> R.drawable.ic_cast_24dp
        }

    private fun getDisplayStatusSummary(display: WirelessDisplay): CharSequence {
        val context = context ?: return ""
        val resId =
            if (display.connectionStatus == WirelessDisplayConnectionStatus.CONNECTING) {
                R.string.wireless_display_connecting
            } else {
                R.string.wireless_display_available
            }
        return context.getString(resId)
    }

    companion object {
        private const val TAG = "AvailableWirelessDisplaysFragment"
        const val KEY_AVAILABLE_DISPLAYS_CATEGORY = "available_wireless_displays_category"
        const val KEY_NO_AVAILABLE_DISPLAYS_PLACEHOLDER = "no_available_displays_placeholder"
    }
}
