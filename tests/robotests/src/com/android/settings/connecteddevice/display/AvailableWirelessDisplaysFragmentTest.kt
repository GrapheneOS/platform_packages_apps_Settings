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

import android.app.Application
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.app.displaylib.wireless.domain.WirelessDisplaysInteractor
import com.android.app.displaylib.wireless.fakes.FakeWirelessDisplaysRepository
import com.android.app.displaylib.wireless.shared.model.WirelessDisplay
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayConnectionStatus
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayType
import com.android.app.displaylib.wireless.shared.model.WirelessDisplaysUiType
import com.android.settings.Settings
import com.android.settings.SettingsActivity
import com.google.common.truth.Truth.assertThat
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class AvailableWirelessDisplaysFragmentTest {

    @get:Rule
    val activityScenarioRule = ActivityScenarioRule(Settings.TestingSettingsActivity::class.java)

    private lateinit var application: Application
    private lateinit var fakeRepository: FakeWirelessDisplaysRepository
    private lateinit var interactor: WirelessDisplaysInteractor
    private lateinit var mockInjector: ConnectedDisplayInjector
    private lateinit var mockDisplayManager: DisplayManager
    private lateinit var viewModel: WirelessDisplaysPreferenceViewModel
    private lateinit var fragment: AvailableWirelessDisplaysFragment
    private lateinit var activity: Settings.TestingSettingsActivity
    private val displayListenerCaptor = argumentCaptor<DisplayManager.DisplayListener>()

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        mockDisplayManager = mock(DisplayManager::class.java)
        val mockContext = spy(application)
        whenever(mockContext.getSystemService(DisplayManager::class.java))
            .thenReturn(mockDisplayManager)
        mockInjector = spy(ConnectedDisplayInjector(mockContext))

        fakeRepository =
            FakeWirelessDisplaysRepository(
                coroutineScope = CoroutineScope(Dispatchers.Unconfined),
                devices = emptyList(),
                activeScanDelay = Duration.ZERO,
                connectionDelay = Duration.ZERO,
            )
        interactor = WirelessDisplaysInteractor(fakeRepository)

        viewModel =
            WirelessDisplaysPreferenceViewModel(
                application = application,
                interactor = interactor,
                injector = mockInjector,
            )

        fragment =
            AvailableWirelessDisplaysFragment().apply {
                testFactory = viewModelFactory {
                    initializer { this@AvailableWirelessDisplaysFragmentTest.viewModel }
                }
            }
        activityScenarioRule.scenario.onActivity { act ->
            activity = act as Settings.TestingSettingsActivity
            activity.supportFragmentManager.beginTransaction().add(fragment, "testTag").commitNow()
        }
    }

    @Test
    fun onStart_startsDiscovery() {
        assertThat(fakeRepository.visibleUiTypes).containsExactly(WirelessDisplaysUiType.FULL)
    }

    @Test
    fun onStop_stopsDiscovery() {
        fragment.onStop()

        assertThat(fakeRepository.visibleUiTypes).isEmpty()
    }

    @Test
    fun showsPlaceholderPreferenceWhenNoDisplays() {
        val placeholder =
            checkNotNull(
                fragment.preferenceScreen.findPreference<Preference>(
                    AvailableWirelessDisplaysFragment.KEY_NO_AVAILABLE_DISPLAYS_PLACEHOLDER
                )
            )
        assertThat(placeholder.isVisible).isTrue()

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        assertThat(category.isVisible).isFalse()
    }

    @Test
    fun hidesPlaceholderAndShowsDisplaysWhenListNotEmpty() {
        val testDisplay =
            WirelessDisplay(
                id = "test_id",
                name = "Test TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )

        fragment.updateDisplayPreferences(listOf(testDisplay))

        val placeholder =
            checkNotNull(
                fragment.preferenceScreen.findPreference<Preference>(
                    AvailableWirelessDisplaysFragment.KEY_NO_AVAILABLE_DISPLAYS_PLACEHOLDER
                )
            )
        assertThat(placeholder.isVisible).isFalse()

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        assertThat(category.isVisible).isTrue()

        val displayPref =
            checkNotNull(category.findPreference<Preference>("wireless_display_test_id"))
        assertThat(displayPref.title).isEqualTo("Test TV")
        assertThat(displayPref.summary.toString()).isEqualTo("Available")
    }

    @Test
    fun showsAvailableStatusWhenDisplayIsDisconnected() {
        val testDisplay =
            WirelessDisplay(
                id = "test_id",
                name = "Test TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )

        fragment.updateDisplayPreferences(listOf(testDisplay))

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        val displayPref =
            checkNotNull(category.findPreference<Preference>("wireless_display_test_id"))
        assertThat(displayPref.summary.toString()).isEqualTo("Available")
    }

    @Test
    fun updatesPreferenceTitleWhenDisplayNameChanges() {
        val initialDisplay =
            WirelessDisplay(
                id = "test_id",
                name = "Initial Name",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fragment.updateDisplayPreferences(listOf(initialDisplay))

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        val displayPref =
            checkNotNull(category.findPreference<Preference>("wireless_display_test_id"))
        assertThat(displayPref.title).isEqualTo("Initial Name")

        val updatedDisplay = initialDisplay.copy(name = "Updated Name")
        fragment.updateDisplayPreferences(listOf(updatedDisplay))

        assertThat(displayPref.title).isEqualTo("Updated Name")
    }

    @Test
    fun disablesPreferenceWhenDisplayIsConnecting() {
        val connectingDisplay =
            WirelessDisplay(
                id = "test_id",
                name = "Test TV",
                connectionStatus = WirelessDisplayConnectionStatus.CONNECTING,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fragment.updateDisplayPreferences(listOf(connectingDisplay))

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        val displayPref =
            checkNotNull(category.findPreference<Preference>("wireless_display_test_id"))
        assertThat(displayPref.isEnabled).isFalse()
        assertThat(displayPref.summary.toString()).isEqualTo("Connecting")
    }

    @Test
    fun clickingDisplayPreference_initiatesConnection() {
        val testDisplay =
            WirelessDisplay(
                id = "test_id",
                name = "Test TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fakeRepository.fakeAvailableDisplays = listOf(testDisplay)
        fragment.updateDisplayPreferences(listOf(testDisplay))

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        val displayPref =
            checkNotNull(category.findPreference<Preference>("wireless_display_test_id"))

        displayPref.performClick()

        assertThat(
                fakeRepository.availableWirelessDisplays.value
                    .find { it.id == "test_id" }
                    ?.connectionStatus
            )
            .isNotEqualTo(WirelessDisplayConnectionStatus.DISCONNECTED)
    }

    @Test
    fun removesStalePreferencesWhenDisplaysAreRemoved() {
        val display1 =
            WirelessDisplay(
                id = "tv_1",
                name = "TV 1",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        val display2 =
            WirelessDisplay(
                id = "tv_2",
                name = "TV 2",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fragment.updateDisplayPreferences(listOf(display1, display2))

        val category =
            checkNotNull(
                fragment.preferenceScreen.findPreference<PreferenceCategory>(
                    AvailableWirelessDisplaysFragment.KEY_AVAILABLE_DISPLAYS_CATEGORY
                )
            )
        assertThat(category.preferenceCount).isEqualTo(2)

        fragment.updateDisplayPreferences(listOf(display1))

        assertThat(category.preferenceCount).isEqualTo(1)
        assertThat(category.findPreference<Preference>("wireless_display_tv_1")).isNotNull()
        assertThat(category.findPreference<Preference>("wireless_display_tv_2")).isNull()
    }

    @Test
    fun onNavigateToSettings_launchesSettingsAndFinishesActivity() {
        val testDisplayId = 1
        val targetDisplayId = "test_tv"
        val testDisplay =
            WirelessDisplay(
                id = targetDisplayId,
                name = "Test TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fakeRepository.fakeAvailableDisplays = listOf(testDisplay)
        viewModel.connectToDisplay(targetDisplayId)

        val mockDisplay = mock(Display::class.java)
        whenever(mockDisplay.uniqueId).thenReturn("virtual:com.android.systemui:$targetDisplayId")
        whenever(mockDisplayManager.getDisplay(testDisplayId)).thenReturn(mockDisplay)

        getRegisteredDisplayListener().onDisplayAdded(testDisplayId)
        ShadowLooper.idleMainLooper()

        val startedIntent: Intent? = shadowOf(activity).nextStartedActivity
        assertThat(startedIntent).isNotNull()
        assertThat(startedIntent?.getStringExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT))
            .isEqualTo(TabbedDisplayPreferenceFragment::class.java.name)
        val args = startedIntent?.getBundleExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS)
        assertThat(args?.getInt(ExternalDisplaySettingsConfiguration.DISPLAY_ID_ARG))
            .isEqualTo(testDisplayId)
        assertThat(activity.isFinishing).isTrue()
    }

    private fun getRegisteredDisplayListener(): DisplayManager.DisplayListener {
        verify(mockInjector).registerDisplayListener(displayListenerCaptor.capture(), any())
        return displayListenerCaptor.firstValue
    }
}
