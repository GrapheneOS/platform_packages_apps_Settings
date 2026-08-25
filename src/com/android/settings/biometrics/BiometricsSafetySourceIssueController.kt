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
import android.content.Intent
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
import com.android.settings.biometrics.combination.CombinedBiometricStatusUtils
import com.android.settings.biometrics.face.FaceStatusUtils
import com.android.settings.biometrics.fingerprint.FingerprintStatusUtils
import com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_COMBINED_BIOMETRIC_SETTING
import com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_FACE_SETTING
import com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_FINGERPRINT_SETTING
import com.android.settings.safetycenter.FaceSafetySource
import com.android.settings.safetycenter.FingerprintSafetySource
import com.android.settings.security.ScreenLockPreferenceDetailsUtils
import androidx.annotation.Keep
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Controller to manage safety issues related to biometric enrollment. */
@Keep
open class BiometricsSafetySourceIssueController @JvmOverloads constructor(
    private val context: Context,
    private val screenLockPreferenceDetailsUtils: ScreenLockPreferenceDetailsUtils =
        ScreenLockPreferenceDetailsUtils(context),
    private val clock: Clock = Clock.systemDefaultZone()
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

        val fpEnrolledCount = if (isFpSupported) getEnrolledFingerprintsCount(userId) else 0
        val hasFpEnrolled = fpEnrolledCount > 0
        val hasFaceEnrolled = isFaceSupported && hasFaceEnrolled(userId)

        Log.d(
            TAG,
            "getSafetySourceIssue source=$sourceId, isFpSupported=$isFpSupported, " +
                "isFaceSupported=$isFaceSupported, fpEnrolledCount=$fpEnrolledCount, " +
                "hasFaceEnrolled=$hasFaceEnrolled, userId=$userId"
        )

        val biometricNavigationUtils = BiometricNavigationUtils(userId)

        val onDismissPendingIntent = PendingIntent.getBroadcast(
            context,
            userId, // Use userId as request code to prevent cross-user overwrite
            Intent(context, BiometricsSafetyReceiver::class.java)
                .setAction(BiometricsSafetyReceiver.ACTION_DISMISS_BIOMETRICS_WARNING)
                .putExtra(Intent.EXTRA_USER_ID, userId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return when {
            // Yellow Warnings (SEVERITY_LEVEL_RECOMMENDATION)
            supportFaceAndFingerprint && !hasFpEnrolled && !hasFaceEnrolled && fromFingerprintSource -> {
                if (isImpressionCapped(userId)) null else getCombinedBiometricIssue(userId, biometricNavigationUtils, onDismissPendingIntent)
            }
            supportFingerprintOnly && !hasFpEnrolled && fromFingerprintSource -> {
                if (isImpressionCapped(userId)) null else getFingerprintOnlyIssue(userId, biometricNavigationUtils, onDismissPendingIntent)
            }
            supportFaceOnly && !hasFaceEnrolled && fromFaceSource -> {
                if (isImpressionCapped(userId)) null else getFaceOnlyIssue(userId, biometricNavigationUtils, onDismissPendingIntent)
            }

            // Green Coaxing Cards (SEVERITY_LEVEL_INFORMATION)
            // Case 1: Dual HW - Face enrolled, Fingerprint missing (dispatched from FingerprintSafetySource)
            supportFaceAndFingerprint && hasFaceEnrolled && !hasFpEnrolled && fromFingerprintSource -> {
                getCoaxFingerprintIssue(userId, biometricNavigationUtils)
            }
            // Case 2: Dual HW - Fingerprint enrolled, Face missing (dispatched from FaceSafetySource)
            supportFaceAndFingerprint && hasFpEnrolled && !hasFaceEnrolled && fromFaceSource -> {
                getCoaxFaceIssue(userId, biometricNavigationUtils)
            }
            // Case 3: Exactly 1 fingerprint enrolled & (Face enrolled or Face unsupported)
            // (dispatched from FingerprintSafetySource)
            fpEnrolledCount == 1 && (hasFaceEnrolled || !isFaceSupported) && fromFingerprintSource -> {
                getCoaxAddMoreFingerprintsIssue(userId, biometricNavigationUtils)
            }

            else -> null
        }
    }

    /** Returns whether the safety warning snooze period has expired. */
    open fun isSnoozeExpired(): Boolean {
        val userHandle = Process.myUserHandle()
        val userId = userHandle.identifier

        if (isImpressionCapped(userId)) {
            return false
        }

        val userContext = context.createContextAsUser(UserHandle.of(userId), 0)
        val prefs = userContext.getSharedPreferences(SHARED_PREFERENCE_NAME, Context.MODE_PRIVATE)
        val lastDismissMillis = prefs.getLong(KEY_LAST_DISMISS_TIME, 0L)
        val dismissCount = prefs.getInt(KEY_DISMISS_COUNT, 0)

        if (lastDismissMillis > 0) {
            val lastDismissTime = Instant.ofEpochMilli(lastDismissMillis)
            val now = Instant.now(clock)
            val timePassed = Duration.between(lastDismissTime, now)
            val snoozeDuration = getSnoozeDurationForDismissCount(dismissCount)

            if (timePassed >= snoozeDuration) {
                return true
            }
        }
        return false
    }

    private fun getSnoozeDurationForDismissCount(dismissCount: Int): Duration {
        return when (dismissCount) {
            1 -> SNOOZE_DURATION_FIRST
            2 -> SNOOZE_DURATION_SECOND
            3 -> SNOOZE_DURATION_THIRD
            else -> SNOOZE_DURATION_THIRD
        }
    }

    /** Clears the snooze (dismissal) state. */
    open fun clearSnoozeState() {
        val userHandle = Process.myUserHandle()
        val userId = userHandle.identifier

        val userContext = context.createContextAsUser(UserHandle.of(userId), 0)
        val prefs = userContext.getSharedPreferences(SHARED_PREFERENCE_NAME, Context.MODE_PRIVATE)
        Log.d(TAG, "Clearing snooze state for user $userId.")
        prefs.edit()
            .remove(KEY_LAST_DISMISS_TIME)
            .remove(KEY_DISMISS_COUNT)
            .apply()
    }

    /** Clears the current snooze timestamp, preserving dismissal count. */
    open fun clearCurrentSnoozeState() {
        val userHandle = Process.myUserHandle()
        val userId = userHandle.identifier

        val userContext = context.createContextAsUser(UserHandle.of(userId), 0)
        val prefs = userContext.getSharedPreferences(SHARED_PREFERENCE_NAME, Context.MODE_PRIVATE)
        Log.d(TAG, "Clearing current snooze timestamp for user $userId.")
        prefs.edit()
            .remove(KEY_LAST_DISMISS_TIME)
            .apply()
    }

    /** Returns whether the user has exceeded the maximum dismissal count. */
    @VisibleForTesting
    fun isImpressionCapped(userId: Int = Process.myUserHandle().identifier): Boolean {
        val userContext = context.createContextAsUser(UserHandle.of(userId), 0)
        val prefs = userContext.getSharedPreferences(SHARED_PREFERENCE_NAME, Context.MODE_PRIVATE)
        val dismissCount = prefs.getInt(KEY_DISMISS_COUNT, 0)
        return dismissCount >= MAX_DISMISS_COUNT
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

    private fun getEnrolledFingerprintsCount(userId: Int): Int {
        val fingerprintManager = Utils.getFingerprintManagerOrNull(context)
        return fingerprintManager?.getEnrolledFingerprints(userId)?.size ?: 0
    }

    private fun hasFaceEnrolled(userId: Int): Boolean {
        val faceManager = Utils.getFaceManagerOrNull(context)
        return faceManager?.hasEnrolledTemplates(userId) == true
    }

    private fun buildSafetySourceIssue(
        title: String,
        subTitle: String,
        severityLevel: Int,
        actions: List<SafetySourceIssue.Action>,
        notificationTitle: String? = null,
        notificationText: String? = null,
        onDismissPendingIntent: PendingIntent? = null
    ): SafetySourceIssue {
        val builder = SafetySourceIssue.Builder(
            BIOMETRIC_UNLOCK_ISSUE_ID,
            title,
            subTitle,
            severityLevel,
            BIOMETRIC_UNLOCK_ISSUE_TYPE_ID
        )
            .setIssueCategory(SafetySourceIssue.ISSUE_CATEGORY_DEVICE)
            .setIssueActionability(SafetySourceIssue.ISSUE_ACTIONABILITY_MANUAL)

        if (notificationTitle != null && notificationText != null) {
            val customNotification = SafetySourceIssue.Notification.Builder(
                notificationTitle,
                notificationText
            ).build()
            builder.setCustomNotification(customNotification)
                .setNotificationBehavior(SafetySourceIssue.NOTIFICATION_BEHAVIOR_DELAYED)
        }

        if (onDismissPendingIntent != null) {
            builder.setOnDismissPendingIntent(onDismissPendingIntent)
        }

        actions.forEach { builder.addAction(it) }
        return builder.build()
    }

    private fun getCombinedBiometricIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils,
        onDismissPendingIntent: PendingIntent
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_setup_action_title
        )
        val notifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_notification_title
        )
        val notifText = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )

        val pendingIntent = getCombinedBiometricSettingsPendingIntent(userId, biometricNavigationUtils)
        val action = SafetySourceIssue.Action.Builder(
            ACTION_SET_BIOMETRIC_UNLOCK,
            actionTitle,
            pendingIntent
        ).build()

        return buildSafetySourceIssue(
            title = issueTitle,
            subTitle = issueSubTitle,
            severityLevel = SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION,
            actions = listOf(action),
            notificationTitle = notifTitle,
            notificationText = notifText,
            onDismissPendingIntent = onDismissPendingIntent
        )
    }

    private fun getFingerprintOnlyIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils,
        onDismissPendingIntent: PendingIntent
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
            severityLevel = SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION,
            actions = listOf(action),
            notificationTitle = notifTitle,
            notificationText = notifText,
            onDismissPendingIntent = onDismissPendingIntent
        )
    }

    private fun getFaceOnlyIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils,
        onDismissPendingIntent: PendingIntent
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
            severityLevel = SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION,
            actions = listOf(action),
            notificationTitle = notifTitle,
            notificationText = notifText,
            onDismissPendingIntent = onDismissPendingIntent
        )
    }

    private fun getCoaxFingerprintIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_coax_fingerprint_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_coax_fingerprint_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_setup_action_title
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
            severityLevel = SafetySourceData.SEVERITY_LEVEL_INFORMATION,
            actions = listOf(action)
        )
    }

    private fun getCoaxFaceIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_coax_face_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_coax_face_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_setup_action_title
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
            severityLevel = SafetySourceData.SEVERITY_LEVEL_INFORMATION,
            actions = listOf(action)
        )
    }

    private fun getCoaxAddMoreFingerprintsIssue(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): SafetySourceIssue {
        val issueTitle = context.getString(
            R.string.biometric_safety_issue_coax_add_more_fingerprints_title
        )
        val issueSubTitle = context.getString(
            R.string.biometric_safety_issue_coax_add_more_fingerprints_text
        )
        val actionTitle = context.getString(
            R.string.biometric_safety_issue_coax_add_more_fingerprints_action_title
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
            severityLevel = SafetySourceData.SEVERITY_LEVEL_INFORMATION,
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

    private fun getCombinedBiometricSettingsPendingIntent(
        userId: Int,
        biometricNavigationUtils: BiometricNavigationUtils
    ): PendingIntent {
        val combinedStatusUtils = CombinedBiometricStatusUtils(context, userId)
        val combinedAdmin = combinedStatusUtils.disablingAdmin
        val intent = biometricNavigationUtils.getBiometricSettingsIntent(
            context,
            BiometricEnrollActivity::class.java.name,
            combinedAdmin,
            Bundle.EMPTY
        ).apply {
            putExtra(EXTRA_LAUNCH_FROM_SAFETY_SOURCE, true)
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_COMBINED_BIOMETRIC_SETTING,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "BiometricsIssueCtr"

        const val BIOMETRIC_UNLOCK_ISSUE_ID = "BiometricUnlockIssue"
        const val BIOMETRIC_UNLOCK_ISSUE_TYPE_ID = "BiometricUnlockIssueType"

        const val EXTRA_LAUNCH_FROM_SAFETY_SOURCE = "launch_from_safety_source_issue"
        const val ACTION_SET_BIOMETRIC_UNLOCK = "SetBiometricUnlockActionId"
        const val ACTION_SET_FACE_UNLOCK = "SetFaceUnlockActionId"
        const val ACTION_SET_FINGERPRINT_UNLOCK = "SetFingerprintUnlockActionId"
        private const val SHARED_PREFERENCE_NAME = "BiometricSafetyIssue"
        const val KEY_LAST_DISMISS_TIME = "last_dismiss_time"
        const val KEY_DISMISS_COUNT = "dismiss_count"
        const val MAX_DISMISS_COUNT = 4
        private val SNOOZE_DURATION_FIRST = Duration.ofDays(7)
        private val SNOOZE_DURATION_SECOND = Duration.ofDays(14)
        private val SNOOZE_DURATION_THIRD = Duration.ofDays(30)

        /** Handles the dismissal of the biometric safety issue. */
        @JvmStatic
        @JvmOverloads
        fun handleDismiss(context: Context, userId: Int, clock: Clock = Clock.systemDefaultZone()) {
            Log.d(TAG, "handleDismiss for user $userId")
            val userContext = context.createContextAsUser(UserHandle.of(userId), 0)
            val prefs = userContext.getSharedPreferences(SHARED_PREFERENCE_NAME, Context.MODE_PRIVATE)
            val now = Instant.now(clock).toEpochMilli()
            val currentCount = prefs.getInt(KEY_DISMISS_COUNT, 0)
            prefs.edit()
                .putLong(KEY_LAST_DISMISS_TIME, now)
                .putInt(KEY_DISMISS_COUNT, currentCount + 1)
                .commit()
        }
    }
}
