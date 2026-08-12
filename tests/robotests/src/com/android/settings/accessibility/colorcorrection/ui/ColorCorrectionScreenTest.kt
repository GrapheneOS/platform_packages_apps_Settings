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
import android.os.SystemClock
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.provider.Settings.ACTION_COLOR_CORRECTION_SETTINGS
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager.widget.ViewPager
import com.android.graphics.surfaceflinger.flags.Flags as SurfaceFlingerFlags
import com.android.settings.R
import com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY
import com.android.settings.accessibility.ColorCorrectionSurveyButtonPreference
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
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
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
        // Should contain survey button preference
        assertThat(hierarchy.find(ColorCorrectionSurveyButtonPreference.KEY)).isNotNull()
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
        // Should contain survey button preference
        assertThat(hierarchy.find(ColorCorrectionSurveyButtonPreference.KEY)).isNotNull()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getPreferenceHierarchy_switchOff_flagOn_sliderIsHidden() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)

        val hierarchy: PreferenceHierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        val intensityCategory =
            checkNotNull(hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider)
        assertThat(intensityCategory.isAvailable(appContext)).isFalse()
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
            checkNotNull(hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider)
        assertThat(intensityCategory.isAvailable(appContext)).isFalse()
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
            checkNotNull(hierarchy.find("intensity_category") as? PreferenceAvailabilityProvider)
        assertThat(intensityCategory.isAvailable(appContext)).isTrue()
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
        val intensityCategory =
            checkNotNull(hierarchy.find("intensity_category") as? PreferenceLifecycleProvider)

        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { contentResolver } doReturn appContext.contentResolver
            }

        intensityCategory.onCreate(mockLifecycleContext)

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
        val intensityCategory =
            checkNotNull(hierarchy.find("intensity_category") as? PreferenceLifecycleProvider)

        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { contentResolver } doReturn appContext.contentResolver
            }

        intensityCategory.onCreate(mockLifecycleContext)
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
                on { view } doReturn View(appContext)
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
    @Config(qualifiers = "h800dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOn_subPageNavigation_doesNotDuplicatePinnedHeader() {
        val inflater = LayoutInflater.from(appContext)
        val headerView = inflater.inflate(R.layout.color_correction_preview, null)
        var fragmentView: View? = View(appContext)
        val mockFragment =
            mock<ToggleDaltonizerPreferenceFragment> {
                on { view } doAnswer { fragmentView }
                on { setPinnedHeaderView(R.layout.color_correction_preview) } doAnswer
                    {
                        fragmentView = headerView
                        headerView
                    }
            }
        val mockLifecycleContext = createMockLifecycleContext(mockFragment)

        // first onStart to create the sticky header
        preferenceScreenCreator.onStart(mockLifecycleContext)
        verify(mockFragment).setPinnedHeaderView(R.layout.color_correction_preview)
        clearInvocations(mockFragment)

        // navigate to a sub-page and returning (onStop -> onStart)
        preferenceScreenCreator.onStop(mockLifecycleContext)
        preferenceScreenCreator.onStart(mockLifecycleContext)

        // verify that setPinnedHeaderView was NEVER called again since we already have it.
        verify(mockFragment, never()).setPinnedHeaderView(any<Int>())
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun startsPeeking_flagOn_disablesSettings_alignsPeekingToPreferences() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_CORRECT_DEUTERANOMALY,
            )
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        assertThat(preferenceScreenCreator.setPeeking(appContext, true)).isTrue()

        val newSettingsValue =
            SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
                ?: false
        assertThat(newSettingsValue).isFalse()

        val mainSwitch =
            checkNotNull(
                hierarchy.find(ColorCorrectionMainSwitchPreference.KEY)
                    as? ColorCorrectionMainSwitchPreference
            )
        val slider =
            checkNotNull(
                hierarchy.find(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_SATURATION_LEVEL)
                    as? IntensityPreference
            )
        assertThat(mainSwitch.isPeeking).isTrue()
        assertThat(slider.isPeeking).isTrue()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun startsPeeking_colorCorrectionOff_flagOn_doesNotEnablePeeking() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, false)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_CORRECT_DEUTERANOMALY,
            )
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)

        assertThat(preferenceScreenCreator.setPeeking(appContext, true)).isFalse()

        val newSettingsValue =
            SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
                ?: true
        assertThat(newSettingsValue).isFalse()

        val mainSwitch =
            checkNotNull(
                hierarchy.find(ColorCorrectionMainSwitchPreference.KEY)
                    as? ColorCorrectionMainSwitchPreference
            )
        val slider =
            checkNotNull(
                hierarchy.find(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_SATURATION_LEVEL)
                    as? IntensityPreference
            )
        assertThat(mainSwitch.isPeeking).isFalse()
        assertThat(slider.isPeeking).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun endsPeeking_flagOn_restoresSettings_alignsPeekingToPreferences() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_CORRECT_DEUTERANOMALY,
            )
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        preferenceScreenCreator.setPeeking(appContext, true)

        assertThat(preferenceScreenCreator.setPeeking(appContext, false)).isFalse()

        val newSettingsValue =
            SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
                ?: false
        assertThat(newSettingsValue).isTrue()

        val mainSwitch =
            checkNotNull(
                hierarchy.find(ColorCorrectionMainSwitchPreference.KEY)
                    as? ColorCorrectionMainSwitchPreference
            )
        val slider =
            checkNotNull(
                hierarchy.find(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_SATURATION_LEVEL)
                    as? IntensityPreference
            )
        assertThat(mainSwitch.isPeeking).isFalse()
        assertThat(slider.isPeeking).isFalse()
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStop_isPeeking_flagOn_endsPeekingAndRestoresSettings() {
        val mockCoroutineScope = mock<CoroutineScope>()
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        SettingsSecureStore.get(appContext)
            .setInt(
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                AccessibilityManager.DALTONIZER_CORRECT_DEUTERANOMALY,
            )
        val hierarchy =
            preferenceScreenCreator.getPreferenceHierarchy(appContext, mockCoroutineScope)
        preferenceScreenCreator.setPeeking(appContext, true)

        val mockLifecycleContext = mock<PreferenceLifecycleContext>()
        preferenceScreenCreator.onStop(mockLifecycleContext)

        val newSettingsValue =
            SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
                ?: false
        assertThat(newSettingsValue).isTrue()

        val mainSwitch =
            checkNotNull(
                hierarchy.find(ColorCorrectionMainSwitchPreference.KEY)
                    as? ColorCorrectionMainSwitchPreference
            )
        val slider =
            checkNotNull(
                hierarchy.find(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_SATURATION_LEVEL)
                    as? IntensityPreference
            )
        assertThat(mainSwitch.isPeeking).isFalse()
        assertThat(slider.isPeeking).isFalse()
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
    @Config(qualifiers = "h300dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOn_screenTooShort_setsPeekingCallbackOnInlinePreference() {
        // Use screen height 300dp here to ensure it's too short then the inline pref is used.
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)
        val realInlinePref = ViewPagerPreviewPreference(appContext)
        val mockFragment =
            mock<ToggleDaltonizerPreferenceFragment> {
                on {
                    findPreference<ViewPagerPreviewPreference>(ColorCorrectionPreviewPreference.KEY)
                } doReturn realInlinePref
            }
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { lifecycleOwner } doReturn mockFragment
                on { resources } doReturn appContext.resources
                on { getSystemService(Context.LAYOUT_INFLATER_SERVICE) } doReturn
                    appContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE)
            }

        preferenceScreenCreator.onStart(mockLifecycleContext)

        assertThat(realInlinePref.onPeekingChanged).isNotNull()

        // Trigger peeking changed and verify settings
        realInlinePref.onPeekingChanged!!.invoke(true)
        assertThat(
                SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
            )
            .isFalse()
        realInlinePref.onPeekingChanged!!.invoke(false)
        assertThat(
                SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
            )
            .isTrue()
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

    @Test
    @Config(qualifiers = "h800dp")
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onStart_flagOn_screenTallEnough_setsPeekingCallbackOnStickyHeader() {
        // Use screen height 800dp here to ensure it's tall enough to use the sticky header.
        SettingsSecureStore.get(appContext).setBoolean(ColorCorrectionScreen.SETTING_KEY, true)

        val testHeaderView =
            LayoutInflater.from(appContext).inflate(R.layout.color_correction_preview, null)
        val realViewPager = testHeaderView.findViewById<ViewPager>(R.id.preview_pager)

        val mockFragment =
            mock<ToggleDaltonizerPreferenceFragment> {
                on { view } doReturn View(appContext)
                on { setPinnedHeaderView(R.layout.color_correction_preview) } doReturn
                    testHeaderView
            }
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { lifecycleOwner } doReturn mockFragment
                on { resources } doReturn appContext.resources
                on { getSystemService(Context.LAYOUT_INFLATER_SERVICE) } doReturn
                    appContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE)
                on { getString(any()) } doAnswer
                    { invocation ->
                        appContext.getString(invocation.getArgument(0))
                    }
            }

        preferenceScreenCreator.onStart(mockLifecycleContext)

        // Verify that touch on the view pager triggers peeking changes in settings
        val centerX = realViewPager.width / 2f
        val centerY = realViewPager.height / 2f

        // Force measure and layout to populate real non-zero bounds
        testHeaderView.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        testHeaderView.layout(0, 0, testHeaderView.measuredWidth, testHeaderView.measuredHeight)

        // Trigger the peeking start (long press)
        val downTime = SystemClock.uptimeMillis()
        val downEvent =
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, centerX, centerY, 0)
        realViewPager.dispatchTouchEvent(downEvent)
        downEvent.recycle()
        ShadowLooper.idleMainLooper(
            ViewConfiguration.getLongPressTimeout().toLong(),
            java.util.concurrent.TimeUnit.MILLISECONDS,
        )

        // Verify settings are disabled during peek
        assertThat(
                SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
            )
            .isFalse()

        // Trigger peek end
        val upTime = downTime + ViewConfiguration.getLongPressTimeout()
        val upEvent =
            MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, centerX, centerY, 0)
        realViewPager.dispatchTouchEvent(upEvent)
        upEvent.recycle()
        ShadowLooper.idleMainLooper()

        // Verify settings are restored
        assertThat(
                SettingsSecureStore.get(appContext).getBoolean(ColorCorrectionScreen.SETTING_KEY)
            )
            .isTrue()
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
