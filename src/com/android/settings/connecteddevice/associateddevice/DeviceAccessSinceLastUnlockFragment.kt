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

package com.android.settings.connecteddevice.associateddevice

import android.app.settings.SettingsEnums
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.security.authenticationpolicy.AuthenticationPolicyManager
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.widget.RadioButtonPickerFragment
import com.android.settingslib.widget.CandidateInfo
import com.android.settingslib.widget.FooterPreference

/** Picker Fragment for "Device access since last time unlock". */
open class DeviceAccessSinceLastUnlockFragment : RadioButtonPickerFragment() {

    private var authenticationPolicyManager: AuthenticationPolicyManager? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        authenticationPolicyManager =
            context.getSystemService(AuthenticationPolicyManager::class.java)
    }

    override fun getCandidates(): List<CandidateInfo> {
        val context = context ?: return emptyList()
        val candidates =
            listOf(
                "5" to R.string.device_access_since_last_unlock_5_minutes,
                "10" to R.string.device_access_since_last_unlock_10_minutes,
                "30" to R.string.device_access_since_last_unlock_30_minutes,
                "60" to R.string.device_access_since_last_unlock_60_minutes,
            )
        return candidates.map { (key, resId) ->
            AccessCandidateInfo(context.getString(resId), key, enabled = true)
        }
    }

    override fun getDefaultKey(): String {
        val manager =
            authenticationPolicyManager
                ?: return DeviceAccessSinceLastUnlockPreferenceController.DEFAULT_INTERVAL_MINUTES
                    .toString()
        val minutes =
            manager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(
                UserHandle.of(UserHandle.myUserId())
            )
        return minutes.toString()
    }

    override fun setDefaultKey(key: String): Boolean {
        val manager = authenticationPolicyManager ?: return false
        val minutes = key.toIntOrNull() ?: return false
        manager.setCrossDeviceLastStrongAuthenticationIntervalMinutes(
            UserHandle.of(UserHandle.myUserId()),
            minutes,
        )
        return true
    }

    override fun getPreferenceScreenResId(): Int {
        return R.xml.device_access_since_last_unlock_settings
    }

    override fun getMetricsCategory(): Int {
        return SettingsEnums.DEVICE_ACCESS_SINCE_LAST_UNLOCK
    }

    override fun addStaticPreferences(screen: PreferenceScreen) {
        val footer =
            FooterPreference(screen.context).apply {
                title = screen.context.getText(R.string.device_access_since_last_unlock_footer)
                isSelectable = false
            }
        screen.addPreference(footer)
    }

    private class AccessCandidateInfo(
        private val label: CharSequence,
        private val key: String,
        enabled: Boolean,
    ) : CandidateInfo(enabled) {

        override fun loadLabel(): CharSequence = label

        override fun loadIcon(): Drawable? = null

        override fun getKey(): String = key
    }
}
