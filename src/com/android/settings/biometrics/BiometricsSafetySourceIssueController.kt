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

package com.android.settings.biometrics

import android.app.PendingIntent
import android.content.Context
import android.hardware.face.FaceManager
import android.hardware.fingerprint.FingerprintManager
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.safetycenter.SafetySourceData
import android.safetycenter.SafetySourceIssue
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.biometrics.face.FaceStatusUtils
import com.android.settings.biometrics.fingerprint.FingerprintStatusUtils
import com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_FACE_SETTING
import com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_FINGERPRINT_SETTING
import com.android.settings.safetycenter.FaceSafetySource
import com.android.settings.safetycenter.FingerprintSafetySource
import com.android.settings.security.ScreenLockPreferenceDetailsUtils
import androidx.annotation.Keep

/** Controller to manage safety issues related to biometric enrollment. */
@Keep
open class BiometricsSafetySourceIssueController @JvmOverloads constructor(
    private val context: Context,
    private val screenLockPreferenceDetailsUtils: ScreenLockPreferenceDetailsUtils =
        ScreenLockPreferenceDetailsUtils(context)
) {

    /** Returns a [SafetySourceIssue] for biometrics if enrollment is needed. */
    open fun getSafetySourceIssue(sourceId: String): SafetySourceIssue? {
        val userHandle = Process.myUserHandle()
        val userId = userHandle.identifier

        if (!isUserEligibleForBiometricWarnings(userId)) {
            return null
        }

        val fromFingerprintSource = FingerprintSafetySource.SAFETY_SOURCE_ID == sourceId
        val fromFaceSource = FaceSafetySource.SAFETY_SOURCE_ID == sourceId

        val isFpSupported = Utils.hasFingerprintHardware(context)
        val isFaceSupported = Utils.hasFaceHardware(context)

        val supportFaceAndFingerprint = isFpSupported && isFaceSupported
        val supportFingerprintOnly = isFpSupported && !isFaceSupported
        val supportFaceOnly = !isFpSupported && isFaceSupported

        Log.d(
            TAG,
            "getSafetySourceIssue source=$sourceId, isFpSupported=$isFpSupported, " +
                "isFaceSupported=$isFaceSupported, userId=$userId"
        )

        val biometricNavigationUtils = BiometricNavigationUtils(userId)

        return when {
            supportFaceAndFingerprint && hasNeitherFaceNorFingerprintEnrolled(userId) && fromFingerprintSource -> {
                getCombinedBiometricIssue(userId, biometricNavigationUtils)
            }
            supportFingerprintOnly && hasNoFingerprintEnrolled(userId) && fromFingerprintSource -> {
                getFingerprintOnlyIssue(userId, biometricNavigationUtils)
            }
            supportFaceOnly && hasNoFaceEnrolled(userId) && fromFaceSource -> {
                getFaceOnlyIssue(userId, biometricNavigationUtils)
            }
            else -> null
        }
    }

    private fun isUserEligibleForBiometricWarnings(userId: Int): Boolean {
        val um = context.getSystemService(UserManager::class.java)
        if (um?.isManagedProfile(userId) == true) {
            Log.d(TAG, "Skip for $userId: work profile")
            return false
        }
        if (screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(userId)) {
            Log.d(TAG, "Skip for $userId: eligible for screen lock safety issue")
            return false
        }
        return true
    }

    private fun hasNoFingerprintEnrolled(userId: Int): Boolean {
        val fingerprintManager = Utils.getFingerprintManagerOrNull(context)
        return fingerprintManager == null || !fingerprintManager.hasEnrolledFingerprints(userId)
    }

    private fun hasNoFaceEnrolled(userId: Int): Boolean {
        val faceManager = Utils.getFaceManagerOrNull(context)
        return faceManager == null || !faceManager.hasEnrolledTemplates(userId)
    }

    private fun hasNeitherFaceNorFingerprintEnrolled(userId: Int): Boolean {
        return hasNoFingerprintEnrolled(userId) && hasNoFaceEnrolled(userId)
    }

    private fun buildSafetySourceIssue(
        title: String,
        subTitle: String,
        notificationTitle: String,
        notificationText: String,
        actions: List<SafetySourceIssue.Action>
    ): SafetySourceIssue {
        val customNotification = SafetySourceIssue.Notification.Builder(
            notificationTitle,
            notificationText
        ).build()

        val builder = SafetySourceIssue.Builder(
            BIOMETRIC_UNLOCK_ISSUE_ID,
            title,
            subTitle,
            SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION,
            BIOMETRIC_UNLOCK_ISSUE_TYPE_ID
        )
            .setIssueCategory(SafetySourceIssue.ISSUE_CATEGORY_DEVICE)
            .setCustomNotification(customNotification)
            .setIssueActionability(SafetySourceIssue.ISSUE_ACTIONABILITY_MANUAL)

        actions.forEach { builder.addAction(it) }
        return builder.build()
    }

    private fun getCombinedBiometricIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )
        val faceActionTitle = context.getString(
            R.string.biometric_safety_issue_setup_face_action_title
        )
        val fpActionTitle = context.getString(
            R.string.biometric_safety_issue_setup_fingerprint_action_title
        )
        val notifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_notification_title
        )
        val notifText = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )

        // Action 1: Face Settings
        val facePendingIntent = getFaceSettingsPendingIntent(userId, biometricNavigationUtils)
        val faceAction = SafetySourceIssue.Action.Builder(
            ACTION_SET_FACE_UNLOCK,
            faceActionTitle,
            facePendingIntent
        ).build()

        // Action 2: Fingerprint Settings
        val fpPendingIntent = getFingerprintSettingsPendingIntent(userId, biometricNavigationUtils)
        val fpAction = SafetySourceIssue.Action.Builder(
            ACTION_SET_FINGERPRINT_UNLOCK,
            fpActionTitle,
            fpPendingIntent
        ).build()

        return buildSafetySourceIssue(
            title = issueTitle,
            subTitle = issueSubTitle,
            notificationTitle = notifTitle,
            notificationText = notifText,
            actions = listOf(faceAction, fpAction)
        )
    }

    private fun getFingerprintOnlyIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_setup_action_title
        )
        val notifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_title
        )
        val notifText = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_text
        )

        val pendingIntent = getFingerprintSettingsPendingIntent(userId, biometricNavigationUtils)
        val action = SafetySourceIssue.Action.Builder(
            ACTION_SET_FINGERPRINT_UNLOCK,
            actionTitle,
            pendingIntent
        ).build()

        return buildSafetySourceIssue(
            title = issueTitle,
            subTitle = issueSubTitle,
            notificationTitle = notifTitle,
            notificationText = notifText,
            actions = listOf(action)
        )
    }

    private fun getFaceOnlyIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_enroll_face_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_enroll_face_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_setup_action_title
        )
        val notifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_face_title
        )
        val notifText = context.getString(
            R.string.biometric_safety_issue_enroll_face_text
        )

        val pendingIntent = getFaceSettingsPendingIntent(userId, biometricNavigationUtils)
        val action = SafetySourceIssue.Action.Builder(
            ACTION_SET_FACE_UNLOCK,
            actionTitle,
            pendingIntent
        ).build()

        return buildSafetySourceIssue(
            title = issueTitle,
            subTitle = issueSubTitle,
            notificationTitle = notifTitle,
            notificationText = notifText,
            actions = listOf(action)
        )
    }

    private fun getFaceSettingsPendingIntent(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): PendingIntent {
        val faceManager = Utils.getFaceManagerOrNull(context)
        val faceStatusUtils = FaceStatusUtils(context, faceManager, userId)
        val faceAdmin = faceStatusUtils.disablingAdmin
        val faceIntent = biometricNavigationUtils.getBiometricSettingsIntent(
            context,
            faceStatusUtils.settingsClassName,
            faceAdmin,
            Bundle.EMPTY
        ).apply {
            putExtra(EXTRA_LAUNCH_FROM_SAFETY_SOURCE, true)
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_FACE_SETTING,
            faceIntent,
            PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getFingerprintSettingsPendingIntent(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): PendingIntent {
        val fingerprintManager = Utils.getFingerprintManagerOrNull(context)
        val fingerprintStatusUtils = FingerprintStatusUtils(context, fingerprintManager, userId)
        val fpAdmin = fingerprintStatusUtils.disablingAdmin
        val fpIntent = biometricNavigationUtils.getBiometricSettingsIntent(
            context,
            fingerprintStatusUtils.settingsClassName,
            fpAdmin,
            Bundle.EMPTY
        ).apply {
            putExtra(EXTRA_LAUNCH_FROM_SAFETY_SOURCE, true)
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_FINGERPRINT_SETTING,
            fpIntent,
            PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "BiometricsIssueCtr"

        const val BIOMETRIC_UNLOCK_ISSUE_ID = "BiometricUnlockIssue"
        const val BIOMETRIC_UNLOCK_ISSUE_TYPE_ID = "BiometricUnlockIssueType"

        const val EXTRA_LAUNCH_FROM_SAFETY_SOURCE = "launch_from_safety_source_issue"
        const val ACTION_SET_FACE_UNLOCK = "SetFaceUnlockActionId"
        const val ACTION_SET_FINGERPRINT_UNLOCK = "SetFingerprintUnlockActionId"
    }
}
