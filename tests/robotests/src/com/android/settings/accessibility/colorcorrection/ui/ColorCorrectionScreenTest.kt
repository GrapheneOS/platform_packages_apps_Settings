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

import android.app.settings.SettingsEnums
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.provider.Settings.ACTION_COLOR_CORRECTION_SETTINGS
import android.view.LayoutInflater
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager.widget.ViewPager
import com.android.graphics.surfaceflinger.flags.Flags as SurfaceFlingerFlags
import com.android.settings.R
import com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY
import com.android.settings.accessibility.ToggleDaltonizerPreferenceFragment
import com.android.settings.accessibility.colorcorrection.data.ColorCorrectionModeDataStore
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.R as SettingsLibR
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceHierarchy
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_UNCATEGORIZED
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class ColorCorrectionScreenTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val preferenceScreenCreator = ColorCorrectionScreen()

    @Before
    fun setUp() {
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)
    }

    @Test
    fun getLaunchIntent_returnColorInversionScreenIntent() {
        val prefKey = "fakePrefKey"
        val mockPrefMetadata = mock<PreferenceMetadata> { on { key } doReturn prefKey }
        val launchIntent = preferenceScreenCreator.getLaunchIntent(appContext, mockPrefMetadata)

        assertThat(launchIntent).isNotNull()
        assertThat(launchIntent.action).isEqualTo(ACTION_COLOR_CORRECTION_SETTINGS)
        assertThat(launchIntent.getStringExtra(EXTRA_FRAGMENT_ARG_KEY)).isEqualTo(prefKey)
    }

    @Test
    fun onCreate_shownAsEntrypoint_settingChanges_notifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn "other_screen_key"
            }

        preferenceScreenCreator.onCreate(mockLifecycleContext)
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        verify(mockLifecycleContext, times(1))
            .notifyPreferenceChange(preferenceScreenCreator.bindingKey)
    }

    @Test
    fun onCreate_shownAsContainer_settingChanges_doNotNotifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn preferenceScreenCreator.key
            }

        preferenceScreenCreator.onCreate(mockLifecycleContext)
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        verify(mockLifecycleContext, never()).notifyPreferenceChange(any())
    }

    @Test
    fun onDestroy_shownAsEntryPoint_settingChanges_doNotNotifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn "other_screen_key"
            }
        preferenceScreenCreator.onCreate(mockLifecycleContext)
        preferenceScreenCreator.onDestroy(mockLifecycleContext)

        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        verify(mockLifecycleContext, never()).notifyPreferenceChange(any())
    }

    @Test
    fun onDestroy_shownAsContainer_settingChanges_doNotNotifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn preferenceScreenCreator.key
            }
        preferenceScreenCreator.onCreate(mockLifecycleContext)
        preferenceScreenCreator.onDestroy(mockLifecycleContext)

        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        verify(mockLifecycleContext, never()).notifyPreferenceChange(any())
    }

    @Test
    fun getSummary_colorInversionOn_verifySummary() {
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo(appContext.getText(R.string.color_inversion_state_on))
    }

    @Test
    fun getSummary_colorInversionOff_verifySummary() {
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo(appContext.getText(R.string.color_inversion_state_off))
    }

    @Test
    fun getTitle_returnCorrectTitle() {
        assertThat(preferenceScreenCreator.title)
            .isEqualTo(SettingsLibR.string.accessibility_display_daltonizer_preference_title)
    }

    @Test
    fun getIcon_returnCorrectIcon() {
        assertThat(preferenceScreenCreator.icon).isEqualTo(R.drawable.ic_daltonizer)
    }

    @Test
    fun getHighlightMenuKey_returnCorrectHighlightMenuKey() {
        assertThat(preferenceScreenCreator.highlightMenuKey)
            .isEqualTo(R.string.menu_key_accessibility)
    }

    @Test
    fun getKeywords_returnCorrectKeywords() {
        assertThat(preferenceScreenCreator.keywords).isEqualTo(R.string.keywords_color_correction)
    }

    @Test
    fun getMetricsCategory_returnCorrectMetricsCategory() {
        assertThat(preferenceScreenCreator.metricsCategory)
            .isEqualTo(SettingsEnums.ACCESSIBILITY_TOGGLE_DALTONIZER)
    }

    @Test
    fun getFragmentClass_returnCorrectFragmentClass() {
        assertThat(preferenceScreenCreator.fragmentClass())
            .isEqualTo(ToggleDaltonizerPreferenceFragment::class.java)
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_shownAsContainer_promptStatusUnknown_doesNotChange() {
        val unknown = Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
        verifyOnResume(
            screenKey = preferenceScreenCreator.key,
            initialPromptStatus = unknown,
            expectedPromptStatus = unknown,
        )
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_shownAsEntrypoint_promptStatusUnknown_setsUnnecessary() {
        verifyOnResume(
            screenKey = "other_screen_key",
            initialPromptStatus =
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            expectedPromptStatus =
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY,
        )
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_shownAsEntrypoint_promptStatusShown_doesNotChange() {
        val shown = Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
        verifyOnResume(
            screenKey = "other_screen_key",
            initialPromptStatus = shown,
            expectedPromptStatus = shown,
        )
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_flagOff_shownAsEntrypoint_promptStatusUnknown_doesNotChange() {
        val unknown = Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
        verifyOnResume(
            screenKey = "other_screen_key",
            initialPromptStatus = unknown,
            expectedPromptStatus = unknown,
        )
    }

    private fun verifyOnResume(
        screenKey: String,
        initialPromptStatus: Int,
        expectedPromptStatus: Int,
    ) {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn screenKey
                on { contentResolver } doReturn appContext.contentResolver
            }
        Settings.Secure.putInt(
            appContext.contentResolver,
            Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
            initialPromptStatus,
        )

        preferenceScreenCreator.onResume(mockLifecycleContext)

        val status =
            Settings.Secure.getInt(
                appContext.contentResolver,
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
            )
        assertThat(status).isEqualTo(expectedPromptStatus)
    }

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_flagOff_containsOriginalPreferences() {
        val mockCoroutineScope = mock<CoroutineScope>()

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        // Should contain old intro and preview preferences
        assertThat(hierarchy.find("top_intro")).isNotNull()
        assertThat(hierarchy.find("daltonizer_preview")).isNotNull()
        // Should contain the flat list of legacy modes directly
        assertThat(hierarchy.find("daltonizer_mode_deuteranomaly")).isNotNull()
        // Should NOT contain the new correction type category wrapper
        assertThat(hierarchy.find("correction_type_category")).isNull()
    }

    @Test
    @Config(qualifiers = "h800dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_flagOn_containsRedesignedPreferences() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 800dp here to ensure it's tall enough to use the sticky header then no inline preference.
        val mockCoroutineScope = mock<CoroutineScope>()

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        // Should NOT contain the old intro or legacy preview
        assertThat(hierarchy.find("top_intro")).isNull()
        assertThat(hierarchy.find("daltonizer_preview")).isNull()
        // Should contain the redesigned categories
        assertThat(hierarchy.find("correction_type_category")).isNotNull()
        assertThat(hierarchy.find("general_categories")).isNotNull()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_switchOff_flagOn_sliderIsHidden() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory =
            hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider

        assertThat(intensityCategory).isNotNull()
        assertThat(intensityCategory!!.isAvailable(appContext)).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_grayscaleMode_flagOn_sliderIsHidden() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_SIMULATE_MONOCHROMACY,
            )

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory =
            hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider

        assertThat(intensityCategory).isNotNull()
        assertThat(intensityCategory!!.isAvailable(appContext)).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_notGrayscaleMode_flagOn_sliderIsVisible() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_CORRECT_DEUTERANOMALY,
            )

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory =
            hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider

        assertThat(intensityCategory).isNotNull()
        assertThat(intensityCategory!!.isAvailable(appContext)).isTrue()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_switchOff_flagOn_modeCircleBecomesEmpty() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)
        val modeStorage = ColorCorrectionModeDataStore(appContext)
        modeStorage.setBoolean("daltonizer_mode_deuteranomaly", true)

        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val deuteranomaly =
            hierarchy.find("daltonizer_mode_deuteranomaly") as? DeuteranomalyModePreference

        assertThat(deuteranomaly).isNotNull()
        // Verify that the circle becomes empty by asserting the wrapped mode storage returns false.
        val isChecked =
            deuteranomaly!!.storage(appContext).getBoolean("daltonizer_mode_deuteranomaly")
        assertThat(isChecked).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_switchOn_flagOn_modeCircleRestoresDatabaseValue() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        val modeStorage = ColorCorrectionModeDataStore(appContext)
        modeStorage.setBoolean("daltonizer_mode_deuteranomaly", true)

        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val deuteranomaly =
            hierarchy.find("daltonizer_mode_deuteranomaly") as? DeuteranomalyModePreference

        assertThat(deuteranomaly).isNotNull()
        // Verify that the circle restores its checkmark by asserting wrapped storage returns true.
        val isChecked =
            deuteranomaly!!.storage(appContext).getBoolean("daltonizer_mode_deuteranomaly")
        assertThat(isChecked).isTrue()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onCreateSliderCategory_flagOn_registersObservers() {
        val mockCoroutineScope = mock<CoroutineScope>()
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory = hierarchy.find("intensity_category") as? PreferenceLifecycleProvider
        assertThat(intensityCategory).isNotNull()

        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { contentResolver } doReturn appContext.contentResolver
            }

        intensityCategory!!.onCreate(mockLifecycleContext)

        // Change the setting
        SettingsSecureStore.get(appContext)
            .setBoolean(ColorCorrectionMainSwitchPreference.KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        // Should trigger the preference change notification
        verify(mockLifecycleContext).notifyPreferenceChange("intensity_category")
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onDestroySliderCategory_flagOn_unregistersObservers() {
        val mockCoroutineScope = mock<CoroutineScope>()
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory = hierarchy.find("intensity_category") as? PreferenceLifecycleProvider
        assertThat(intensityCategory).isNotNull()

        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { contentResolver } doReturn appContext.contentResolver
            }

        intensityCategory!!.onCreate(mockLifecycleContext)
        intensityCategory.onDestroy(mockLifecycleContext)

        // Change the setting
        SettingsSecureStore.get(appContext)
            .setBoolean(ColorCorrectionMainSwitchPreference.KEY, true)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        // Verify that the preference change notification was NOT sent
        verify(mockLifecycleContext, never()).notifyPreferenceChange("intensity_category")
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun sliderCategory_flagOn_availabilityMetadata() {
        val mockCoroutineScope = mock<CoroutineScope>()
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory =
            hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider
        assertThat(intensityCategory).isNotNull()

        assertThat(intensityCategory!!.availabilityDescription)
            .isEqualTo("Dynamic category availability")
        assertThat(intensityCategory.getAvailabilityStability())
            .isEqualTo(PreconditionStability.UNSTABLE)
    }

    @Test
    fun getTags_returnsAppFunctionUncategorized() {
        assertThat(preferenceScreenCreator.tags(appContext))
            .isEqualTo(arrayOf(APP_FUNCTION_UNCATEGORIZED))
    }

    @Test
    @Config(qualifiers = "h300dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_flagOn_screenTooShort_containsPreviewPreference() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 300dp here to ensure it's too short.
        val mockCoroutineScope = mock<CoroutineScope>()

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        assertThat(hierarchy.find("daltonizer_preview")).isNotNull()
    }

    @Test
    @Config(qualifiers = "h800dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_flagOn_screenTallEnough_doesNotContainPreviewPreference() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 800dp here to ensure it's tall enough to use the sticky header.
        val mockCoroutineScope = mock<CoroutineScope>()

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        assertThat(hierarchy.find("daltonizer_preview")).isNull()
    }

    @Test
    @Config(qualifiers = "h800dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOn_screenTallEnough_setsPinnedHeader() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 800dp here to ensure it's tall enough to use the sticky header.
        val inflater = LayoutInflater.from(appContext)
        val headerView = inflater.inflate(R.layout.color_correction_preview, null)
        val mockFragment =
            mock<ToggleDaltonizerPreferenceFragment> {
                on { setPinnedHeaderView(R.layout.color_correction_preview) } doReturn headerView
            }
        val mockLifecycleContext = createMockLifecycleContext(mockFragment)

        preferenceScreenCreator.onStart(mockLifecycleContext)

        verify(mockFragment).setPinnedHeaderView(R.layout.color_correction_preview)
        val viewPager = headerView.findViewById<ViewPager>(R.id.preview_pager)
        assertThat(viewPager).isNotNull()
        assertThat(viewPager.adapter).isNotNull()
    }

    @Test
    @Config(qualifiers = "h300dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOn_screenTooShort_doesNotSetPinnedHeader() {
        // Preview height is 240dp (R.dimen.accessibility_preview_height), so use screen height
        // 300dp here to ensure it's too short to use the sticky header
        val mockFragment = mock<ToggleDaltonizerPreferenceFragment>()
        val mockLifecycleContext = createMockLifecycleContext(mockFragment)

        preferenceScreenCreator.onStart(mockLifecycleContext)

        verify(mockFragment, never()).setPinnedHeaderView(any<Int>())
    }

    @Test
    @Config(qualifiers = "h800dp")
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOff_doesNotSetPinnedHeader() {
        val mockFragment = mock<ToggleDaltonizerPreferenceFragment>()
        val mockLifecycleContext = createMockLifecycleContext(mockFragment)

        preferenceScreenCreator.onStart(mockLifecycleContext)

        verify(mockFragment, never()).setPinnedHeaderView(any<Int>())
    }

    private fun createMockLifecycleContext(
        mockFragment: ToggleDaltonizerPreferenceFragment
    ): PreferenceLifecycleContext {
        return mock<PreferenceLifecycleContext> {
            on { lifecycleOwner } doReturn mockFragment
            on { resources } doReturn appContext.resources
            on { assets } doReturn appContext.assets
            on { theme } doReturn appContext.theme
            on { getSystemService(any()) } doReturn
                appContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE)
        }
    }
}
