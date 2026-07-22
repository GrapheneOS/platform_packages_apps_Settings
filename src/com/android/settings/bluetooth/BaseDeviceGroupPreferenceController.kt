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

package com.android.settings.bluetooth

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import com.android.settings.connecteddevice.DevicePreferenceCallback
import com.android.settings.core.BasePreferenceController

/**
 * Abstract base controller to maintain the [PreferenceGroup] visibility, lifecycle bridge, and
 * handle [DevicePreferenceCallback] device additions and removals.
 */
abstract class BaseDeviceGroupPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey),
    DefaultLifecycleObserver,
    DevicePreferenceCallback {

    @VisibleForTesting var preferenceGroup: PreferenceGroup? = null

    override fun onStart(owner: LifecycleOwner) {
        onStart()
    }

    open fun onStart() {}

    override fun onStop(owner: LifecycleOwner) {
        onStop()
    }

    open fun onStop() {}

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preferenceGroup = screen.findPreference(preferenceKey)
        preferenceGroup?.isVisible = false
    }

    override fun onDeviceAdded(preference: Preference) {
        preferenceGroup?.let {
            if (it.preferenceCount == 0) {
                it.isVisible = true
            }
            it.addPreference(preference)
        }
    }

    override fun onDeviceRemoved(preference: Preference) {
        preferenceGroup?.let {
            it.removePreference(preference)
            if (it.preferenceCount == 0) {
                it.isVisible = false
            }
        }
    }
}
