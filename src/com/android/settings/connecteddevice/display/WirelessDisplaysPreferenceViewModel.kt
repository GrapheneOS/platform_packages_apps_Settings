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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.android.app.displaylib.wireless.data.NoOpWirelessDisplaysRepository
import com.android.app.displaylib.wireless.domain.WirelessDisplaysInteractor
import com.android.app.displaylib.wireless.shared.model.WirelessDisplay
import com.android.app.displaylib.wireless.shared.model.WirelessDisplayConnectionResult
import com.android.app.displaylib.wireless.shared.model.WirelessDisplaysUiType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Centralized ViewModel providing wireless display discovery and connection state management. */
class WirelessDisplaysPreferenceViewModel(
    application: Application,
    private val interactor: WirelessDisplaysInteractor =
        WirelessDisplaysInteractor(NoOpWirelessDisplaysRepository()),
    private val injector: ConnectedDisplayInjector =
        ConnectedDisplayInjector(application.applicationContext),
) : AndroidViewModel(application) {

    data class UiState(val displays: List<WirelessDisplay> = emptyList())

    sealed interface UiEvent {
        data class NavigateToSettings(val displayId: Int) : UiEvent
    }

    val uiState: StateFlow<UiState> =
        interactor.availableWirelessDisplays
            .map { UiState(displays = it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = UiState(),
            )

    private val _event = Channel<UiEvent>(Channel.BUFFERED)
    val event: Flow<UiEvent> = _event.receiveAsFlow()

    private var pendingTargetDisplayId: String? = null

    private val displayListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                val display = injector.displayManager?.getDisplay(displayId) ?: return
                val targetId = pendingTargetDisplayId ?: return
                if (isMatchingWirelessDisplay(display.uniqueId, targetId)) {
                    pendingTargetDisplayId = null
                    viewModelScope.launch { _event.send(UiEvent.NavigateToSettings(displayId)) }
                }
            }

            override fun onDisplayRemoved(displayId: Int) {}

            override fun onDisplayChanged(displayId: Int) {}
        }

    init {
        injector.registerDisplayListener(displayListener)
    }

    override fun onCleared() {
        injector.unregisterDisplayListener(displayListener)
        stopDiscovery()
    }

    /** Starts active scanning when the UI is visible. */
    fun startDiscovery() {
        interactor.registerVisibleUi(WirelessDisplaysUiType.FULL)
    }

    /** Stops active scanning to preserve battery when the UI is hidden. */
    fun stopDiscovery() {
        interactor.unregisterVisibleUi(WirelessDisplaysUiType.FULL)
    }

    fun connectToDisplay(displayId: String) {
        if (interactor.isAnyWirelessDisplayConnecting) {
            return
        }
        pendingTargetDisplayId = displayId
        viewModelScope.launch {
            val result = interactor.connect(displayId)
            if (result is WirelessDisplayConnectionResult.Failure) {
                pendingTargetDisplayId = null
            }
        }
    }

    // LINT.IfChange(is_matching_wireless_display)
    /**
     * Checks whether a display's [uniqueId] matches the target wireless display [targetId].
     *
     * Framework wireless displays format unique IDs as either:
     * - Colon-delimited with targetId as suffix (e.g. `virtual:com.android.systemui:<targetId>`)
     * - Comma-delimited containing targetId (e.g. `wfd:<address>,<targetId>,<extra>`)
     */
    private fun isMatchingWirelessDisplay(uniqueId: String?, targetId: String): Boolean {
        if (uniqueId == null) {
            return false
        }
        return uniqueId.endsWith(":$targetId") || uniqueId.split(",").contains(targetId)
    }
    // LINT.ThenChange(/frameworks/base/services/core/java/com/android/server/display/VirtualDisplayAdapter.java:generate_display_unique_id)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app =
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                WirelessDisplaysPreferenceViewModel(
                    application = app,
                    interactor = WirelessDisplaysInteractor(NoOpWirelessDisplaysRepository()),
                    injector = ConnectedDisplayInjector(app.applicationContext),
                )
            }
        }
    }
}
