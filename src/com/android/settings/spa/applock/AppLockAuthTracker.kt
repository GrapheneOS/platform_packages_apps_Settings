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

package com.android.settings.spa.applock

import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.settings.safetycenter.ui.applock.AppLockFragment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared tracker for App Lock authentication state.
 *
 * Allows unifying the authentication state between [AppLockFragment] and the SPA "See all apps"
 * page, ensuring the user is not double-authenticated when transitioning between them, but is
 * re-authenticated when navigating away.
 *
 * ### Asymmetric Lifecycle Reset Logic:
 * The two screens handle resetting the authentication state differently due to their different
 * activity hosting structures:
 * 1. **[AppLockFragment]** is hosted in a shared settings activity (`SubSettings`). When the user
 *    exits the fragment (e.g. presses Back to return to Safety Center), the host activity does NOT
 *    finish. Thus, the fragment resets the auth state on *any* `onStop()` (Back or Home press)
 *    unless transitioning to SPA (`isTransitioningToSpa == true`) or rotating.
 * 2. **SPA Page** is hosted in a dedicated `SpaActivity`. When the user exits this page (presses
 *    Back to return to the fragment), the activity *does* finish. Thus, the SPA page only resets
 *    the auth state if the activity is stopped but NOT finishing (e.g. Home press/app switch),
 *    preserving it on Back press so the user returns to the fragment pre-authenticated.
 */
object AppLockAuthTracker {
    private const val TAG = "AppLockAuthTracker"
    private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)

    private val _isAuthed = MutableStateFlow(false)

    /** Flow of the authenticated state, observed by Compose UIs. */
    val isAuthedFlow: StateFlow<Boolean> = _isAuthed.asStateFlow()

    /**
     * The authenticated state.
     *
     * Read/written by legacy Views (e.g. [AppLockFragment]). Writing to this property updates the
     * [isAuthedFlow] for Compose observers.
     */
    var isAuthed: Boolean
        get() = _isAuthed.value
        set(value) {
            logDebug("setAuthenticated: $value")
            _isAuthed.value = value
        }

    /**
     * Temporary flag set when transitioning from the main App Lock settings page to the SPA "See
     * all apps" page. Prevents resetting the authenticated state during this transition.
     */
    var isTransitioningToSpa = false

    /** Resets the tracker state. Safe to call only from tests. */
    @VisibleForTesting
    fun resetForTesting() {
        logDebug("resetForTesting")
        _isAuthed.value = false
        isTransitioningToSpa = false
    }

    private fun logDebug(msg: String) {
        if (DEBUG) {
            Log.d(TAG, msg)
        }
    }
}
