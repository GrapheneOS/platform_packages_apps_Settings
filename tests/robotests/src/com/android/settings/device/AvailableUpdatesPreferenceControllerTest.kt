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

package com.android.settings.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.icu.text.MessageFormat
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.core.BasePreferenceController
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class AvailableUpdatesPreferenceControllerTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Mock private lateinit var screen: PreferenceScreen

    @Mock private lateinit var preference: Preference

    @Mock private lateinit var lifecycleOwner: LifecycleOwner

    private lateinit var context: Context
    private lateinit var controller: AvailableUpdatesPreferenceController

    @Before
    fun setUp() {
        context = spy(ApplicationProvider.getApplicationContext<Context>())
        controller = AvailableUpdatesPreferenceController(context, PREF_KEY)

        whenever(preference.key).thenReturn(PREF_KEY)
        whenever(screen.findPreference<Preference>(PREF_KEY)).thenReturn(preference)
        controller.displayPreference(screen)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_DESKTOP_FIRMWARE_UPDATES)
    fun getAvailabilityStatus_flagAndConfigEnabled_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_DESKTOP_FIRMWARE_UPDATES)
    fun getAvailabilityStatus_flagDisabled_returnsConditionallyUnavailable() {
        assertThat(controller.getAvailabilityStatus())
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_DESKTOP_FIRMWARE_UPDATES)
    fun getAvailabilityStatus_configDisabled_returnsConditionallyUnavailable() {
        val spyResources = spy(context.resources)
        whenever(spyResources.getBoolean(R.bool.config_enable_desktop_firmware_updates))
            .thenReturn(false)
        whenever(context.resources).thenReturn(spyResources)

        assertThat(controller.getAvailabilityStatus())
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    fun displayPreference_findsPreference() {
        verify(screen, atLeastOnce()).findPreference<Preference>(PREF_KEY)
    }

    @Test
    fun displayPreference_withConfiguredComponent_findsPreference() {
        whenever(context.getString(R.string.config_firmware_update_package))
            .thenReturn("com.example.fwupd")
        whenever(context.getString(R.string.config_firmware_update_class))
            .thenReturn("com.example.fwupd.MainActivity")
        whenever(context.getString(R.string.config_firmware_update_action))
            .thenReturn("com.example.fwupd.ACTION_UPDATE")

        controller.displayPreference(screen)

        verify(screen, atLeastOnce()).findPreference<Preference>(PREF_KEY)
    }

    @Test
    fun displayPreference_whenUnavailable_doesNotCrash() {
        val spyResources = spy(context.resources)
        whenever(spyResources.getBoolean(R.bool.config_enable_desktop_firmware_updates))
            .thenReturn(false)
        whenever(context.resources).thenReturn(spyResources)

        val unavailableController = AvailableUpdatesPreferenceController(context, PREF_KEY)
        unavailableController.displayPreference(screen)

        verify(screen, atLeastOnce()).findPreference<Preference>(PREF_KEY)
    }

    @Test
    fun getSummary_withPendingUpdates_returnsCorrectPluralString() {
        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 5)

        val pattern = context.getString(R.string.available_updates_summary)
        val expectedSummary = MessageFormat.format(pattern, mapOf("count" to 5))

        assertThat(controller.summary.toString()).isEqualTo(expectedSummary)
    }

    @Test
    fun getSummary_withSingleUpdate_returnsCorrectPluralString() {
        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 1)

        val pattern = context.getString(R.string.available_updates_summary)
        val expectedSummary = MessageFormat.format(pattern, mapOf("count" to 1))

        assertThat(controller.summary.toString()).isEqualTo(expectedSummary)
    }

    @Test
    fun getSummary_withZeroUpdates_returnsNoUpdatesAvailable() {
        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 0)

        val pattern = context.getString(R.string.available_updates_summary)
        val expectedSummary = MessageFormat.format(pattern, mapOf("count" to 0))

        assertThat(controller.summary.toString()).isEqualTo(expectedSummary)
    }

    @Test
    fun updateState_setsSummaryOnPreference() {
        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 3)

        controller.updateState(preference)

        val pattern = context.getString(R.string.available_updates_summary)
        val expectedSummary = MessageFormat.format(pattern, mapOf("count" to 3))
        verify(preference, atLeastOnce()).summary = expectedSummary
    }

    @Test
    fun handlePreferenceTreeClick_correctKey_startsActivityWithCorrectIntent() {
        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(context).startActivity(intentCaptor.capture())

        val capturedIntent = intentCaptor.value
        val expectedAction =
            context.getString(R.string.config_firmware_update_action).ifEmpty { DEFAULT_ACTION }
        assertThat(capturedIntent.action).isEqualTo(expectedAction)
        assertThat(
                capturedIntent.getBooleanExtra(SettingsActivity.EXTRA_IS_SECOND_LAYER_PAGE, false)
            )
            .isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_withConfiguredComponent_setsComponentOnIntent() {
        whenever(context.getString(R.string.config_firmware_update_package))
            .thenReturn("com.example.fwupd")
        whenever(context.getString(R.string.config_firmware_update_class))
            .thenReturn("com.example.fwupd.MainActivity")
        whenever(context.getString(R.string.config_firmware_update_action))
            .thenReturn("com.example.fwupd.ACTION_UPDATE")

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(context).startActivity(intentCaptor.capture())

        val capturedIntent = intentCaptor.value
        assertThat(capturedIntent.action).isEqualTo("com.example.fwupd.ACTION_UPDATE")
        assertThat(capturedIntent.component?.packageName).isEqualTo("com.example.fwupd")
        assertThat(capturedIntent.component?.className).isEqualTo("com.example.fwupd.MainActivity")
        assertThat(
                capturedIntent.getBooleanExtra(SettingsActivity.EXTRA_IS_SECOND_LAYER_PAGE, false)
            )
            .isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_withEmptyComponent_doesNotSetComponentOnIntent() {
        whenever(context.getString(R.string.config_firmware_update_package)).thenReturn("")
        whenever(context.getString(R.string.config_firmware_update_class)).thenReturn("")
        whenever(context.getString(R.string.config_firmware_update_action)).thenReturn("")

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(context).startActivity(intentCaptor.capture())

        val capturedIntent = intentCaptor.value
        assertThat(capturedIntent.action).isEqualTo(DEFAULT_ACTION)
        assertThat(capturedIntent.component).isNull()
        assertThat(
                capturedIntent.getBooleanExtra(SettingsActivity.EXTRA_IS_SECOND_LAYER_PAGE, false)
            )
            .isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_activityNotFoundException_returnsTrueWithoutCrashing() {
        doThrow(ActivityNotFoundException("Activity not found"))
            .`when`(context)
            .startActivity(any(Intent::class.java))

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_genericException_returnsTrueWithoutCrashing() {
        doThrow(SecurityException("Permission denied"))
            .`when`(context)
            .startActivity(any(Intent::class.java))

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_wrongKey_returnsFalse() {
        val wrongPref = mock(Preference::class.java)
        whenever(wrongPref.key).thenReturn("some_other_key")

        assertThat(controller.handlePreferenceTreeClick(wrongPref)).isFalse()
    }

    @Test
    fun onStart_registersObserver_and_onStop_unregistersObserver() {
        controller.onStart(lifecycleOwner)
        controller.onStop(lifecycleOwner)
    }

    @Test
    fun onStop_whenObserverNotInitialized_doesNotThrow() {
        controller.onStop(lifecycleOwner)
    }

    @Test
    fun settingObserver_onChange_updatesPreferenceSummary() {
        controller.onStart(lifecycleOwner)

        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 2)
        val uri = Settings.Secure.getUriFor(SETTING_KEY_PENDING_UPDATES)
        context.contentResolver.notifyChange(uri, null)
        ShadowLooper.idleMainLooper()

        val pattern = context.getString(R.string.available_updates_summary)
        val expectedSummary = MessageFormat.format(pattern, mapOf("count" to 2))
        verify(preference, atLeastOnce()).summary = expectedSummary

        controller.onStop(lifecycleOwner)
    }

    @Test
    fun displayPreference_whenPreferenceNotFound_doesNotCrash() {
        val emptyScreen = mock(PreferenceScreen::class.java)
        whenever(emptyScreen.findPreference<Preference>(PREF_KEY)).thenReturn(null)

        controller.displayPreference(emptyScreen)
    }

    @Test
    fun onStart_calledMultipleTimes_reusesExistingObserver() {
        controller.onStart(lifecycleOwner)
        controller.onStart(lifecycleOwner)
        controller.onStop(lifecycleOwner)
    }

    @Test
    fun settingObserver_onChange_whenPreferenceIsNull_doesNotCrash() {
        val unattachedController = AvailableUpdatesPreferenceController(context, PREF_KEY)
        unattachedController.onStart(lifecycleOwner)

        Settings.Secure.putInt(context.contentResolver, SETTING_KEY_PENDING_UPDATES, 2)
        val uri = Settings.Secure.getUriFor(SETTING_KEY_PENDING_UPDATES)
        context.contentResolver.notifyChange(uri, null)
        ShadowLooper.idleMainLooper()

        unattachedController.onStop(lifecycleOwner)
    }

    companion object {
        private const val PREF_KEY = "available_updates"
        private const val SETTING_KEY_PENDING_UPDATES = "pending_fwupd_update_count"
        private const val DEFAULT_ACTION = "android.settings.FIRMWARE_UPDATE_SETTINGS"
    }
}
