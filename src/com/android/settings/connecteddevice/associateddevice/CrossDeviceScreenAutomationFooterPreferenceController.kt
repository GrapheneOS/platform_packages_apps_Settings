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
import android.security.authenticationpolicy.AuthenticationPolicyManager
import android.view.View
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.core.SubSettingLauncher
import com.android.settings.utils.AnnotationSpan

/**
 * Controller for the cross-device screen automation footer preference.
 */
class CrossDeviceScreenAutomationFooterPreferenceController(
    context: Context,
    preferenceKey: String
) : BasePreferenceController(context, preferenceKey) {

    private val authenticationPolicyManager: AuthenticationPolicyManager? =
        context.getSystemService(AuthenticationPolicyManager::class.java)

    override fun getAvailabilityStatus(): Int {
        return if (authenticationPolicyManager != null) AVAILABLE
               else UNSUPPORTED_ON_DEVICE
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        preference.order = 2
        preference.title = ""
        preference.title = getFooterText()
    }

    private fun getFooterText(): CharSequence {
        val linkListener = View.OnClickListener {
            SubSettingLauncher(mContext)
                .setDestination(
                    DeviceAccessSinceLastUnlockFragment::class.java.name)
                // TODO(b/507024922): Placeholder until a specific enum is added
                .setSourceMetricsCategory(SettingsEnums.PAGE_UNKNOWN)
                .launch()
        }
        val linkInfo = AnnotationSpan.LinkInfo(
            AnnotationSpan.LinkInfo.DEFAULT_ANNOTATION, linkListener)
        return AnnotationSpan.linkify(
            mContext.getText(R.string.cross_device_screen_automation_footer),
            linkInfo
        )
    }
}
