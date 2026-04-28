/*
 * Copyright 2026 The Android Open Source Project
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

import android.content.Context
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

/** Controller for the mirroring preference. */
class MirroringPreferenceController
@JvmOverloads
constructor(
    context: Context,
    key: String,
    private val injector: ConnectedDisplayInjector = ConnectedDisplayInjector(context),
) : TogglePreferenceController(context, key) {

    // Used for search indexing
    override fun getAvailabilityStatus(): Int {
        if (injector.desktopState?.canEnterDesktopMode != true) {
            return UNSUPPORTED_ON_DEVICE
        }
        val hasEnabledConnectedDisplay =
            injector.getDisplays().any { display ->
                display.isConnectedDisplay && display.isEnabled == DisplayIsEnabled.YES
            }
        return if (hasEnabledConnectedDisplay) AVAILABLE else CONDITIONALLY_UNAVAILABLE
    }

    override fun isChecked(): Boolean = isDisplayInMirroringMode(mContext)

    override fun setChecked(isChecked: Boolean): Boolean {
        setDisplayMirroringMode(mContext, isChecked)
        return true
    }

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_connected_devices
}
