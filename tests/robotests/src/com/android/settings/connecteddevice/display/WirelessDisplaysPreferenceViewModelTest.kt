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
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.app.displaylib.wireless.domain.WirelessDisplaysInteractor
import com.android.app.displaylib.wireless.fakes.FakeWirelessDisplaysRepository
import com.android.app.displaylib.wireless.shared.model.WirelessDisplay
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayConnectionStatus
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayType
import com.android.app.displaylib.wireless.shared.model.WirelessDisplaysUiType
import com.google.common.truth.Truth.assertThat
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.whenever

/** Unit tests for [WirelessDisplaysPreferenceViewModel]. */
@RunWith(AndroidJUnit4::class)
class WirelessDisplaysPreferenceViewModelTest {

    private lateinit var application: Application
    private lateinit var fakeRepository: FakeWirelessDisplaysRepository
    private lateinit var interactor: WirelessDisplaysInteractor
    private lateinit var mockInjector: ConnectedDisplayInjector
    private lateinit var mockDisplayManager: DisplayManager
    private lateinit var viewModel: WirelessDisplaysPreferenceViewModel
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
    }

    private fun getRegisteredDisplayListener(): DisplayManager.DisplayListener {
        verify(mockInjector)
            .registerDisplayListener(displayListenerCaptor.capture(), org.mockito.kotlin.any())
        return displayListenerCaptor.firstValue
    }

    @Test
    fun init_registersDisplayListenerAndCollectsDisplays() = runTest {
        val listener = getRegisteredDisplayListener()
        assertThat(listener).isNotNull()

        val job = launch(Dispatchers.Unconfined) { viewModel.uiState.collect() }

        val testDisplays =
            listOf(
                WirelessDisplay(
                    id = "tv_1",
                    name = "Living Room TV",
                    connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                    type = WirelessDisplayType.TV,
                    isSuggested = true,
                )
            )
        fakeRepository.fakeAvailableDisplays = testDisplays

        assertThat(viewModel.uiState.value.displays).isEqualTo(testDisplays)
        job.cancel()
    }

    @Test
    fun startDiscovery_registersFullVisibleUi() {
        viewModel.startDiscovery()

        assertThat(fakeRepository.visibleUiTypes).containsExactly(WirelessDisplaysUiType.FULL)
    }

    @Test
    fun stopDiscovery_unregistersFullVisibleUi() {
        viewModel.startDiscovery()
        assertThat(fakeRepository.visibleUiTypes).containsExactly(WirelessDisplaysUiType.FULL)

        viewModel.stopDiscovery()
        assertThat(fakeRepository.visibleUiTypes).isEmpty()
    }

    @Test
    fun connectToDisplay_whenAlreadyConnecting_ignoresNewAttempt() = runTest {
        val testDisplay =
            WirelessDisplay(
                id = "tv_1",
                name = "Living Room TV",
                connectionStatus = WirelessDisplayConnectionStatus.CONNECTING,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fakeRepository.fakeAvailableDisplays = listOf(testDisplay)

        viewModel.connectToDisplay("tv_2")

        val mockDisplay = mock(Display::class.java)
        whenever(mockDisplay.uniqueId).thenReturn("virtual:com.android.systemui:tv_2")
        whenever(mockDisplayManager.getDisplay(42)).thenReturn(mockDisplay)

        val listener = getRegisteredDisplayListener()
        listener.onDisplayAdded(42)

        val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
        val job =
            launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }
        assertThat(emittedEvents).isEmpty()
        job.cancel()
    }

    @Test
    fun connectToDisplay_whenConnectFails_doesNotEmitEvent() = runTest {
        val testDisplay =
            WirelessDisplay(
                id = "tv_1",
                name = "Living Room TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fakeRepository.fakeAvailableDisplays = listOf(testDisplay)
        fakeRepository.forceConnectionFailures = true

        val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
        val job =
            launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }

        viewModel.connectToDisplay("tv_1")

        assertThat(emittedEvents).isEmpty()
        job.cancel()
    }

    @Test
    fun displayListener_onDisplayAdded_whenUniqueIdMatches_emitsNavigateToSettingsEvent() =
        runTest {
            val targetDisplayId = "tv_123"
            val testDisplay =
                WirelessDisplay(
                    id = targetDisplayId,
                    name = "Living Room TV",
                    connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                    type = WirelessDisplayType.TV,
                    isSuggested = true,
                )
            fakeRepository.fakeAvailableDisplays = listOf(testDisplay)

            val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
            val job =
                launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }

            viewModel.connectToDisplay(targetDisplayId)

            val mockDisplay = mock(Display::class.java)
            whenever(mockDisplay.uniqueId)
                .thenReturn("virtual:com.android.systemui:$targetDisplayId")
            whenever(mockDisplayManager.getDisplay(42)).thenReturn(mockDisplay)

            val listener = getRegisteredDisplayListener()
            listener.onDisplayAdded(42)

            assertThat(emittedEvents)
                .containsExactly(WirelessDisplaysPreferenceViewModel.UiEvent.NavigateToSettings(42))
            job.cancel()
        }

    @Test
    fun displayListener_onDisplayAdded_whenUniqueIdHasCommaDelimitedTargetId_emitsEvent() =
        runTest {
            val targetDisplayId = "tv_123"
            val testDisplay =
                WirelessDisplay(
                    id = targetDisplayId,
                    name = "Living Room TV",
                    connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                    type = WirelessDisplayType.TV,
                    isSuggested = true,
                )
            fakeRepository.fakeAvailableDisplays = listOf(testDisplay)

            val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
            val job =
                launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }

            viewModel.connectToDisplay(targetDisplayId)

            val mockDisplay = mock(Display::class.java)
            whenever(mockDisplay.uniqueId)
                .thenReturn("virtual:com.android.systemui,1000,$targetDisplayId,1")
            whenever(mockDisplayManager.getDisplay(42)).thenReturn(mockDisplay)

            val listener = getRegisteredDisplayListener()
            listener.onDisplayAdded(42)

            assertThat(emittedEvents)
                .containsExactly(WirelessDisplaysPreferenceViewModel.UiEvent.NavigateToSettings(42))
            job.cancel()
        }

    @Test
    fun displayListener_onDisplayAdded_whenUniqueIdContainsTargetIdAsSubstringOnly_doesNotMatch() =
        runTest {
            val targetDisplayId = "tv_123"
            val testDisplay =
                WirelessDisplay(
                    id = targetDisplayId,
                    name = "Living Room TV",
                    connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                    type = WirelessDisplayType.TV,
                    isSuggested = true,
                )
            fakeRepository.fakeAvailableDisplays = listOf(testDisplay)

            val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
            val job =
                launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }

            viewModel.connectToDisplay(targetDisplayId)

            val mockDisplay = mock(Display::class.java)
            // Package name contains tv_123 as substring, but target ID is actually different_tv
            whenever(mockDisplay.uniqueId).thenReturn("virtual:com.android.tv_123_app:different_tv")
            whenever(mockDisplayManager.getDisplay(42)).thenReturn(mockDisplay)

            val listener = getRegisteredDisplayListener()
            listener.onDisplayAdded(42)

            assertThat(emittedEvents).isEmpty()
            job.cancel()
        }

    @Test
    fun displayListener_onDisplayAdded_whenUniqueIdDoesNotMatch_doesNothing() = runTest {
        val targetDisplayId = "tv_123"
        val testDisplay =
            WirelessDisplay(
                id = targetDisplayId,
                name = "Living Room TV",
                connectionStatus = WirelessDisplayConnectionStatus.DISCONNECTED,
                type = WirelessDisplayType.TV,
                isSuggested = true,
            )
        fakeRepository.fakeAvailableDisplays = listOf(testDisplay)

        val emittedEvents = mutableListOf<WirelessDisplaysPreferenceViewModel.UiEvent>()
        val job =
            launch(Dispatchers.Unconfined) { viewModel.event.collect { emittedEvents.add(it) } }

        viewModel.connectToDisplay(targetDisplayId)

        val mockDisplay = mock(Display::class.java)
        whenever(mockDisplay.uniqueId).thenReturn("virtual:com.android.systemui:different_tv")
        whenever(mockDisplayManager.getDisplay(42)).thenReturn(mockDisplay)

        val listener = getRegisteredDisplayListener()
        listener.onDisplayAdded(42)

        assertThat(emittedEvents).isEmpty()
        job.cancel()
    }

    @Test
    fun onCleared_unregistersDisplayListenerAndStopsDiscovery() {
        val viewModelStore = ViewModelStore()
        val provider =
            ViewModelProvider(
                viewModelStore,
                viewModelFactory {
                    initializer { this@WirelessDisplaysPreferenceViewModelTest.viewModel }
                },
            )
        provider[WirelessDisplaysPreferenceViewModel::class.java]

        viewModel.startDiscovery()
        assertThat(fakeRepository.visibleUiTypes).containsExactly(WirelessDisplaysUiType.FULL)

        val listener = getRegisteredDisplayListener()
        viewModelStore.clear()

        verify(mockInjector).unregisterDisplayListener(listener)
        assertThat(fakeRepository.visibleUiTypes).isEmpty()
    }
}
