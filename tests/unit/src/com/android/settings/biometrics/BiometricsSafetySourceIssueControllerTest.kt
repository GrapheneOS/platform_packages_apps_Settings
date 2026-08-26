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

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.face.FaceManager
import android.hardware.fingerprint.Fingerprint
import android.hardware.fingerprint.FingerprintManager
import android.os.Process
import android.os.UserManager
import android.safetycenter.SafetySourceData
import android.safetycenter.SafetySourceIssue
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.safetycenter.FaceSafetySource
import com.android.settings.safetycenter.FingerprintSafetySource
import com.android.settings.security.ScreenLockPreferenceDetailsUtils
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations

@RunWith(AndroidJUnit4::class)
class BiometricsSafetySourceIssueControllerTest {

    private lateinit var context: Context
    @Mock private lateinit var packageManager: PackageManager
    @Mock private lateinit var fingerprintManager: FingerprintManager
    @Mock private lateinit var faceManager: FaceManager
    @Mock private lateinit var userManager: UserManager
    @Mock private lateinit var userContext: Context
    @Mock private lateinit var screenLockPreferenceDetailsUtils: ScreenLockPreferenceDetailsUtils
    @Mock private lateinit var clock: Clock

    private lateinit var controller: BiometricsSafetySourceIssueController

    private var currentTime = 1000000000000L // fixed epoch millis for test isolation

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        `when`(clock.instant()).thenAnswer { Instant.ofEpochMilli(currentTime) }
        `when`(clock.zone).thenReturn(ZoneId.systemDefault())

        context = spy(ApplicationProvider.getApplicationContext<Context>())

        // Stub system services on our spy context
        doReturn(packageManager).`when`(context).packageManager
        doReturn(fingerprintManager).`when`(context).getSystemService(Context.FINGERPRINT_SERVICE)
        doReturn(faceManager).`when`(context).getSystemService(Context.FACE_SERVICE)
        doReturn(userManager).`when`(context).getSystemService(Context.USER_SERVICE)

        // Use doReturn for spy context stubbing
        doReturn(userContext).`when`(context).createContextAsUser(any(), anyInt())

        `when`(userContext.getSharedPreferences(anyString(), anyInt())).thenAnswer { invocation ->
            context.getSharedPreferences(
                invocation.getArgument(0) as String,
                invocation.getArgument(1) as Int,
            )
        }

        // Clear SharedPreferences to ensure test isolation using the spy context
        context
            .getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt()))
            .thenReturn(false)
        controller =
            BiometricsSafetySourceIssueController(context, screenLockPreferenceDetailsUtils, clock)
    }

    private fun setupHardware(fingerprint: Boolean, face: Boolean) {
        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT))
            .thenReturn(fingerprint)
        `when`(fingerprintManager.isHardwareDetected).thenReturn(fingerprint)

        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)).thenReturn(face)
        `when`(faceManager.isHardwareDetected).thenReturn(face)
    }

    private fun setupEnrollment(fingerprintCount: Int, faceEnrolled: Boolean) {
        val enrolledFingerprints = (1..fingerprintCount).map {
            Fingerprint("fingerprint $it", it, 0L)
        }
        `when`(fingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(fingerprintCount > 0)
        `when`(fingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(enrolledFingerprints)
        `when`(faceManager.hasEnrolledTemplates(anyInt())).thenReturn(faceEnrolled)
    }

    private fun setupEnrollment(fingerprintEnrolled: Boolean, faceEnrolled: Boolean) {
        setupEnrollment(if (fingerprintEnrolled) 2 else 0, faceEnrolled)
    }

    @Test
    fun getIssue_bothEnrolled_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(true, true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)).isNull()
    }

    @Test
    fun getIssue_bothSupported_neitherEnrolled_fpSource_returnsCombined() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val expectedTitle = "Set Face or Fingerprint"
        val expectedSummary = "For your security, set a Face or Fingerprint to unlock this device"
        val expectedLabel = "Set up"
        val expectedNotifTitle = "Set a Face or Fingerprint Unlock"
        val expectedNotifText = "For your security, set a Face or Fingerprint to unlock this device"

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.id)
            .isEqualTo(BiometricsSafetySourceIssueController.BIOMETRIC_UNLOCK_ISSUE_ID)
        assertThat(issue.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION)

        // Title and Subtitle
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Combined case should have 1 action: Biometric Setup
        assertThat(issue.actions).hasSize(1)

        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_BIOMETRIC_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        // Notification
        assertThat(issue.customNotification).isNotNull()
        assertThat(issue.customNotification!!.title.toString()).isEqualTo(expectedNotifTitle)
        assertThat(issue.customNotification!!.text.toString()).isEqualTo(expectedNotifText)
        assertThat(issue.notificationBehavior)
            .isEqualTo(SafetySourceIssue.NOTIFICATION_BEHAVIOR_DELAYED)
    }

    @Test
    fun getIssue_bothSupported_neitherEnrolled_faceSource_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        // Tier 2 routing: Face source should return null when both are missing
        // (Fingerprint handles it)
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)).isNull()
    }

    @Test
    fun getIssue_onlyFpSupported_notEnrolled_fpSource_returnsFpIssue() {
        setupHardware(true, false) // only fingerprint
        setupEnrollment(false, false)

        val expectedTitle = "Set up Fingerprint Unlock"
        val expectedSummary = "For your security, set a Fingerprint to unlock this device"
        val expectedLabel = "Set up"
        val expectedNotifTitle = "Set up Fingerprint Unlock"

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Only 1 action
        assertThat(issue.actions).hasSize(1)
        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FINGERPRINT_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        // Notification
        assertThat(issue.customNotification).isNotNull()
        assertThat(issue.customNotification!!.title.toString()).isEqualTo(expectedNotifTitle)
        assertThat(issue.notificationBehavior)
            .isEqualTo(SafetySourceIssue.NOTIFICATION_BEHAVIOR_DELAYED)
    }

    @Test
    fun getIssue_bothSupported_faceEnrolled_fpNotEnrolled_fpSource_returnsCoaxFpIssue() {
        setupHardware(true, true)
        setupEnrollment(false, true) // face enrolled, FP not

        val expectedTitle = "Set up Fingerprint Unlock"
        val expectedSummary =
            "For extra convenience, set up Fingerprint Unlock as a backup for when you’re wearing a mask or in a dark area"
        val expectedLabel = "Set up"

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Only 1 action
        assertThat(issue.actions).hasSize(1)
        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FINGERPRINT_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        // No push notification attached for green coaxing card
        assertThat(issue.customNotification).isNull()
        assertThat(issue.onDismissPendingIntent).isNull()
    }

    @Test
    fun getIssue_onlyFaceSupported_notEnrolled_faceSource_returnsFaceIssue() {
        setupHardware(false, true) // only face
        setupEnrollment(false, false)

        val expectedTitle = "Set up unlocking with face"
        val expectedSummary = "For your security, set a Face to unlock this device"
        val expectedLabel = "Set up"
        val expectedNotifTitle = "Set up unlocking with face"

        val issue = controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Only 1 action
        assertThat(issue.actions).hasSize(1)
        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FACE_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        // Notification
        assertThat(issue.customNotification).isNotNull()
        assertThat(issue.customNotification!!.title.toString()).isEqualTo(expectedNotifTitle)
        assertThat(issue.notificationBehavior)
            .isEqualTo(SafetySourceIssue.NOTIFICATION_BEHAVIOR_DELAYED)
    }

    @Test
    fun getIssue_bothSupported_fpEnrolled_faceNotEnrolled_faceSource_returnsCoaxFaceIssue() {
        setupHardware(true, true)
        setupEnrollment(true, false) // FP enrolled, face not

        val expectedTitle = "Set up Face Unlock"
        val expectedSummary = "For extra convenience, set up Face Unlock to unlock this device"
        val expectedLabel = "Set up"

        val issue = controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Only 1 action
        assertThat(issue.actions).hasSize(1)
        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FACE_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        // No push notification attached for green coaxing card
        assertThat(issue.customNotification).isNull()
        assertThat(issue.onDismissPendingIntent).isNull()
    }

    @Test
    fun getIssue_oneFpEnrolled_faceEnrolled_returnsCoaxAddMoreFingerprintsIssue() {
        setupHardware(true, true)
        setupEnrollment(1, true) // 1 FP enrolled, face enrolled

        val expectedTitle = "Add more fingerprints"
        val expectedSummary = "To make unlocking more convenient, add more fingerprints"
        val expectedLabel = "Add more"

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        assertThat(issue.actions).hasSize(1)
        val action = issue.actions[0]
        assertThat(action.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FINGERPRINT_UNLOCK)
        assertThat(action.label.toString()).isEqualTo(expectedLabel)

        assertThat(issue.customNotification).isNull()
        assertThat(issue.onDismissPendingIntent).isNull()
    }

    @Test
    fun getIssue_oneFpEnrolled_faceNotSupported_returnsCoaxAddMoreFingerprintsIssue() {
        setupHardware(true, false)
        setupEnrollment(1, false) // 1 FP enrolled, face not supported

        val expectedTitle = "Add more fingerprints"
        val expectedSummary = "To make unlocking more convenient, add more fingerprints"
        val expectedLabel = "Add more"

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)
        assertThat(issue.actions).hasSize(1)
    }

    @Test
    fun getIssue_twoFpsEnrolled_faceEnrolled_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(2, true) // 2 FPs enrolled, face enrolled

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun getIssue_faceEnrolled_fpNotSupported_returnsNull() {
        setupHardware(false, true)
        setupEnrollment(0, true) // Face enrolled, FP not supported

        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun getIssue_dismissedWithinLimit_returnsActiveIssue() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        val dismissTime = currentTime - Duration.ofDays(3).toMillis()
        prefs.edit()
            .putLong("last_dismiss_time", dismissTime)
            .putInt("dismiss_count", 1)
            .apply()

        // Call should return the active issue (not null) to let SC manage state
        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)
        assertThat(issue).isNotNull()

        // Preference should remain intact
        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(dismissTime)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(1)
    }

    @Test
    fun getIssue_exceededMaxDismissCount_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("last_dismiss_time", currentTime)
            .putInt("dismiss_count", 4)
            .apply()

        // Permanently suppressed when dismiss count exceeds max (3)
        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)
        assertThat(issue).isNull()
    }

    @Test
    fun isSnoozeExpired_firstDismiss_7DaysInterval() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)

        // 6 days passed -> not expired
        val dismissTime6d = currentTime - Duration.ofDays(6).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime6d).putInt("dismiss_count", 1).apply()
        assertThat(controller.isSnoozeExpired()).isFalse()

        // 7 days passed -> expired
        val dismissTime7d = currentTime - Duration.ofDays(7).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime7d).putInt("dismiss_count", 1).apply()
        assertThat(controller.isSnoozeExpired()).isTrue()
    }

    @Test
    fun isSnoozeExpired_secondDismiss_14DaysInterval() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)

        // 13 days passed -> not expired
        val dismissTime13d = currentTime - Duration.ofDays(13).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime13d).putInt("dismiss_count", 2).apply()
        assertThat(controller.isSnoozeExpired()).isFalse()

        // 14 days passed -> expired
        val dismissTime14d = currentTime - Duration.ofDays(14).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime14d).putInt("dismiss_count", 2).apply()
        assertThat(controller.isSnoozeExpired()).isTrue()
    }

    @Test
    fun isSnoozeExpired_thirdDismiss_30DaysInterval() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)

        // 29 days passed -> not expired
        val dismissTime29d = currentTime - Duration.ofDays(29).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime29d).putInt("dismiss_count", 3).apply()
        assertThat(controller.isSnoozeExpired()).isFalse()

        // 30 days passed -> expired (final resurfacing)
        val dismissTime30d = currentTime - Duration.ofDays(30).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime30d).putInt("dismiss_count", 3).apply()
        assertThat(controller.isSnoozeExpired()).isTrue()
    }

    @Test
    fun isSnoozeExpired_exceededMaxDismissCount_returnsFalse() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        val dismissTime = currentTime - Duration.ofDays(35).toMillis()
        prefs.edit().putLong("last_dismiss_time", dismissTime).putInt("dismiss_count", 4).apply()

        // Permanently suppressed
        assertThat(controller.isSnoozeExpired()).isFalse()
    }

    @Test
    fun isImpressionCapped_returnsTrueWhenCountReachesMaxDismissCount() {
        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)

        prefs.edit().putInt("dismiss_count", 3).apply()
        assertThat(controller.isImpressionCapped()).isFalse()

        prefs.edit().putInt("dismiss_count", 4).apply()
        assertThat(controller.isImpressionCapped()).isTrue()
    }

    @Test
    fun clearSnoozeState_clearsBothTimestampAndCount() {
        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("last_dismiss_time", currentTime)
            .putInt("dismiss_count", 2)
            .apply()

        controller.clearSnoozeState()

        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(0L)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(0)
    }

    @Test
    fun clearCurrentSnoozeState_clearsTimestampAndKeepsCount() {
        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("last_dismiss_time", currentTime)
            .putInt("dismiss_count", 2)
            .apply()

        controller.clearCurrentSnoozeState()

        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(0L)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(2)
    }

    @Test
    fun scenario_missingScreenLock_to_eligible_to_dismiss_to_fix() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        // 1. Missing screen lock -> not eligible for biometric warning
        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt()))
            .thenReturn(true)
        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()

        // 2. User sets screen lock -> becomes eligible, gets safety issue
        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt()))
            .thenReturn(false)
        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)
        assertThat(issue).isNotNull()

        // 3. User dismisses -> recorded in SharedPreferences
        val userId = Process.myUserHandle().identifier
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(1)

        // 4. Before snooze (6 days) -> not expired
        `when`(clock.instant()).thenReturn(Instant.ofEpochMilli(currentTime + Duration.ofDays(6).toMillis()))
        assertThat(controller.isSnoozeExpired()).isFalse()

        // 5. After snooze (7 days) -> expired
        `when`(clock.instant()).thenReturn(Instant.ofEpochMilli(currentTime + Duration.ofDays(7).toMillis()))
        assertThat(controller.isSnoozeExpired()).isTrue()

        // 6. Resurfaced -> clearCurrentSnoozeState resets isSnoozeExpired but retains count
        controller.clearCurrentSnoozeState()
        assertThat(controller.isSnoozeExpired()).isFalse()
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(1)

        // 7. User enrolls biometrics -> problem fixed, clearSnoozeState called
        setupEnrollment(true, false)
        controller.clearSnoozeState()
        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(0L)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(0)
        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun scenario_impressionCapped_permanentlySuppressed() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        val userId = Process.myUserHandle().identifier

        // Dismissals 1, 2, 3
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)

        // Within limit: issue is present, impression not capped
        assertThat(controller.isImpressionCapped()).isFalse()
        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)).isNotNull()

        // 4th dismissal -> exceeds limit
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        assertThat(controller.isImpressionCapped()).isTrue()

        // Permanently suppressed: getSafetySourceIssue returns null, isSnoozeExpired returns false
        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)).isNull()
        assertThat(controller.isSnoozeExpired()).isFalse()
    }

    @Test
    fun isSnoozeExpired_notDismissed_returnsFalse() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val expired = controller.isSnoozeExpired()

        assertThat(expired).isFalse()
    }

    @Test
    fun handleDismiss_writesTimestampAndIncrementsCount() {
        val userId = Process.myUserHandle().identifier

        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(0L)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(0)

        // 1st dismiss
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(currentTime)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(1)

        // 2nd dismiss
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(2)

        // 3rd dismiss
        BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
        assertThat(prefs.getInt("dismiss_count", 0)).isEqualTo(3)
    }

    @Test
    fun getIssue_workProfile_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        `when`(userManager.isManagedProfile(anyInt())).thenReturn(true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)).isNull()
    }

    @Test
    fun getIssue_eligibleForScreenLockSafetyIssue_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt()))
            .thenReturn(true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)).isNull()
    }

    @Test
    fun getIssue_impressionCappedOnYellow_stillReturnsGreenCoaxingCard() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        val prefs = context.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        prefs.edit().putInt("dismiss_count", 4).apply()

        assertThat(controller.isImpressionCapped()).isTrue()
        // Yellow warning is capped
        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)).isNull()

        // User enrolls Face Unlock -> eligible for Green coaxing card for Fingerprint
        setupEnrollment(false, true)
        val coaxIssue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)
        assertThat(coaxIssue).isNotNull()
        assertThat(coaxIssue!!.severityLevel)
            .isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
    }
}
