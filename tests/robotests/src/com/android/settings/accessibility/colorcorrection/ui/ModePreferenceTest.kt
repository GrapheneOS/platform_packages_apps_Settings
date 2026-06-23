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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.android.graphics.surfaceflinger.flags.Flags as SurfaceFlingerFlags
import com.android.settings.R
import com.android.settings.accessibility.colorcorrection.data.ColorCorrectionModeDataStore
import com.android.settings.testutils.SettingsStoreRule
import com.android.settings.testutils.inflateViewHolder
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.preference.createAndBindWidget
import com.android.settingslib.widget.SelectorWithWidgetPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class ModePreferenceTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val colorCorrectionModeDataStore = ColorCorrectionModeDataStore(appContext)

    @Test
    fun storage_returnPassedInStorage() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        assertThat(modePreference.storage(appContext)).isEqualTo(colorCorrectionModeDataStore)
    }

    @Test
    fun getReadPermissions_returnSettingsSecureStoreReadPermissions() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        assertThat(modePreference.getReadPermissions(appContext))
            .isEqualTo(SettingsSecureStore.getReadPermissions())
    }

    @Test
    fun getWritePermissions_returnSettingsSecureStoreWritePermissions() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        assertThat(modePreference.getWritePermissions(appContext))
            .isEqualTo(SettingsSecureStore.getWritePermissions())
    }

    @Test
    fun getReadPermit_returnsAllow() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        assertThat(modePreference.getReadPermit(appContext, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getWritePermit_returnsAllow() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        assertThat(modePreference.getWritePermit(appContext, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun createWidget_returnsSelectorWithWidgetPreference() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget = modePreference.createWidget(appContext)
        assertThat(widget).isInstanceOf(SelectorWithWidgetPreference::class.java)
    }

    @Test
    fun bindWidget_setTitleMaxLinesToFour() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget = modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext)
        val viewHolder = widget.inflateViewHolder()
        val titleView = viewHolder.itemView.findViewById<TextView>(android.R.id.title)

        assertThat(titleView.maxLines).isEqualTo(4)
    }

    @Test
    fun performClick_setWidgetChecked() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }

        widget.performClick()

        assertThat(widget.isChecked).isTrue()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun performClick_flagOn_colorCorrectionOff_enablesColorCorrection() {
        setColorCorrectionState(enabled = false)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        // Keeps enabled when color correction is off
        assertThat(widget.isEnabled).isTrue()

        widget.performClick()

        assertThat(widget.isChecked).isTrue()
        assertThat(
                SettingsSecureStore.get(appContext)
                    .getBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED)
            )
            .isTrue()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun performClick_flagOff_colorCorrectionOn_setsCheckedToTrue() {
        setColorCorrectionState(enabled = true)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        assertThat(widget.isEnabled).isTrue()

        widget.performClick()

        assertThat(widget.isChecked).isTrue()
        assertThat(
                SettingsSecureStore.get(appContext)
                    .getBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED)
            )
            .isTrue()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun turnOffColorCorrection_flagOff_disableModePreferenceWidget() {
        setColorCorrectionState(enabled = true)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        assertThat(widget.isEnabled).isTrue()
        val lifecycleContext = getPreferenceLifecycleContext(widget, modePreference)
        modePreference.onCreate(lifecycleContext)

        setColorCorrectionState(enabled = false)
        ShadowLooper.idleMainLooper()

        assertThat(widget.isEnabled).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun turnOffColorCorrection_flagOn_modePreferenceWidgetStaysEnabled() {
        setColorCorrectionState(enabled = true)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        assertThat(widget.isEnabled).isTrue()
        val lifecycleContext = getPreferenceLifecycleContext(widget, modePreference)
        modePreference.onCreate(lifecycleContext)

        setColorCorrectionState(enabled = false)
        ShadowLooper.idleMainLooper()

        // Keeps the options active when color correction is disabled
        assertThat(widget.isEnabled).isTrue()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun turnOnColorCorrection_flagOff_enableModePreferenceWidget() {
        setColorCorrectionState(enabled = false)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        assertThat(widget.isEnabled).isFalse()
        val lifecycleContext = getPreferenceLifecycleContext(widget, modePreference)
        modePreference.onCreate(lifecycleContext)

        setColorCorrectionState(enabled = true)
        ShadowLooper.idleMainLooper()

        assertThat(widget.isEnabled).isTrue()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun turnOnColorCorrectionAfterOnDestroy_flagOff_didNotTriggerNotifyChange() {
        setColorCorrectionState(enabled = false)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        assertThat(widget.isEnabled).isFalse()
        val lifecycleContext = getPreferenceLifecycleContext(widget, modePreference)
        modePreference.onCreate(lifecycleContext)
        modePreference.onDestroy(lifecycleContext)

        setColorCorrectionState(enabled = true)
        ShadowLooper.idleMainLooper()

        verify(lifecycleContext, never()).notifyPreferenceChange(any())
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun turnOnColorCorrectionAfterOnDestroy_flagOn_didNotTriggerNotifyChange() {
        setColorCorrectionState(enabled = false)
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        val widget =
            modePreference.createAndBindWidget<SelectorWithWidgetPreference>(appContext).apply {
                inflateViewHolder()
            }
        // Keeps enabled when color correction is off
        assertThat(widget.isEnabled).isTrue()
        val lifecycleContext = getPreferenceLifecycleContext(widget, modePreference)
        modePreference.onCreate(lifecycleContext)
        modePreference.onDestroy(lifecycleContext)

        setColorCorrectionState(enabled = true)
        ShadowLooper.idleMainLooper()

        verify(lifecycleContext, never()).notifyPreferenceChange(any())
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun isEnabled_colorCorrectionOff_flagOff_returnFalse() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        setColorCorrectionState(enabled = false)

        assertThat(modePreference.isEnabled(appContext)).isFalse()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun isEnabled_colorCorrectionOn_flagOff_returnTrue() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        setColorCorrectionState(enabled = true)

        assertThat(modePreference.isEnabled(appContext)).isTrue()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun isEnabled_colorCorrectionOff_flagOn_returnsTrue() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)
        setColorCorrectionState(enabled = false)

        assertThat(modePreference.isEnabled(appContext)).isTrue()
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun deuteranomalyModePreference_flagOff_verifyKeyTitleSummary() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_deuteranomaly")
        assertThat(modePreference.title).isEqualTo(R.string.daltonizer_mode_deuteranomaly_title)
        assertThat(modePreference.summary).isEqualTo(R.string.daltonizer_mode_deuteranomaly_summary)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun deuteranomalyModePreference_flagOn_verifyKeyTitleSummary() {
        val modePreference = DeuteranomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_deuteranomaly")
        assertThat(modePreference.title).isEqualTo(R.string.color_correction_deuteranomaly_title)
        assertThat(modePreference.summary)
            .isEqualTo(R.string.color_correction_deuteranomaly_summary)
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun protanomalyModePreference_flagOff_verifyKeyTitleSummary() {
        val modePreference = ProtanomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_protanomaly")
        assertThat(modePreference.title).isEqualTo(R.string.daltonizer_mode_protanomaly_title)
        assertThat(modePreference.summary).isEqualTo(R.string.daltonizer_mode_protanomaly_summary)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun protanomalyModePreference_flagOn_verifyKeyTitleSummary() {
        val modePreference = ProtanomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_protanomaly")
        assertThat(modePreference.title).isEqualTo(R.string.color_correction_protanomaly_title)
        assertThat(modePreference.summary).isEqualTo(R.string.color_correction_protanomaly_summary)
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun tritanomalyModePreference_flagOff_verifyKeyTitleSummary() {
        val modePreference = TritanomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_tritanomaly")
        assertThat(modePreference.title).isEqualTo(R.string.daltonizer_mode_tritanomaly_title)
        assertThat(modePreference.summary).isEqualTo(R.string.daltonizer_mode_tritanomaly_summary)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun tritanomalyModePreference_flagOn_verifyKeyTitleSummary() {
        val modePreference = TritanomalyModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_tritanomaly")
        assertThat(modePreference.title).isEqualTo(R.string.color_correction_tritanomaly_title)
        assertThat(modePreference.summary).isEqualTo(R.string.color_correction_tritanomaly_summary)
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun grayscaleModePreference_flagOff_verifyKeyTitle() {
        val modePreference = GrayscaleModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_grayscale")
        assertThat(modePreference.title).isEqualTo(R.string.daltonizer_mode_grayscale_title)
        assertThat(modePreference.summary).isEqualTo(0)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun grayscaleModePreference_flagOn_verifyKeyTitleSummary() {
        val modePreference = GrayscaleModePreference(colorCorrectionModeDataStore)

        assertThat(modePreference.key).isEqualTo("daltonizer_mode_grayscale")
        assertThat(modePreference.title).isEqualTo(R.string.color_correction_grayscale_title)
        assertThat(modePreference.summary).isEqualTo(R.string.color_correction_grayscale_summary)
    }

    private fun setColorCorrectionState(enabled: Boolean) {
        SettingsSecureStore.get(appContext)
            .setBoolean(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED, enabled)
    }

    private fun getPreferenceLifecycleContext(
        preference: SelectorWithWidgetPreference,
        metadata: ModePreference,
    ): PreferenceLifecycleContext {
        return mock {
            on { notifyPreferenceChange(preference.key) }
                .then { metadata.bind(preference, metadata) }
        }
    }
}
