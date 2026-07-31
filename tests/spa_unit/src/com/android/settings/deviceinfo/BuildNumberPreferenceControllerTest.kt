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

package com.android.settings.deviceinfo

import android.app.Activity
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.app.admin.PolicyEnforcementInfo
import android.app.ecm.EnhancedConfirmationManager
import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.CheckFlagsRule
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.fragment.app.FragmentActivity
import androidx.preference.Preference
import androidx.test.annotation.UiThreadTest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.core.InstrumentedPreferenceFragment
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settingslib.development.DevelopmentSettingsEnabler
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class BuildNumberPreferenceControllerTest {
    @get:Rule val checkFlagsRule: CheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule()

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val enhancedConfirmationManager = mock<EnhancedConfirmationManager>()

    private val fragment =
        mock<InstrumentedPreferenceFragment>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)
    private val fragmentActivity = mock<FragmentActivity>()
    private val userManager = mock<UserManager>()
    private val biometricManager = mock<BiometricManager>()
    private val devicePolicyManager = mock<DevicePolicyManager>()
    private val supervisionManager = mock<SupervisionManager>()

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            on { getSystemService(Context.USER_SERVICE) } doReturn userManager
            on { getSystemService(UserManager::class.java) } doReturn userManager
            on { getSystemService(EnhancedConfirmationManager::class.java) } doReturn
                enhancedConfirmationManager
            on { getSystemService(BiometricManager::class.java) } doReturn biometricManager
            on { getSystemService(Context.DEVICE_POLICY_SERVICE) } doReturn devicePolicyManager
            on { getSystemService(DevicePolicyManager::class.java) } doReturn devicePolicyManager
            on { getSystemService(Context.SUPERVISION_SERVICE) } doReturn supervisionManager
            on { getSystemService(SupervisionManager::class.java) } doReturn supervisionManager
            doNothing().whenever(mock).startActivity(any())
        }

    private val factory = FakeFeatureFactory()

    private val controller = spy(BuildNumberPreferenceController(context, KEY_BUILD_NUMBER))

    private lateinit var preference: Preference

    @Before
    fun setUp() {
        whenever(fragment.activity).thenReturn(fragmentActivity)
        whenever(fragmentActivity.getSystemService(Context.USER_SERVICE)).thenReturn(userManager)
        whenever(fragmentActivity.getSystemService(UserManager::class.java)).thenReturn(userManager)

        val userId = context.userId
        whenever(userManager.getCredentialOwnerProfile(userId)).thenReturn(userId)
        whenever(userManager.getProfileIdsWithDisabled(userId)).thenReturn(intArrayOf(userId))

        whenever(
                biometricManager.canAuthenticate(
                    userId,
                    BiometricManager.Authenticators.IDENTITY_CHECK,
                )
            )
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)

        controller.setHost(fragment)

        preference = Preference(context).apply { key = controller.preferenceKey }
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, false)
        Settings.Global.putInt(context.contentResolver, Settings.Global.DEVICE_PROVISIONED, 1)

        val defaultPolicyInfo = mock<PolicyEnforcementInfo>()
        whenever(devicePolicyManager.getEnforcingAdminsForPolicy(any<String>(), anyInt()))
            .thenReturn(defaultPolicyInfo)

        controller.onStart()
    }

    @Test
    fun handlePrefTreeClick_onlyHandleBuildNumberPref() {
        assertThat(controller.handlePreferenceTreeClick(mock())).isFalse()
    }

    @Test
    fun handlePrefTreeClick_notAdminUser_notDemoUser_doNothing() {
        whenever(userManager.isAdminUser).thenReturn(false)
        whenever(userManager.isDemoUser).thenReturn(false)

        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()
    }

    @Test
    fun handlePrefTreeClick_isAdminUser_notDemoUser_handleBuildNumberPref() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)

        assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
    }

    @Test
    fun handlePrefTreeClick_notAdminUser_isDemoUser_handleBuildNumberPref() {
        whenever(userManager.isAdminUser).thenReturn(false)
        whenever(userManager.isDemoUser).thenReturn(true)

        assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
    }

    @Test
    fun handlePrefTreeClick_deviceNotProvisioned_doNothing() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)

        Settings.Global.putInt(context.contentResolver, Settings.Global.DEVICE_PROVISIONED, 0)

        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()
        verify(factory.metricsFeatureProvider)
            .action(any(), eq(MetricsProto.MetricsEvent.ACTION_SETTINGS_BUILD_NUMBER_PREF))
    }

    @Test
    fun handlePrefTreeClick_isMonkeyRun_doNothing() {
        whenever(controller.isUserAMonkey()).thenReturn(true)
        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()
    }

    @Test
    fun handlePrefTreeClick_userHasRestriction_doNothing() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(true)

        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()
        verify(factory.metricsFeatureProvider)
            .action(any(), eq(MetricsProto.MetricsEvent.ACTION_SETTINGS_BUILD_NUMBER_PREF))
    }

    @Test
    @UiThreadTest
    @DisableFlags(Flags.FLAG_UNKNOWN_CALL_DEVELOPER_OPTIONS_BLOCKING)
    fun handlePrefTreeClick_unknownCallDeveloperOptionsBlockingDisabled() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(false)

        repeat(BuildNumberPreferenceController.TAPS_TO_BE_A_DEVELOPER) {
            assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
        }

        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isTrue()
        verify(enhancedConfirmationManager, never()).isRestricted(anyString(), anyString())
    }

    @Test
    @UiThreadTest
    @EnableFlags(Flags.FLAG_UNKNOWN_CALL_DEVELOPER_OPTIONS_BLOCKING)
    fun handlePrefTreeClick_ecmNotRestricted() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(false)
        whenever(enhancedConfirmationManager.isRestricted(anyString(), anyString()))
            .thenReturn(false)

        repeat(BuildNumberPreferenceController.TAPS_TO_BE_A_DEVELOPER) {
            assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
        }

        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isTrue()
        verify(context, never()).startActivity(any())
    }

    @Test
    @UiThreadTest
    @EnableFlags(Flags.FLAG_UNKNOWN_CALL_DEVELOPER_OPTIONS_BLOCKING)
    fun handlePrefTreeClick_ecmRestricted_startDialogActivityAndReturnFalse() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(false)
        whenever(enhancedConfirmationManager.isRestricted(anyString(), anyString()))
            .thenReturn(true)
        val intent = Intent("test_action")
        whenever(
                enhancedConfirmationManager.createRestrictedSettingDialogIntent(
                    anyString(),
                    anyString(),
                )
            )
            .thenReturn(intent)

        repeat(BuildNumberPreferenceController.TAPS_TO_BE_A_DEVELOPER) {
            assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
        }

        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isFalse()
        verify(context).startActivity(intent)
    }

    @Test
    fun onActivityResult_notConfirmPasswordRequest_doNothing() {
        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_PASSWORD_FOR_DEV_PREF + 3,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isFalse()
        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isFalse()
    }

    @Test
    fun onActivityResult_confirmPasswordRequestFailed_doNotEnableDevPref() {
        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_PASSWORD_FOR_DEV_PREF,
                Activity.RESULT_CANCELED,
                null,
            )

        assertThat(activityResultHandled).isTrue()
        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isFalse()
    }

    @Test
    fun onActivityResult_confirmPasswordRequestCompleted_launchBiometricPrompt() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(
                biometricManager.canAuthenticate(
                    context.userId,
                    BiometricManager.Authenticators.IDENTITY_CHECK,
                )
            )
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_PASSWORD_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isTrue()
        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isFalse()
        verify(fragment)
            .startActivityForResult(
                any(),
                eq(BuildNumberPreferenceController.REQUEST_IDENTITY_CHECK_FOR_DEV_PREF),
            )
    }

    @Test
    @UiThreadTest
    fun onActivityResult_confirmPasswordRequestCompleted_mandatoryBiometricsError() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(
                biometricManager.canAuthenticate(
                    context.userId,
                    BiometricManager.Authenticators.IDENTITY_CHECK,
                )
            )
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_IDENTITY_CHECK_NOT_ACTIVE)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_PASSWORD_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isTrue()
        verify(fragment, never())
            .startActivityForResult(
                any(),
                eq(BuildNumberPreferenceController.REQUEST_IDENTITY_CHECK_FOR_DEV_PREF),
            )
    }

    @Test
    @UiThreadTest
    fun onActivityResult_confirmPasswordRequestCompleted_biometricHardwareError() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(
                biometricManager.canAuthenticate(
                    context.userId,
                    BiometricManager.Authenticators.IDENTITY_CHECK,
                )
            )
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_PASSWORD_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isTrue()
        verify(fragment)
            .startActivityForResult(
                any(),
                eq(BuildNumberPreferenceController.REQUEST_IDENTITY_CHECK_FOR_DEV_PREF),
            )
    }

    @Test
    @UiThreadTest
    fun onActivityResult_confirmBiometricAuthentication_enableDevPref() {
        whenever(userManager.isAdminUser).thenReturn(true)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_IDENTITY_CHECK_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isTrue()
        assertThat(DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context)).isTrue()
    }

    @Test
    @UiThreadTest
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_DEV_OPTIONS_RESTRICTION_OVERRIDE)
    fun handlePreferenceTreeClick_supervisionOnlyRestrictionAndNotConfirmed_shouldLaunchBypassIntent() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(true)
        val intent = Intent("confirm_credential_action")
        whenever(supervisionManager.createConfirmSupervisionCredentialsIntent()).thenReturn(intent)

        val mockInfo = mock<PolicyEnforcementInfo>()
        val userId = context.userId
        whenever(
                devicePolicyManager.getEnforcingAdminsForPolicy(
                    eq(
                        DevicePolicyIdentifiers.getIdentifierForUserRestriction(
                            UserManager.DISALLOW_DEBUGGING_FEATURES
                        )
                    ),
                    eq(userId),
                )
            )
            .thenReturn(mockInfo)
        whenever(mockInfo.isOnlyEnforcedBySupervision).thenReturn(true)
        whenever(mockInfo.isOnlyEnforcedBySupervisionSystemEntity).thenReturn(true)

        repeat(BuildNumberPreferenceController.TAPS_TO_BE_A_DEVELOPER - 1) {
            assertThat(controller.handlePreferenceTreeClick(preference)).isTrue()
        }

        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()

        verify(fragment)
            .startActivityForResult(
                any(),
                eq(BuildNumberPreferenceController.REQUEST_CONFIRM_SUPERVISION_FOR_DEV_PREF),
            )
    }

    @Test
    @UiThreadTest
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_DEV_OPTIONS_RESTRICTION_OVERRIDE)
    fun handlePreferenceTreeClick_supervisionOnlyRestrictionAndNotConfirmed_flagDisabled_shouldNotLaunchBypassIntent() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(true)

        val mockInfo = mock<PolicyEnforcementInfo>()
        val userId = context.userId
        whenever(
                devicePolicyManager.getEnforcingAdminsForPolicy(
                    eq(
                        DevicePolicyIdentifiers.getIdentifierForUserRestriction(
                            UserManager.DISALLOW_DEBUGGING_FEATURES
                        )
                    ),
                    eq(userId),
                )
            )
            .thenReturn(mockInfo)
        whenever(mockInfo.isOnlyEnforcedBySupervision).thenReturn(true)
        whenever(mockInfo.isOnlyEnforcedBySupervisionSystemEntity).thenReturn(true)

        assertThat(controller.handlePreferenceTreeClick(preference)).isFalse()

        verify(fragment, never()).startActivityForResult(any(), anyInt())
    }

    @Test
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_DEV_OPTIONS_RESTRICTION_OVERRIDE)
    fun onActivityResult_confirmSupervisionSuccess_flagDisabled_shouldReturnFalse() {
        whenever(userManager.isAdminUser).thenReturn(true)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_SUPERVISION_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isFalse()
    }

    @Test
    @UiThreadTest
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_DEV_OPTIONS_RESTRICTION_OVERRIDE)
    fun onActivityResult_confirmSupervisionSuccess_flagEnabled_shouldReturnTrue() {
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.isDemoUser).thenReturn(false)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))
            .thenReturn(true)

        val mockInfo = mock<PolicyEnforcementInfo>()
        val userId = context.userId
        whenever(
                devicePolicyManager.getEnforcingAdminsForPolicy(
                    eq(
                        DevicePolicyIdentifiers.getIdentifierForUserRestriction(
                            UserManager.DISALLOW_DEBUGGING_FEATURES
                        )
                    ),
                    eq(userId),
                )
            )
            .thenReturn(mockInfo)
        whenever(mockInfo.isOnlyEnforcedBySupervision).thenReturn(true)
        whenever(mockInfo.isOnlyEnforcedBySupervisionSystemEntity).thenReturn(true)

        val activityResultHandled =
            controller.onActivityResult(
                BuildNumberPreferenceController.REQUEST_CONFIRM_SUPERVISION_FOR_DEV_PREF,
                Activity.RESULT_OK,
                null,
            )

        assertThat(activityResultHandled).isTrue()
    }

    companion object {
        private const val KEY_BUILD_NUMBER = "build_number"
    }
}
