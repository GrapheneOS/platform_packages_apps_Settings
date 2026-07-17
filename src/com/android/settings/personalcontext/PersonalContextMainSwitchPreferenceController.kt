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

package com.android.settings.personalcontext

import android.content.Context
import android.service.personalcontext.PersonalContextManager
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

class PersonalContextMainSwitchPreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key) {

    private val personalContextManager: PersonalContextManager? =
        context.getSystemService(PersonalContextManager::class.java)

    override fun getAvailabilityStatus(): Int =
        if (mContext.isPersonalContextAvailable()) AVAILABLE else UNSUPPORTED_ON_DEVICE

    override fun isChecked(): Boolean {
        return mContext.isPersonalContextAvailable() && personalContextManager?.isEnabled == true
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        if (!mContext.isPersonalContextAvailable()) {
            return false
        }
        personalContextManager?.isEnabled = isChecked
        // TODO(b/528509291): Update dynamically once PersonalContextManager supports listeners.
        return true
    }

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_personal_context
}
