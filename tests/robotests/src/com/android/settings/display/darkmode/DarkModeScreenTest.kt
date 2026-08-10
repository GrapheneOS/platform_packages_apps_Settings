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

package com.android.settings.display.darkmode

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.Settings
import com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY
import com.android.settingslib.PrimarySwitchPreference
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.preference.createAndBindWidget
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class DarkModeScreenTest() {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val shadowPowerManager = shadowOf(context.getSystemService(PowerManager::class.java))!!
    private val preferenceScreenCreator = DarkModeScreen(context)

    @After
    fun cleanup() {
        PowerSaveModeObservable.resetInstance()
    }

    @Test
    fun key() {
        assertThat(preferenceScreenCreator.key).isEqualTo(DarkModeScreen.KEY)
    }

    @Test
    fun getTitle() {
        assertThat(preferenceScreenCreator.title).isEqualTo(R.string.dark_ui_mode)
    }

    @Test
    fun getKeywords() {
        assertThat(preferenceScreenCreator.keywords).isEqualTo(R.string.keywords_dark_ui_mode)
    }

    @Test
    fun getHighlightMenuKey() {
        assertThat(preferenceScreenCreator.highlightMenuKey).isEqualTo(R.string.menu_key_display)
    }

    @Test
    fun getMetricsCategory() {
        assertThat(preferenceScreenCreator.metricsCategory)
            .isEqualTo(SettingsEnums.DARK_UI_SETTINGS)
    }

    @Test
    fun isEnabled_isTrue() {
        shadowPowerManager.setIsPowerSaveMode(false)

        assertThat(preferenceScreenCreator.isEnabled(context)).isTrue()
    }

    @Test
    fun isEnabled_PowerSaveTrue_isTrue() {
        shadowPowerManager.setIsPowerSaveMode(true)

        assertThat(preferenceScreenCreator.isEnabled(context)).isTrue()
    }

    @Test
    fun setSwitchEnabled_PowerSaveTrue_isFalse() {
        shadowPowerManager.setIsPowerSaveMode(true)

        val widget = preferenceScreenCreator.createAndBindWidget<PrimarySwitchPreference>(context)
        val metadata =
            object : PreferenceMetadata {
                override val key: String
                    get() = DarkModeScreen.KEY

                override val purpose: Int
                    get() = R.string.dark_ui_mode_purpose
            }
        preferenceScreenCreator.bind(widget, metadata)

        assertThat(widget.isSwitchEnabled()).isFalse()
    }

    @Test
    fun isIndexable_powerSaveModeOff_isTrue() {
        shadowPowerManager.setIsPowerSaveMode(false)

        assertThat(preferenceScreenCreator.isIndexable(context)).isTrue()
    }

    @Test
    fun isIndexable_powerSaveModeOn_isTrue() {
        shadowPowerManager.setIsPowerSaveMode(true)

        assertThat(preferenceScreenCreator.isIndexable(context)).isTrue()
    }

    @Test
    fun onStart_settingChanges_notifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn preferenceScreenCreator.bindingKey
                on { applicationContext } doReturn context
            }
        preferenceScreenCreator.onStart(mockLifecycleContext)

        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        ShadowLooper.idleMainLooper()

        verify(mockLifecycleContext).notifyPreferenceChange(DarkModeScreen.KEY)
    }

    @Test
    fun onStop_settingChanges_doNotNotifyPrefChange() {
        val mockLifecycleContext =
            mock<PreferenceLifecycleContext> {
                on { preferenceScreenKey } doReturn preferenceScreenCreator.bindingKey
                on { applicationContext } doReturn context
            }
        preferenceScreenCreator.onStart(mockLifecycleContext)
        preferenceScreenCreator.onStop(mockLifecycleContext)

        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        ShadowLooper.idleMainLooper()

        verify(mockLifecycleContext, never()).notifyPreferenceChange(DarkModeScreen.KEY)
    }

    @Test
    fun getLaunchIntent_noMetadata_correctActivity() {
        val underTest = preferenceScreenCreator.getLaunchIntent(context, null)!!

        assertThat(underTest.getComponent()?.getClassName())
            .isEqualTo(Settings.DarkThemeSettingsActivity::class.java.getName())
        assertThat(underTest.hasExtra(EXTRA_FRAGMENT_ARG_KEY)).isFalse()
    }

    @Test
    fun getLaunchIntent_metadata_correctActivityWithExtraKey() {
        val underTest =
            preferenceScreenCreator.getLaunchIntent(context, TestMetadata("preference_key", 0))!!

        assertThat(underTest.hasExtra(EXTRA_FRAGMENT_ARG_KEY)).isTrue()
        assertThat(underTest.getStringExtra(EXTRA_FRAGMENT_ARG_KEY)).isEqualTo("preference_key")
    }
}

private data class TestMetadata(override val key: String, override val purpose: Int) :
    PreferenceMetadata
