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

package com.android.settings.biometrics.face

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.hardware.biometrics.BiometricAuthenticator
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.getSystemService
import com.android.settings.R
import com.android.settings.api.asSettings
import com.android.settings.biometrics.ParentalControlsUtils
import com.android.settings.flags.Flags
import com.android.settingslib.RestrictedLockUtilsInternal
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.PreconditionConfig
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledForUser
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.widget.restricted.R as RestrictedRes

// LINT.IfChange
@SuppressLint("MissingPermission")
@ProvidePreferenceScreen(FaceSettingsApiScreen.KEY)
class FaceSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SECURITY,
        fragment = FaceSettings::class,
        purpose = R.string.security_settings_face_pref_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }
        sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)

        precondition(
            PreconditionConfig(R.string.security_settings_face_pref_screen_precondition) {
                val context = apiContext.asSettings().context
                if (!FaceSettings.isFaceHardwareDetected(context)) {
                    HardwareUnsupported(R.string.security_settings_face_hardware_unsupported)
                } else {
                    Allowed
                }
            }
        )

        precondition(
            PreconditionConfig(R.string.security_settings_face_unsupported_user) {
                if (!isUser && !isWorkProfile) {
                    DisabledForUser(R.string.security_settings_face_unsupported_user)
                } else {
                    Allowed
                }
            }
        )

        precondition(
            PreconditionConfig(RestrictedRes.string.disabled_by_admin) {
                if (isFaceDisabledByAdmin || (isUser && isFaceDisabledByParentConsent)) {
                    EnterpriseRestriction(RestrictedRes.string.disabled_by_admin)
                } else {
                    Allowed
                }
            }
        )
    }

    private val ApiOperationContext.targetUserId: Int
        get() = apiContext.asSettings().context.userId

    private val ApiOperationContext.isUser: Boolean
        get() {
            val context = apiContext.asSettings().context
            val um = context.getSystemService<UserManager>()
            return (targetUserId == UserHandle.USER_SYSTEM) ||
                (um != null && !um.isProfile(targetUserId))
        }

    private val ApiOperationContext.isWorkProfile: Boolean
        get() {
            val context = apiContext.asSettings().context
            val um = context.getSystemService<UserManager>()
            return um?.isManagedProfile(targetUserId) == true
        }

    private val ApiOperationContext.isFaceDisabledByAdmin: Boolean
        get() {
            if (
                android.app.admin.flags.Flags.policyTransparencyRefactorEnabled() &&
                    android.app.admin.flags.Flags.setKeyguardDisabledFeaturesCoexistence()
            ) {
                val policyInfo =
                    RestrictedLockUtilsInternal.getEnforcingAdminsForKeyguardFeatures(
                        apiContext.asSettings().context,
                        DevicePolicyManager.KEYGUARD_DISABLE_FACE,
                        targetUserId,
                    )
                return policyInfo?.mostImportantEnforcingAdmin != null
            }
            return RestrictedLockUtilsInternal.checkIfKeyguardFeaturesDisabled(
                apiContext.asSettings().context,
                DevicePolicyManager.KEYGUARD_DISABLE_FACE,
                targetUserId,
            ) != null
        }

    private val ApiOperationContext.isFaceDisabledByParentConsent: Boolean
        get() =
            ParentalControlsUtils.parentConsentRequired(
                apiContext.asSettings().context,
                BiometricAuthenticator.TYPE_FACE,
            ) != null

    companion object {
        const val KEY = "security_settings_face"
    }
}
// LINT.ThenChange(FaceSettings.java, FaceStatusUtils.java)
