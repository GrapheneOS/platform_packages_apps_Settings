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
import android.hardware.fingerprint.FingerprintManager
import android.os.Process
import android.os.UserManager
import android.safetycenter.SafetySourceData
import android.safetycenter.SafetySourceIssue
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.safetycenter.FaceSafetySource
import com.android.settings.safetycenter.FingerprintSafetySource
import com.android.settings.security.ScreenLockPreferenceDetailsUtils
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy
import org.mockito.MockitoAnnotations

@RunWith(AndroidJUnit4::class)
class BiometricsSafetySourceIssueControllerTest {

    private lateinit var context: Context
    @Mock
    private lateinit var packageManager: PackageManager
    @Mock
    private lateinit var fingerprintManager: FingerprintManager
    @Mock
    private lateinit var faceManager: FaceManager
    @Mock
    private lateinit var userManager: UserManager
    @Mock
    private lateinit var screenLockPreferenceDetailsUtils: ScreenLockPreferenceDetailsUtils

    private lateinit var controller: BiometricsSafetySourceIssueController

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        context = spy(ApplicationProvider.getApplicationContext<Context>())

        // Stub system services on our spy context
        doReturn(packageManager).`when`(context).packageManager
        doReturn(fingerprintManager).`when`(context).getSystemService(Context.FINGERPRINT_SERVICE)
        doReturn(faceManager).`when`(context).getSystemService(Context.FACE_SERVICE)
        doReturn(userManager).`when`(context).getSystemService(Context.USER_SERVICE)

        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt())).thenReturn(false)
        controller = BiometricsSafetySourceIssueController(context, screenLockPreferenceDetailsUtils)
    }

    private fun setupHardware(fingerprint: Boolean, face: Boolean) {
        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT))
            .thenReturn(fingerprint)
        `when`(fingerprintManager.isHardwareDetected).thenReturn(fingerprint)

        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)).thenReturn(face)
        `when`(faceManager.isHardwareDetected).thenReturn(face)
    }

    private fun setupEnrollment(fingerprintEnrolled: Boolean, faceEnrolled: Boolean) {
        `when`(fingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(fingerprintEnrolled)
        `when`(faceManager.hasEnrolledTemplates(anyInt())).thenReturn(faceEnrolled)
    }

    @Test
    fun getIssue_bothEnrolled_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(true, true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun getIssue_bothSupported_neitherEnrolled_fpSource_returnsCombined() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        val expectedTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_title
        )
        val expectedSummary = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )
        val expectedFaceLabel = context.getString(
            R.string.biometric_safety_issue_setup_face_action_title
        )
        val expectedFpLabel = context.getString(
            R.string.biometric_safety_issue_setup_fingerprint_action_title
        )
        val expectedNotifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_notification_title
        )
        val expectedNotifText = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_face_text
        )

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNotNull()
        assertThat(issue!!.id)
            .isEqualTo(BiometricsSafetySourceIssueController.BIOMETRIC_UNLOCK_ISSUE_ID)
        assertThat(issue.severityLevel)
            .isEqualTo(SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION)

        // Title and Subtitle
        assertThat(issue.title.toString()).isEqualTo(expectedTitle)
        assertThat(issue.summary.toString()).isEqualTo(expectedSummary)

        // Combined case should have 2 actions: Face and Fingerprint
        assertThat(issue.actions).hasSize(2)

        val action1 = issue.actions[0]
        assertThat(action1.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FACE_UNLOCK)
        assertThat(action1.label.toString()).isEqualTo(expectedFaceLabel)

        val action2 = issue.actions[1]
        assertThat(action2.id)
            .isEqualTo(BiometricsSafetySourceIssueController.ACTION_SET_FINGERPRINT_UNLOCK)
        assertThat(action2.label.toString()).isEqualTo(expectedFpLabel)

        // Notification
        assertThat(issue.customNotification).isNotNull()
        assertThat(issue.customNotification!!.title.toString()).isEqualTo(expectedNotifTitle)
        assertThat(issue.customNotification!!.text.toString()).isEqualTo(expectedNotifText)
    }

    @Test
    fun getIssue_bothSupported_neitherEnrolled_faceSource_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)

        // Tier 2 routing: Face source should return null when both are missing
        // (Fingerprint handles it)
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun getIssue_onlyFpSupported_notEnrolled_fpSource_returnsFpIssue() {
        setupHardware(true, false) // only fingerprint
        setupEnrollment(false, false)

        val expectedTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_title
        )
        val expectedSummary = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_text
        )
        val expectedLabel = context.getString(
            R.string.biometric_safety_issue_setup_action_title
        )
        val expectedNotifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_fingerprint_title
        )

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
    }

    @Test
    fun getIssue_bothSupported_faceEnrolled_fpNotEnrolled_fpSource_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, true) // face enrolled, FP not

        val issue = controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNull()
    }

    @Test
    fun getIssue_onlyFaceSupported_notEnrolled_faceSource_returnsFaceIssue() {
        setupHardware(false, true) // only face
        setupEnrollment(false, false)

        val expectedTitle = context.getString(
            R.string.biometric_safety_issue_enroll_face_title
        )
        val expectedSummary = context.getString(
            R.string.biometric_safety_issue_enroll_face_text
        )
        val expectedLabel = context.getString(
            R.string.biometric_safety_issue_setup_action_title
        )
        val expectedNotifTitle = context.getString(
            R.string.biometric_safety_issue_enroll_face_title
        )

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
    }

    @Test
    fun getIssue_bothSupported_fpEnrolled_faceNotEnrolled_faceSource_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(true, false) // FP enrolled, face not

        val issue = controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID)

        assertThat(issue).isNull()
    }

    @Test
    fun getIssue_eligibleForScreenLockSafetyIssue_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        // Mock that the user IS eligible for screen lock safety issue (e.g. no screen lock)
        `when`(screenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(anyInt())).thenReturn(true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }

    @Test
    fun getIssue_workProfile_returnsNull() {
        setupHardware(true, true)
        setupEnrollment(false, false)
        `when`(userManager.isManagedProfile(anyInt())).thenReturn(true)

        assertThat(controller.getSafetySourceIssue(FingerprintSafetySource.SAFETY_SOURCE_ID))
            .isNull()
        assertThat(controller.getSafetySourceIssue(FaceSafetySource.SAFETY_SOURCE_ID))
            .isNull()
    }
}
