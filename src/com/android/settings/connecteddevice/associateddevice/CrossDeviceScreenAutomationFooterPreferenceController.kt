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

import android.app.AppInteractionManager
import android.app.settings.SettingsEnums
import android.companion.AssociationInfo
import android.companion.CompanionDeviceManager
import android.companion.Flags
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.security.authenticationpolicy.AuthenticationPolicyManager
import android.text.BidiFormatter
import android.text.TextUtils
import android.view.View
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.appinteraction.AppInteractionAccessUtil
import com.android.settings.core.BasePreferenceController
import com.android.settings.core.SubSettingLauncher
import com.android.settings.spa.SpaActivity.Companion.startSpaActivity
import com.android.settings.spa.app.specialaccess.ComputerControlAutomationAppListProvider
import com.android.settings.utils.AnnotationSpan

/** Controller for the cross-device screen automation footer preference. */
class CrossDeviceScreenAutomationFooterPreferenceController(
    context: Context,
    preferenceKey: String,
) : BasePreferenceController(context, preferenceKey) {

    private val authenticationPolicyManager: AuthenticationPolicyManager? =
        context.getSystemService(AuthenticationPolicyManager::class.java)
    private var associationInfo: AssociationInfo? = null

    fun init(associationInfo: AssociationInfo) {
        this.associationInfo = associationInfo
    }

    override fun getAvailabilityStatus(): Int {
        if (!Flags.trustPairing()) {
            return UNSUPPORTED_ON_DEVICE
        }
        if (authenticationPolicyManager == null) {
            return UNSUPPORTED_ON_DEVICE
        }
        if (
            AssociatedDeviceUtil.hasRequestedTrustType(
                associationInfo,
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
            )
        ) {
            return AVAILABLE
        }
        return UNSUPPORTED_ON_DEVICE
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        preference.title = ""
        preference.title = getFooterText()
    }

    private fun getFooterText(): CharSequence {
        val localDeviceName =
            Settings.Global.getString(mContext.contentResolver, Settings.Global.DEVICE_NAME)
                ?: Build.MODEL
        val rawText = mContext.getText(R.string.cross_device_screen_automation_footer)
        val expandedText =
            TextUtils.expandTemplate(
                rawText,
                BidiFormatter.getInstance().unicodeWrap(localDeviceName),
            )
        val timeLimitLinkListener = View.OnClickListener {
            SubSettingLauncher(mContext)
                .setDestination(DeviceAccessSinceLastUnlockFragment::class.java.name)
                .setSourceMetricsCategory(SettingsEnums.ASSOCIATED_DEVICE_DETAILS)
                .launch()
        }
        val automationLinkListener = View.OnClickListener {
            if (AppInteractionAccessUtil.isAppInteractionAccessEnabled(mContext)) {
                val intent =
                    Intent(AppInteractionManager.ACTION_MANAGE_APP_INTERACTION_ACCESS)
                        .setPackage(mContext.packageManager.permissionControllerPackageName)
                mContext.startActivity(intent)
            } else {
                mContext.startSpaActivity(
                    ComputerControlAutomationAppListProvider.getAppListRoute())
            }
        }
        val timeLimitLinkInfo =
            AnnotationSpan.LinkInfo(
                AnnotationSpan.LinkInfo.DEFAULT_ANNOTATION,
                timeLimitLinkListener,
            )
        val automationLinkInfo =
            AnnotationSpan.LinkInfo(SCREEN_AUTOMATION_LINK, automationLinkListener)
        return AnnotationSpan.linkify(expandedText, timeLimitLinkInfo, automationLinkInfo)
    }

    companion object {
        private const val SCREEN_AUTOMATION_LINK = "screen_automation_link"
    }
}
