/*
 * Copyright 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.connecteddevice.display

import android.app.Application
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemProperties
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display.Mode
import android.view.WindowManager.LARGE_SCREEN_SMALLEST_SCREEN_WIDTH_DP
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.android.settings.R
import com.android.settings.core.instrumentation.SettingsStatsLog
import com.android.settingslib.display.DisplayDensityConfiguration
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ResolutionRefreshRatePreferenceViewModel
@JvmOverloads
constructor(
    application: Application,
    private val displayId: Int,
    val injector: ConnectedDisplayInjector =
        ConnectedDisplayInjector(application.applicationContext),
    private val backgroundDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AndroidViewModel(application) {

    data class UiState(
        val currentActiveMode: Mode,
        val pendingMode: Mode,
        val topResolutionItems: List<ResolutionItem> = emptyList(),
        val moreResolutionItems: List<ResolutionItem> = emptyList(),
        val refreshRateItems: List<RefreshRateItem> = emptyList(),
        val areMoreOptionsExpanded: Boolean = false,
        // `isApplying` covers the state from starting display mode change transaction showing
        // confirmation dialog, and up to dialog being dismissed (mode change confirmed / rejected)
        val isApplying: Boolean = false,
    )

    data class ResolutionItem(val physicalWidth: Int, val physicalHeight: Int)

    data class RefreshRateItem(val modeId: Int, val refreshRate: Float)

    data class ConfirmationDialogEvent(val newMode: Mode, val previousMode: Mode)

    private var allowedModes: Map<Int, Mode> = emptyMap()

    private var peakWidth: Int = 0
    private var peakHeight: Int = 0
    private var peakRefreshRate: Int = 0
    private var currentActivePhysicalDpi = PhysicalDpi(0f, 0f)
    private var currentActivePhysicalWidth: Int = 0
    private var currentActivePhysicalHeight: Int = 0
    private var isRefreshRateSyncEnabled: Boolean = false
    private var allowedResolutions: Set<Point> = emptySet()

    private var pendingTransaction: ModeChangeTransaction? = null

    private val _uiState = MutableLiveData<UiState?>(null)
    val uiState: LiveData<UiState?> = _uiState
    private val _confirmationDialogEvent = MutableLiveData<ConfirmationDialogEvent?>(null)
    val confirmationDialogEvent: LiveData<ConfirmationDialogEvent?> = _confirmationDialogEvent

    private var pendingUpdateJob: Job? = null

    private val displayListener =
        object : ExternalDisplaySettingsConfiguration.DisplayListener() {
            override fun update(updatedDisplayId: Int) {
                if (displayId != updatedDisplayId) return

                pendingUpdateJob?.cancel()
                pendingUpdateJob =
                    viewModelScope.launch {
                        // Offload display fetch
                        val display =
                            withContext(backgroundDispatcher) { injector.getDisplay(displayId) }
                        if (display == null) {
                            // Let reloadData handles null display disconnection to clear UI states
                            reloadData(null)
                            return@launch
                        }

                        if (
                            pendingTransaction?.hasRequestedAndAppliedModeConverged(display) == true
                        ) {
                            pendingTransaction = null
                        }
                        // If a transaction is still pending, skip reloadData to prevent UI
                        // flickering
                        if (pendingTransaction != null) {
                            logDebug(
                                "Display update received but hasn't matched target mode yet. " +
                                    "Skipping UI refresh."
                            )
                            return@launch
                        }
                        // Ignore updating states until confirmation dialog is resolved or if the
                        // user has a pending selection
                        val state = _uiState.value
                        if (
                            _confirmationDialogEvent.value != null ||
                                (state != null &&
                                    state.pendingMode.modeId != state.currentActiveMode.modeId)
                        ) {
                            logDebug(
                                "Ignoring display update event during pending user selection or " +
                                    "confirmation dialog."
                            )
                            return@launch
                        }
                        reloadData(display)
                    }
            }
        }

    /**
     * Mode change request to DisplayManager is async and there is unfortunately no signal or
     * callback to know whether request was succeed or failed. The only indicator is to check
     * whether activeMode is updated to what Settings has requested (updated via onDisplayChange).
     * The problem is onDisplayChange events could also be emitted multiple times during the update,
     * with the stale activeModeId. Therefore, the only way to track the request status is to have a
     * timeout that indicates failure if activeMode hasn't been set to the requested mode change.
     */
    private class ModeChangeTransaction(
        private val targetMode: Mode,
        private val previousMode: Mode,
        scope: CoroutineScope,
        private val onSuccess: (target: Mode, previous: Mode) -> Unit,
        private val onFailure: (target: Mode, previous: Mode, lastSeen: Mode?) -> Unit,
    ) {
        // The last display mode recorded from onDisplayUpdate during this mode change transaction
        private var lastSeenMode: Mode? = null

        // Automatically start the "failure" timer upon creation
        private val timeoutJob =
            scope.launch {
                delay(RESOLVING_MODE_CHANGE_WAIT_TIMEOUT.inWholeMilliseconds)
                onFailure(targetMode, previousMode, lastSeenMode)
            }

        /** Checks if the current display mode matches target mode change */
        fun hasRequestedAndAppliedModeConverged(display: DisplayDevice): Boolean {
            val displayMode = display.mode ?: return false
            lastSeenMode = displayMode

            if (displayMode.modeId == targetMode.modeId) {
                timeoutJob.cancel()
                onSuccess(targetMode, previousMode)
                return true
            }
            return false
        }

        fun cancel() = timeoutJob.cancel()

        private companion object {
            private val RESOLVING_MODE_CHANGE_WAIT_TIMEOUT: Duration = 3.seconds
        }
    }

    init {
        loadFilterConfiguration()
        reloadData()
        injector.registerDisplayListener(displayListener, includeRefreshRateEvents = true)
    }

    override fun onCleared() {
        super.onCleared()
        injector.unregisterDisplayListener(displayListener)
        if (_uiState.value?.isApplying == true) {
            logInfo("User exit settings page during applying, reverting mode change")
            injector.resetUserPreferredDisplayMode(displayId)
        }
        pendingTransaction?.cancel()
        pendingTransaction = null
    }

    private fun reloadData(display: DisplayDevice? = injector.getDisplay(displayId)) {
        val currentActiveMode = display?.mode
        // Display is disconnected, reset state
        if (currentActiveMode == null) {
            // Fragment should close itself if display is not found
            _uiState.value = null
            _confirmationDialogEvent.value = null
            pendingTransaction?.cancel()
            pendingTransaction = null
            return
        }
        currentActivePhysicalWidth = currentActiveMode.physicalWidth
        currentActivePhysicalHeight = currentActiveMode.physicalHeight
        currentActivePhysicalDpi = display.physicalDpi
        val supportedModes = display.supportedModes
        allowedModes =
            (supportedModes.filter { isAllowed(it, supportedModes) } +
                    // Active mode might not be part of supported modes, but might have previously
                    // been set by the system and should still be displayed
                    currentActiveMode)
                .distinctBy { it.modeId }
                .let { filterModesByHdrPreference(it, currentActiveMode) }
                .associateBy { it.modeId }

        logInfo("Currently selected display mode: $currentActiveMode")
        val resolutionGroups =
            allowedModes.values
                .distinctBy { Point(it.physicalWidth, it.physicalHeight) }
                .map { it.toResolutionItem() }
                .sortedWith(
                    compareByDescending<ResolutionItem> { it.physicalWidth }
                        .thenByDescending { it.physicalHeight }
                )

        val moreItems = resolutionGroups.drop(TOP_MODE_RES_MAX_COUNT)
        val previouslyExpanded = _uiState.value?.areMoreOptionsExpanded ?: false
        val shouldExpand =
            previouslyExpanded || moreItems.any { currentActiveMode.hasSameResolutionAs(it) }
        _uiState.value =
            UiState(
                currentActiveMode = currentActiveMode,
                pendingMode = currentActiveMode,
                topResolutionItems = resolutionGroups.take(TOP_MODE_RES_MAX_COUNT),
                moreResolutionItems = moreItems,
                refreshRateItems = buildRefreshRateItems(currentActiveMode),
                areMoreOptionsExpanded = shouldExpand,
            )
    }

    private fun isAllowed(mode: Mode, displaySupportedModes: List<Mode>): Boolean {
        val supportedModesMap = displaySupportedModes.associateBy { it.modeId }
        if (
            isRefreshRateSyncEnabled &&
                (mode.refreshRate < (DEFAULT_LOW_REFRESH_RATE - 1) ||
                    mode.refreshRate > (DEFAULT_LOW_REFRESH_RATE + 1))
        ) {
            logDebug("$mode refresh rate is out of synchronization range")
            return false
        }
        if (peakHeight > 0 && mode.physicalHeight > peakHeight) {
            logDebug("$mode height is above the allowed limit")
            return false
        }
        if (peakWidth > 0 && mode.physicalWidth > peakWidth) {
            logDebug("$mode width is above the allowed limit")
            return false
        }
        val adjXDpi =
            mode.physicalWidth * currentActivePhysicalDpi.dpiX / currentActivePhysicalWidth
        val adjYDpi =
            mode.physicalHeight * currentActivePhysicalDpi.dpiY / currentActivePhysicalHeight

        val densityForMode =
            DisplayDensityConfiguration.calculateBaseDensity(
                adjXDpi,
                adjYDpi,
                mode.physicalWidth,
                mode.physicalHeight,
            )
        if (densityForMode > 0) {
            val widthDp =
                (mode.physicalWidth * DisplayMetrics.DENSITY_DEFAULT.toFloat()) / densityForMode
            if (widthDp < LARGE_SCREEN_SMALLEST_SCREEN_WIDTH_DP) {
                logDebug(
                    "$mode width in dp ($widthDp) is below the allowed limit ($LARGE_SCREEN_SMALLEST_SCREEN_WIDTH_DP)"
                )
                return false
            }
        }
        if (peakRefreshRate > 0 && mode.refreshRate > peakRefreshRate) {
            logDebug("$mode refresh rate is above the allowed limit")
            return false
        }

        // If mode filtering is defined, only modes in the whitelist are allowed.
        if (!skipExternalDisplayResolutionFiltering() && allowedResolutions.isNotEmpty()) {
            // If this is an anisotropic mode, check if its base mode is supported.
            val modeToCheck =
                if ((mode.flags and Mode.FLAG_ANISOTROPY_CORRECTION) != 0) {
                    supportedModesMap[mode.parentModeId]
                } else {
                    mode
                }
            return modeToCheck?.let {
                allowedResolutions.contains(Point(it.physicalWidth, it.physicalHeight))
            } ?: false
        }

        return true
    }

    private fun filterModesByHdrPreference(
        filteredModes: List<Mode>,
        activeMode: Mode,
    ): List<Mode> {
        if (!ConnectedDisplayInjector.isUserPreferredHdrModeEnabled()) return filteredModes

        val hdrPreference = injector.getUserHdrPreference(displayId)
        val hdrModes = filteredModes.filter { it.supportedHdrTypes.isNotEmpty() }

        return filteredModes.filter { mode ->
            if (mode.modeId == activeMode.modeId) {
                return@filter true
            }
            // If the activeMode was initially set to differ with HDR preference (e.g. activeMode
            // supports HDR even though SDR preference is set), then the `activeMode` should be
            // respected, and we ignore its counterpart mode.
            if (
                mode.hasSameResolutionAs(activeMode) &&
                    mode.hasSameRefreshRateAs(activeMode) &&
                    mode.modeId != activeMode.modeId
            ) {
                return@filter false
            }

            if (hdrPreference == DisplayManager.HDR_PREFERENCE_SDR_ONLY) {
                // Note on mode coverage: If HDR-mode splitting is on, HDR-supported modes will
                // always have the SDR counterpart and will still provide full mode change coverage.
                if (mode.supportedHdrTypes.isNotEmpty()) {
                    return@filter false
                }
            } else if (hdrPreference == DisplayManager.HDR_PREFERENCE_HDR_ALLOWED) {
                if (mode.supportedHdrTypes.isEmpty()) {
                    // If this is an SDR mode, check if there's an HDR alternative for the same
                    // res/refresh rate
                    val hasHdrAlternative =
                        hdrModes.any {
                            it.modeId != mode.modeId &&
                                it.hasSameResolutionAs(mode) &&
                                it.hasSameRefreshRateAs(mode)
                        }
                    if (hasHdrAlternative) {
                        return@filter false
                    }
                }
            }
            true
        }
    }

    private fun loadFilterConfiguration() {
        val res = getApplication<Application>().resources
        peakRefreshRate =
            res.getInteger(com.android.internal.R.integer.config_externalDisplayPeakRefreshRate)
        peakWidth = res.getInteger(com.android.internal.R.integer.config_externalDisplayPeakWidth)
        peakHeight = res.getInteger(com.android.internal.R.integer.config_externalDisplayPeakHeight)
        isRefreshRateSyncEnabled =
            res.getBoolean(com.android.internal.R.bool.config_refreshRateSynchronizationEnabled) ||
                (!ConnectedDisplayInjector.isRefreshRateFlagsEnabled())
        val resolutionsArray = res.getIntArray(R.array.config_resolutionsShownOnExternalDisplay)
        allowedResolutions =
            resolutionsArray
                .asSequence()
                .chunked(2)
                .filter { it.size == 2 }
                .map { Point(it[0], it[1]) }
                .toSet()
        logDebug("peakRefreshRate=$peakRefreshRate")
        logDebug("peakWidth=$peakWidth")
        logDebug("peakHeight=$peakHeight")
        logDebug("isRefreshRateSyncEnabled=$isRefreshRateSyncEnabled")
        logDebug("allowedResolutions=$allowedResolutions")
    }

    fun onResolutionSelected(item: ResolutionItem) {
        val currentState = _uiState.value ?: return
        // Pre-select the highest refresh rate for the selected resolution
        val newPendingMode =
            if (currentState.currentActiveMode.hasSameResolutionAs(item)) {
                // If same resolution is selected, choose the currently applied refresh rate instead
                // of selecting the highest one
                currentState.currentActiveMode
            } else {
                allowedModes.values
                    .filter { it.hasSameResolutionAs(item) }
                    .maxByOrNull { it.refreshRate }
            }
        // Selected mode must be coming from allowedModes, and should exist here
        if (newPendingMode == null) {
            logWarn("No supported mode found for resolution item: $item")
            return
        }
        // Ignore state update if modeId is the same
        if (newPendingMode.modeId == currentState.pendingMode.modeId) return

        updateState {
            it.copy(
                pendingMode = newPendingMode,
                refreshRateItems = buildRefreshRateItems(newPendingMode),
            )
        }
    }

    fun onRefreshRateSelected(modeId: Int) {
        val currentState = _uiState.value ?: return
        // Selected mode must be coming from allowedModes, and should exist here
        val newPendingMode = allowedModes[modeId]
        if (newPendingMode == null) {
            logWarn("Mode $modeId not found")
            return
        }
        // Ignore state update if modeId is the same
        if (newPendingMode.modeId == currentState.pendingMode.modeId) return

        updateState { it.copy(pendingMode = newPendingMode) }
    }

    fun onMoreOptionsExpanded() {
        updateState { it.copy(areMoreOptionsExpanded = true) }
    }

    fun onApplyClicked() {
        val currentState = _uiState.value ?: return
        val currentPendingMode = currentState.pendingMode
        val currentActiveMode = currentState.currentActiveMode

        logInfo("Try applying mode: $currentPendingMode")
        updateState { it.copy(isApplying = true) }

        pendingTransaction?.cancel()
        pendingTransaction =
            ModeChangeTransaction(
                currentPendingMode,
                currentActiveMode,
                viewModelScope,
                onSuccess = { target, previous ->
                    logInfo(
                        "Active modeId ${target.modeId} has matched the requested mode change, " +
                            "proceed with confirm dialog"
                    )
                    updateState { it.copy(isApplying = false) }
                    _confirmationDialogEvent.value = ConfirmationDialogEvent(target, previous)
                },
                onFailure = { target, previous, lastSeen ->
                    logWarn(
                        "Active modeId ${lastSeen?.modeId} doesn't match with requested modeId " +
                            "${target.modeId} after timeout (last seen mode: $lastSeen)"
                    )
                    pendingTransaction = null

                    val convergedMode = lastSeen ?: previous
                    if (!allowedModes.containsKey(convergedMode.modeId)) {
                        allowedModes += (convergedMode.modeId to convergedMode)
                    }

                    if (convergedMode.modeId != previous.modeId) {
                        logDebug(
                            "Display converged to a different mode, showing confirmation dialog for: $convergedMode"
                        )
                        _confirmationDialogEvent.value =
                            ConfirmationDialogEvent(convergedMode, previous)
                        updateState {
                            it.copy(
                                isApplying = false,
                                pendingMode = convergedMode,
                                refreshRateItems = buildRefreshRateItems(convergedMode),
                            )
                        }
                    } else {
                        logDebug("Mode didn't change, reverting UI state to: $previous")
                        updateState {
                            it.copy(
                                isApplying = false,
                                pendingMode = previous,
                                refreshRateItems = buildRefreshRateItems(previous),
                            )
                        }
                    }
                },
            )

        injector.setUserPreferredDisplayMode(displayId, currentPendingMode, storeMode = false)
    }

    fun onConfirmationResult(confirmed: Boolean) {
        val event = _confirmationDialogEvent.value ?: return
        val previousMode = event.previousMode
        val newMode = event.newMode
        if (confirmed) {
            logInfo("Mode change confirmed: $newMode")
            injector.setUserPreferredDisplayMode(displayId, newMode, storeMode = true)
            updateState {
                it.copy(pendingMode = newMode, currentActiveMode = newMode, isApplying = false)
            }
            logResolutionChange(newMode)
        } else {
            logInfo("Mode change rejected, reverting to: $previousMode")
            injector.resetUserPreferredDisplayMode(displayId)
            updateState {
                it.copy(
                    pendingMode = previousMode,
                    currentActiveMode = previousMode,
                    refreshRateItems = buildRefreshRateItems(previousMode),
                    isApplying = false,
                )
            }
        }
        _confirmationDialogEvent.value = null
    }

    private fun buildRefreshRateItems(resolutionSelectedMode: Mode): List<RefreshRateItem> {
        return if (isRefreshRateSyncEnabled) {
            listOf(
                RefreshRateItem(resolutionSelectedMode.modeId, resolutionSelectedMode.refreshRate)
            )
        } else {
            // Ensure the selected mode is prioritized over other modes with the same refresh rate
            // during deduplication.
            allowedModes.values
                .filter { it.hasSameResolutionAs(resolutionSelectedMode) }
                .sortedWith(
                    compareByDescending<Mode> { it.getNormalizedRefreshRate() }
                        .thenByDescending { it.modeId == resolutionSelectedMode.modeId }
                        .thenByDescending { it.refreshRate }
                )
                .distinctBy { it.getNormalizedRefreshRate() }
                .map { it.toRefreshRateItem() }
        }
    }

    private fun updateState(updateAction: (UiState) -> UiState) {
        val currentState = _uiState.value ?: return
        _uiState.value = updateAction(currentState)
    }

    private fun logResolutionChange(mode: Mode) {
        val logger = ExternalDisplaySettingsLoggerStore.getLogger(displayId)
        logger.updateResolution(mode.physicalWidth, mode.physicalHeight)
        logger.log(SettingsStatsLog.EXTERNAL_DISPLAY_SETTINGS_CHANGED__SETTING__RESOLUTION)
    }

    private fun logDebug(message: String) {
        Log.d(TAG, "[Display#$displayId] $message")
    }

    private fun logInfo(message: String) {
        Log.i(TAG, "[Display#$displayId] $message")
    }

    private fun logWarn(message: String) {
        Log.w(TAG, "[Display#$displayId] $message")
    }

    companion object {

        @JvmStatic
        fun skipExternalDisplayResolutionFiltering() =
            (Build.IS_USERDEBUG || Build.IS_ENG) &&
                SystemProperties.getBoolean(PROP_SKIP_EXTERNAL_DISPLAY_RESOLUTION_FILTERING, false)

        private fun Mode.toResolutionItem(): ResolutionItem =
            ResolutionItem(this.physicalWidth, this.physicalHeight)

        private fun Mode.toRefreshRateItem(): RefreshRateItem =
            RefreshRateItem(this.modeId, getNormalizedRefreshRate(this.refreshRate))

        private fun Mode.hasSameResolutionAs(other: Mode?): Boolean {
            if (other == null) return false
            return this.physicalWidth == other.physicalWidth &&
                this.physicalHeight == other.physicalHeight
        }

        private fun Mode.hasSameResolutionAs(other: ResolutionItem): Boolean {
            return this.physicalWidth == other.physicalWidth &&
                this.physicalHeight == other.physicalHeight
        }

        private fun Mode.hasSameRefreshRateAs(other: Mode?): Boolean {
            if (other == null) return false
            return this.getNormalizedRefreshRate() == other.getNormalizedRefreshRate()
        }

        private fun Mode.getNormalizedRefreshRate(): Float {
            return getNormalizedRefreshRate(this.refreshRate)
        }

        private fun getNormalizedRefreshRate(refreshRate: Float): Float {
            // Format to 2 decimal places using US locale to ensure it can be parsed back to float.
            return String.format(java.util.Locale.US, "%.2f", refreshRate).toFloat()
        }

        private const val TAG = "ResRefreshRatePref"
        private const val DEFAULT_LOW_REFRESH_RATE = 60
        private const val PROP_SKIP_EXTERNAL_DISPLAY_RESOLUTION_FILTERING =
            "persist.sys.display.skip_resolution_filtering.external"
        const val TOP_MODE_RES_MAX_COUNT = 3
    }
}
