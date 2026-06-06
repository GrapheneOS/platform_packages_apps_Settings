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

package com.android.settings.accessibility.screenmagnification.ui

import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import com.android.settingslib.metadata.PreferenceLifecycleContext

/**
 * An [InputManager.InputDeviceListener] that notifies preference change with a delay to allow state
 * to update.
 */
class InputDeviceListener(
    private val context: PreferenceLifecycleContext,
    private val key: String,
) : InputManager.InputDeviceListener {

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = Runnable { context.notifyPreferenceChange(key) }

    override fun onInputDeviceAdded(deviceId: Int) {
        postUpdate()
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        postUpdate()
    }

    override fun onInputDeviceChanged(deviceId: Int) {
        postUpdate()
    }

    private fun postUpdate() {
        // Debounce updates to throttle frequent events. This prevents redundant
        // UI refreshes and ensures system states are fully settled before applying changes.
        handler.removeCallbacks(updateRunnable)
        handler.postDelayed(updateRunnable, DELAY_MS)
    }

    /**
     * Cancels any pending updates scheduled on the handler. This should be called when the listener
     * is being stopped or destroyed.
     */
    fun cancelPendingUpdates() {
        handler.removeCallbacks(updateRunnable)
    }

    companion object {
        private const val DELAY_MS = 1000L
    }
}
