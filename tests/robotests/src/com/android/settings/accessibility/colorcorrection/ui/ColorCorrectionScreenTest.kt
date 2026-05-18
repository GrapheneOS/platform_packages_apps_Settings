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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.graphics.surfaceflinger.flags.Flags
import com.android.settings.R
import com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY
import com.android.settings.accessibility.ToggleDaltonizerPreferenceFragment
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.R as SettingsLibR
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceMetadata
import com.google.common.truth.Truth.assertThat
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
    @EnableFlags(Flags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_shownAsContainer_promptStatusUnknown_doesNotChange() {
        val unknown = Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
        verifyOnResume(
            screenKey = preferenceScreenCreator.key,
            initialPromptStatus = unknown,
            expectedPromptStatus = unknown,
        )
    }

    @Test
    @EnableFlags(Flags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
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
    @EnableFlags(Flags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun onResume_shownAsEntrypoint_promptStatusShown_doesNotChange() {
        val shown = Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
        verifyOnResume(
            screenKey = "other_screen_key",
            initialPromptStatus = shown,
            expectedPromptStatus = shown,
        )
    }

    @Test
    @DisableFlags(Flags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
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
}
