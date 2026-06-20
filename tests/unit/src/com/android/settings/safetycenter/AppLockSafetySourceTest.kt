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

package com.android.settings.safetycenter

import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricEnrollmentStatus
import android.hardware.biometrics.BiometricManager
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.safetycenter.SafetyEvent
import android.safetycenter.SafetyEvent.SAFETY_EVENT_TYPE_REFRESH_REQUESTED
import android.safetycenter.SafetySourceData
import android.security.Flags
import androidx.test.core.app.ApplicationProvider
import com.android.internal.widget.LockPatternUtils
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(TestParameterInjector::class)
class AppLockSafetySourceTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Mock lateinit var safetyCenterManagerWrapper: SafetyCenterManagerWrapper
    @Mock lateinit var userManager: UserManager
    @Mock lateinit var supervisionManager: SupervisionManager
    @Mock lateinit var biometricManager: BiometricManager
    @Mock lateinit var lockPatternUtils: LockPatternUtils
    @Mock lateinit var context: Context
    @Mock lateinit var packageManager: PackageManager

    private val applicationContext: Context = ApplicationProvider.getApplicationContext()
    private val refreshSafetyEvent =
        SafetyEvent.Builder(SAFETY_EVENT_TYPE_REFRESH_REQUESTED)
            .setRefreshBroadcastId(AppLockSafetySource.SAFETY_SOURCE_ID)
            .build()
    private val testUserId = UserHandle.myUserId()
    private var originalAppLockDiscoveredState: Int =
        Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL

    @Before
    fun setUp() {
        SafetyCenterManagerWrapper.sInstance = safetyCenterManagerWrapper
        whenever(safetyCenterManagerWrapper.isEnabled(any())).thenReturn(true)
        setupMockContext()
        setupMockUser(isManaged = false, isSupervised = false)
        setupMockCredentials(credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN)
        originalAppLockDiscoveredState =
            Settings.Secure.getIntForUser(
                applicationContext.contentResolver,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
                testUserId,
            )
        setAppLockDiscoveredState(Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL)
    }

    @After
    fun tearDown() {
        SafetyCenterManagerWrapper.sInstance = null
        setAppLockDiscoveredState(originalAppLockDiscoveredState)
    }

    @Test
    @DisableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun refreshSafetySources_featureFlagsDisabled_setsNullData() {
        verifySetsSafetySourceDataToNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun refreshSafetySources_whenAlreadyDiscovered_setsNullData() {
        setAppLockDiscoveredState(Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_DISCOVERED)

        verifySetsSafetySourceDataToNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun refreshSafetySources_whenUserIsManaged_setsNullData() {
        setupMockUser(isManaged = true)

        verifySetsSafetySourceDataToNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun refreshSafetySources_whenUserIsSupervised_setsNullData() {
        setupMockUser(isSupervised = true)

        verifySetsSafetySourceDataToNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun refreshSafetySources_eligibleUser_setsPromoData() {
        val data = getSafetySourceDataAndVerify()
        val issue = data.issues[0]
        assertThat(issue.title).isEqualTo(getTargetString(PROMO_CARD_TITLE))
        assertThat(issue.severityLevel).isEqualTo(SafetySourceData.SEVERITY_LEVEL_INFORMATION)
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun refreshSafetySources_eligibleUser_setsPromoDataWithCorrectDesc(
        @TestParameter testCase: PromoCardDescTestCase
    ) {
        setupMockCredentials(
            credentialType = testCase.credentialType,
            fingerprintCount = testCase.fingerprintCount,
            faceCount = testCase.faceCount,
            fingerprintStrength = testCase.fingerprintStrength,
            faceStrength = testCase.faceStrength,
        )

        val data = getSafetySourceDataAndVerify()
        val issue = data.issues[0]
        assertThat(issue.summary).isEqualTo(getTargetString(testCase.expectedStringResId))
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun setSafetySourceData_actionLaunchesAppLockSettings() {
        val data = getSafetySourceDataAndVerify()
        val actionIntent = data.issues[0].actions[0].pendingIntent.intent
        assertThat(actionIntent.action).isEqualTo(Settings.ACTION_APP_LOCK_SETTINGS)
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun receiver_onReceive_dismissAction_marksAppLockSettingsDiscovered() {
        val intent = Intent(AppLockSafetySource.ACTION_DISMISS_APP_LOCK_PROMO)
        val receiver = AppLockSafetySource.Receiver()

        receiver.onReceive(context, intent)

        val state =
            Settings.Secure.getIntForUser(
                applicationContext.contentResolver,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
                testUserId,
            )
        assertThat(state).isEqualTo(Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_DISCOVERED)
    }

    @Test
    @EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
    fun receiver_onReceive_dismissAction_safetyCenterDisabled_doesNotMarkDiscovered() {
        whenever(safetyCenterManagerWrapper.isEnabled(context)).thenReturn(false)
        val intent = Intent(AppLockSafetySource.ACTION_DISMISS_APP_LOCK_PROMO)
        val receiver = AppLockSafetySource.Receiver()

        receiver.onReceive(context, intent)

        val state =
            Settings.Secure.getIntForUser(
                applicationContext.contentResolver,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
                testUserId,
            )
        assertThat(state).isEqualTo(Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL)
    }

    private fun setAppLockDiscoveredState(state: Int) {
        Settings.Secure.putIntForUser(
            applicationContext.contentResolver,
            Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
            state,
            testUserId,
        )
    }

    private fun setupMockContext() {
        whenever(context.packageManager).thenReturn(packageManager)
        whenever(context.contentResolver).thenReturn(applicationContext.contentResolver)
        whenever(context.resources).thenReturn(applicationContext.resources)
        whenever(context.packageName).thenReturn(applicationContext.packageName)
        whenever(context.attributionTag).thenReturn(applicationContext.attributionTag)
        whenever(context.user).thenReturn(UserHandle.of(testUserId))
        whenever(context.userId).thenReturn(testUserId)

        whenever(context.getSystemServiceName(UserManager::class.java))
            .thenReturn(Context.USER_SERVICE)
        whenever(context.getSystemServiceName(BiometricManager::class.java))
            .thenReturn(Context.BIOMETRIC_SERVICE)
        whenever(context.getSystemServiceName(SupervisionManager::class.java))
            .thenReturn(Context.SUPERVISION_SERVICE)

        whenever(context.getSystemService(Context.USER_SERVICE)).thenReturn(userManager)
        whenever(context.getSystemService(Context.BIOMETRIC_SERVICE)).thenReturn(biometricManager)
        whenever(context.getSystemService(Context.SUPERVISION_SERVICE))
            .thenReturn(supervisionManager)
    }

    private fun setupMockUser(isManaged: Boolean = false, isSupervised: Boolean = false) {
        whenever(userManager.isManagedProfile(testUserId)).thenReturn(isManaged)
        whenever(userManager.isProfile).thenReturn(isManaged)
        whenever(supervisionManager.isSupervisionEnabledForUser(testUserId))
            .thenReturn(isSupervised)
    }

    private fun setupMockCredentials(
        credentialType: Int,
        fingerprintCount: Int = 0,
        faceCount: Int = 0,
        fingerprintStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
        faceStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ) {
        whenever(lockPatternUtils.getCredentialTypeForUser(testUserId)).thenReturn(credentialType)
        val enrollmentMap = mutableMapOf<Int, BiometricEnrollmentStatus>()
        if (fingerprintCount > 0) {
            enrollmentMap[BiometricManager.TYPE_FINGERPRINT] =
                BiometricEnrollmentStatus(fingerprintStrength, fingerprintCount)
        }
        if (faceCount > 0) {
            enrollmentMap[BiometricManager.TYPE_FACE] =
                BiometricEnrollmentStatus(faceStrength, faceCount)
        }
        whenever(biometricManager.enrollmentStatus).thenReturn(enrollmentMap)
    }

    private fun verifySetsSafetySourceDataToNull() {
        AppLockSafetySource.setSafetySourceData(
            context,
            refreshSafetyEvent,
            biometricManager,
            lockPatternUtils,
        )

        verify(safetyCenterManagerWrapper)
            .setSafetySourceData(
                eq(context),
                eq(AppLockSafetySource.SAFETY_SOURCE_ID),
                eq(null),
                eq(refreshSafetyEvent),
            )
    }

    private fun getSafetySourceDataAndVerify(): SafetySourceData {
        AppLockSafetySource.setSafetySourceData(
            context,
            refreshSafetyEvent,
            biometricManager,
            lockPatternUtils,
        )

        val captor = argumentCaptor<SafetySourceData>()
        verify(safetyCenterManagerWrapper)
            .setSafetySourceData(
                eq(context),
                eq(AppLockSafetySource.SAFETY_SOURCE_ID),
                captor.capture(),
                eq(refreshSafetyEvent),
            )
        return captor.firstValue
    }

    private fun getTargetString(resName: String): String {
        val resId =
            applicationContext.resources.getIdentifier(
                resName,
                "string",
                applicationContext.packageName,
            )
        if (resId == 0) {
            throw IllegalArgumentException("Resource not found: $resName")
        }
        return applicationContext.getString(resId)
    }

    enum class PromoCardDescTestCase(
        val fingerprintCount: Int,
        val faceCount: Int,
        val credentialType: Int,
        val expectedStringResId: String,
        val fingerprintStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
        val faceStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ) {
        // Group 1: Biometrics None
        PIN_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_PIN,
        ),
        PATTERN_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = DESC_PATTERN,
        ),
        PASSWORD_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = DESC_PASSWORD,
        ),

        // Group 2: Biometrics FP (Single)
        FP_PIN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FP_PIN,
        ),
        FP_PATTERN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = DESC_FP_PATTERN,
        ),
        FP_PASSWORD(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = DESC_FP_PASSWORD,
        ),

        // Group 3: Biometrics Face (Single)
        FACE_PIN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FACE_PIN,
        ),
        FACE_PATTERN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = DESC_FACE_PATTERN,
        ),
        FACE_PASSWORD(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = DESC_FACE_PASSWORD,
        ),

        // Group 4: Biometrics Both (Single)
        FP_FACE_PIN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FP_FACE_PIN,
        ),
        FP_FACE_PATTERN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = DESC_FP_FACE_PATTERN,
        ),
        FP_FACE_PASSWORD(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = DESC_FP_FACE_PASSWORD,
        ),

        // Group 5: Biometrics Multiple (2 FPs, 2 Faces)
        FP_MULTIPLE_PIN(
            fingerprintCount = 2,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FP_PIN,
        ),
        FACE_MULTIPLE_PIN(
            fingerprintCount = 0,
            faceCount = 2,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FACE_PIN,
        ),
        FP_FACE_MULTIPLE_PIN(
            fingerprintCount = 2,
            faceCount = 2,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FP_FACE_PIN,
        ),

        // Group 6: Weak / Convenience Biometrics
        FP_WEAK_PIN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_PIN,
            fingerprintStrength = BiometricManager.Authenticators.BIOMETRIC_WEAK,
        ),
        FACE_CONVENIENCE_PIN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_PIN,
            faceStrength = BiometricManager.Authenticators.BIOMETRIC_CONVENIENCE,
        ),
        FP_WEAK_FACE_STRONG_PIN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = DESC_FACE_PIN,
            fingerprintStrength = BiometricManager.Authenticators.BIOMETRIC_WEAK,
        ),

        // Group 7: Fallbacks
        MISSING_LOCK(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_NONE,
            expectedStringResId = DESC_MISSING_LOCK,
        ),
    }

    companion object {
        private const val PROMO_CARD_TITLE = "app_lock_settings_promo_card_title"
        private const val DESC_MISSING_LOCK =
            "app_lock_settings_promo_card_description_missing_lock"
        private const val DESC_PIN = "app_lock_settings_promo_card_description_pin"
        private const val DESC_FP_PIN = "app_lock_settings_promo_card_description_fp_pin"
        private const val DESC_FACE_PIN = "app_lock_settings_promo_card_description_face_pin"
        private const val DESC_FP_FACE_PIN = "app_lock_settings_promo_card_description_fp_face_pin"
        private const val DESC_PATTERN = "app_lock_settings_promo_card_description_pattern"
        private const val DESC_FP_PATTERN = "app_lock_settings_promo_card_description_fp_pattern"
        private const val DESC_FACE_PATTERN =
            "app_lock_settings_promo_card_description_face_pattern"
        private const val DESC_FP_FACE_PATTERN =
            "app_lock_settings_promo_card_description_fp_face_pattern"
        private const val DESC_PASSWORD = "app_lock_settings_promo_card_description_password"
        private const val DESC_FP_PASSWORD = "app_lock_settings_promo_card_description_fp_password"
        private const val DESC_FACE_PASSWORD =
            "app_lock_settings_promo_card_description_face_password"
        private const val DESC_FP_FACE_PASSWORD =
            "app_lock_settings_promo_card_description_fp_face_password"
    }
}
