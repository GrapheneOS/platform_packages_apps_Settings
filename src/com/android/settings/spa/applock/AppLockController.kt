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

import android.content.pm.ApplicationInfo
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/**
 * Controller for managing the App Lock enabled state of a specific application.
 *
 * It acts as a bridge between the UI (Compose) and the repository, exposing the enabled state as
 * [LiveData] and providing methods to change it.
 *
 * @property repository The repository used to query and update App Lock states in the system.
 * @property app The [ApplicationInfo] of the application managed by this controller.
 */
class AppLockController(
    private val repository: AppLockRepository,
    private val app: ApplicationInfo,
) {
    val isEnabled: LiveData<Boolean>
        get() = _isEnabled

    fun setEnabled(enabled: Boolean): Boolean {
        if (repository.setPackageAppLockEnabled(app, enabled)) {
            app.isAppLockEnabled = enabled
            _isEnabled.postValue(enabled)
            return true
        }
        return false
    }

    /**
     * Custom LiveData that registers/unregisters repository listeners dynamically based on whether
     * the UI is actively observing this controller (`onActive`/`onInactive`).
     */
    private val _isEnabled =
        object :
            MutableLiveData<Boolean>(app.isAppLockEnabled),
            AppLockRepository.AppLockEnabledChangedListener {
            override fun onActive() {
                // Register to receive real-time updates from the PackageMonitor in repository.
                repository.addListener(app.packageName, this)
            }

            override fun onInactive() {
                // Clean up listeners when the UI stops observing (e.g. page navigated away).
                repository.removeListener(app.packageName, this)
            }

            override fun onAppLockEnabledChanged(enabled: Boolean) {
                // Update LiveData when an external App Lock state change event is received.
                postValue(enabled)
            }
        }
}
