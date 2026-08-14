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

package com.android.settings.biometrics.fingerprint

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.UserInfo
import android.hardware.fingerprint.FingerprintManager
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import com.android.settings.testutils.shadow.ShadowUtils
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledForUserException
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.HardwareUnsupportedException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.stub
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@Config(
    shadows =
        [
            SettingsShadowResources::class,
            ShadowUtils::class,
            ShadowRestrictedLockUtilsInternal::class,
        ]
)
@RunWith(AndroidJUnit4::class)
class FingerprintSettingsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Mock private lateinit var fingerprintManager: FingerprintManager
    private lateinit var mockUserManager: UserManager

    private lateinit var tester: ApiTester
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val primaryUser = UserHandle.of(0)
    private val workProfileUser = UserHandle.of(10)
    private val privateSpaceUser = UserHandle.of(12)

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        ShadowUtils.reset()
        ShadowRestrictedLockUtilsInternal.reset()
        ShadowUtils.setFingerprintManager(fingerprintManager)

        mockUserManager = mock(UserManager::class.java)
        val shadowApp = shadowOf(context as Application)
        shadowApp.setSystemService(Context.USER_SERVICE, mockUserManager)

        val primaryUserInfo =
            UserInfo(0, "Primary", 0).apply { userType = UserManager.USER_TYPE_FULL_SYSTEM }
        val workProfileInfo =
            UserInfo(10, "Work", 0).apply { userType = UserManager.USER_TYPE_PROFILE_MANAGED }
        val privateSpaceInfo =
            UserInfo(12, "Private Space", 0).apply {
                userType = "android.os.usertype.profile.PRIVATE"
            }

        mockUserManager.stub {
            on { userProfiles } doReturn listOf(primaryUser, workProfileUser)
            on { isProfile(0) } doReturn false
            on { isProfile(10) } doReturn true
            on { isProfile(12) } doReturn true
            on { isManagedProfile(0) } doReturn false
            on { isManagedProfile(10) } doReturn true
            on { isManagedProfile(12) } doReturn false
            on { getUserInfo(0) } doReturn primaryUserInfo
            on { getUserInfo(10) } doReturn workProfileInfo
            on { getUserInfo(12) } doReturn privateSpaceInfo
        }

        fingerprintManager.stub {
            on { isHardwareDetected } doReturn true
            on { hasEnrolledFingerprints(anyInt()) } doReturn true
            on { hasEnrolledFingerprints() } doReturn true
        }

        tester = ApiTester(FingerprintSettingsApiScreen())
    }

    @After
    fun tearDown() {
        ShadowUtils.reset()
        ShadowRestrictedLockUtilsInternal.reset()
        Settings.Secure.putString(
            context.contentResolver,
            "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_package",
            null,
        )
        Settings.Secure.putString(
            context.contentResolver,
            "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_class",
            null,
        )
    }

    private fun createTesterForUser(user: UserHandle): ApiTester {
        val userContext =
            object : ContextWrapper(context) {
                override fun getUserId(): Int = user.identifier

                override fun getUser(): UserHandle = user

                override fun getSystemService(name: String): Any? {
                    if (Context.USER_SERVICE == name) {
                        return mockUserManager
                    }
                    return super.getSystemService(name)
                }
            }
        return ApiTester(FingerprintSettingsApiScreen(), userContext)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_primaryUser_hasHardware_isNotNull() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_noHardware_throwsHardwareUnsupportedException() {
        fingerprintManager.stub { on { isHardwareDetected } doReturn false }
        assertFailsWith<HardwareUnsupportedException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_primaryUser_disabledByAdmin_throwsEnterpriseRestrictionException() {
        ShadowRestrictedLockUtilsInternal.setKeyguardDisabledFeatures(
            DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT
        )
        assertFailsWith<EnterpriseRestrictionException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_primaryUser_parentConsentRequired_throwsEnterpriseRestrictionException() {
        ReflectionHelpers.setStaticField(Build::class.java, "IS_USERDEBUG", true)
        try {
            Settings.Secure.putString(
                context.contentResolver,
                "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_package",
                "com.test.parental",
            )
            Settings.Secure.putString(
                context.contentResolver,
                "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_class",
                "com.test.parental.Activity",
            )
            assertFailsWith<EnterpriseRestrictionException> { tester.getLaunchIntent() }
        } finally {
            ReflectionHelpers.setStaticField(Build::class.java, "IS_USERDEBUG", false)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_workProfileUser_hasHardware_isNotNull() {
        val workTester = createTesterForUser(workProfileUser)
        assertThat(workTester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_workProfileUser_disabledByAdmin_throwsEnterpriseRestrictionException() {
        val workTester = createTesterForUser(workProfileUser)
        ShadowRestrictedLockUtilsInternal.setKeyguardDisabledFeatures(
            DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT
        )
        assertFailsWith<EnterpriseRestrictionException> { workTester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_workProfileUser_parentConsentRequired_doesNotThrow() {
        ReflectionHelpers.setStaticField(Build::class.java, "IS_USERDEBUG", true)
        try {
            Settings.Secure.putString(
                context.contentResolver,
                "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_package",
                "com.test.parental",
            )
            Settings.Secure.putString(
                context.contentResolver,
                "android.hardware.biometrics.ParentalControlsUtilsInternal.require_consent_class",
                "com.test.parental.Activity",
            )
            val workTester = createTesterForUser(workProfileUser)
            assertThat(workTester.getLaunchIntent()).isNotNull()
        } finally {
            ReflectionHelpers.setStaticField(Build::class.java, "IS_USERDEBUG", false)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_unsupportedProfile_throwsDisabledForUserException() {
        val privateSpaceTester = createTesterForUser(privateSpaceUser)
        assertFailsWith<DisabledForUserException> { privateSpaceTester.getLaunchIntent() }
    }
}
