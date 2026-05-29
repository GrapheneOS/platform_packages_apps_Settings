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

package com.android.settings.connecteddevice.audiosharing.audiostreams

import android.content.Context
import android.util.Log
import android.view.accessibility.CaptioningManager

/** Controller to manage Live Caption state for Audio Stream Media Control. */
open class AudioStreamCaptionController(context: Context) {

    companion object {
        private const val TAG = "AudioStreamCaptionController"
    }

    interface Callback {
        /** Called when Live Caption state changes. */
        fun onCaptionStateChanged(enabled: Boolean)
    }

    private val captioningManager: CaptioningManager? =
        context.getSystemService(CaptioningManager::class.java)
    private var callback: Callback? = null
    private var captioningListener: CaptioningManager.CaptioningChangeListener? = null

    private var pendingState: Boolean? = null

    /** Returns whether Live Caption is supported on this device. */
    open fun isCaptioningSupported(): Boolean = captioningManager != null

    /** Returns whether Live Caption is currently enabled. */
    open fun isLiveCaptionEnabled(): Boolean {
        val pending = synchronized(this) { pendingState }
        if (pending != null) {
            return pending
        }
        return captioningManager?.isSystemAudioCaptioningEnabled == true
    }

    /** Toggles the Live Caption state. */
    open fun toggleLiveCaption() {
        val manager = captioningManager ?: return
        val pending = synchronized(this) { pendingState }
        val currentState = pending ?: manager.isSystemAudioCaptioningEnabled
        val targetState = !currentState
        synchronized(this) { pendingState = targetState }
        Log.d(
            TAG,
            "toggleLiveCaption: current state is $currentState, setting pending to $targetState",
        )
        manager.isSystemAudioCaptioningEnabled = targetState
    }

    /** Registers a callback to be notified of Live Caption state changes. */
    open fun registerCallback(callback: Callback) {
        this.callback = callback
        if (captioningManager != null && captioningListener == null) {
            captioningListener =
                object : CaptioningManager.CaptioningChangeListener() {
                    override fun onSystemAudioCaptioningChanged(enabled: Boolean) {
                        Log.d(
                            TAG,
                            "onSystemAudioCaptioningChanged: $enabled, pendingState=$pendingState",
                        )
                        synchronized(this@AudioStreamCaptionController) {
                            val pending = pendingState
                            if (pending != null) {
                                if (pending == enabled) {
                                    pendingState = null
                                    this@AudioStreamCaptionController.callback
                                        ?.onCaptionStateChanged(enabled)
                                } else {
                                    Log.d(TAG, "onSystemAudioCaptioningChanged: ignore")
                                }
                            } else {
                                this@AudioStreamCaptionController.callback?.onCaptionStateChanged(
                                    enabled
                                )
                            }
                        }
                    }
                }
            captioningManager.addCaptioningChangeListener(captioningListener!!)
        }
    }

    /** Unregisters the registered callback and listeners. */
    open fun unregisterCallback() {
        this.callback = null
        captioningListener?.let { listener ->
            captioningManager?.removeCaptioningChangeListener(listener)
            captioningListener = null
        }
    }
}
