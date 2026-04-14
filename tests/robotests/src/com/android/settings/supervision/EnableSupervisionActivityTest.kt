/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.android.settings.supervision

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.app.supervision.SupervisionManager
import android.app.supervision.flags.Flags
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.content.pm.UserInfo
import android.os.Looper
import android.os.UserManager
import android.os.UserManager.USER_TYPE_PROFILE_SUPERVISING
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Secure.USER_SETUP_COMPLETE
import android.provider.Settings.Secure.putInt
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.google.common.truth.Truth.assertThat
import java.util.function.Consumer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowDialog

@Config(shadows = [SettingsShadowResources::class])
@RunWith(AndroidJUnit4::class)
@EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
class EnableSupervisionActivityTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockSupervisionManager = mock<SupervisionManager>()
    private val mockRoleManager = mock<RoleManager>()
    private val mockUserManager = mock<UserManager>()
    private val mockDevicePolicyManager = mock<DevicePolicyManager>()

    private lateinit var mActivity: EnableSupervisionActivity
    private lateinit var mActivityController: ActivityController<EnableSupervisionActivity>
    private lateinit var shadowActivity: ShadowActivity

    private val callingPackage = "com.example.caller"

    @Before
    fun setUp() {
        // Note, we have to use ActivityController (instead of ActivityScenario) in order to access
        // the activity before it is created, so we can set up various mocked responses before they
        // are referenced in onCreate.
        mActivityController = Robolectric.buildActivity(EnableSupervisionActivity::class.java)
        mActivity = mActivityController.get()

        shadowActivity = shadowOf(mActivity)
        shadowActivity.setCallingPackage(callingPackage)
        val shadowPackageManager = shadowOf(mActivity.packageManager)
        val resolveInfo =
            ResolveInfo().apply {
                activityInfo =
                    ActivityInfo().apply {
                        packageName = callingPackage
                        name = "TestActivity"
                    }
            }
        shadowPackageManager.addResolveInfoForIntent(
            Intent(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL),
            resolveInfo,
        )

        Shadow.extract<ShadowContextImpl>(mActivity.baseContext).apply {
            setSystemService(Context.DEVICE_POLICY_SERVICE, mockDevicePolicyManager)
            setSystemService(Context.SUPERVISION_SERVICE, mockSupervisionManager)
            setSystemService(Context.ROLE_SERVICE, mockRoleManager)
            setSystemService(Context.USER_SERVICE, mockUserManager)
        }
        whenever(mockSupervisionManager.hasSupervisionCredentials()).thenReturn(true)
    }

    @After
    fun teardown() {
        mActivityController.pause().stop().destroy()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_callerAcquiredSupervisionRole_EnablesSupervision() = runBlocking {
        whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))

        mActivityController.setup()

        val captor = argumentCaptor<Consumer<Boolean>>()
        verify(mockRoleManager)
            .addRoleHolderAsUser(any(), any(), any(), any(), any(), captor.capture())
        captor.firstValue.accept(true)

        verify(mockSupervisionManager).setSupervisionEnabled(true)

        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(mActivity.isFinishing).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_callerDoesNotAcquireSupervisionRole_DoesNotEnableSupervision() = runBlocking {
        whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))

        mActivityController.setup()

        val captor = argumentCaptor<Consumer<Boolean>>()
        verify(mockRoleManager)
            .addRoleHolderAsUser(any(), any(), any(), any(), any(), captor.capture())
        captor.firstValue.accept(false)
        verify(mockSupervisionManager, never()).setSupervisionEnabled(any())

        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(mActivity.isFinishing).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_NotSystemSupervisionHolderAndIsProfileOwner_flagOn_DoesNotSkipUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(RoleManager.ROLE_SYSTEM_SUPERVISION))
                .thenReturn(listOf("some.other.package"))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(true)

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_SystemSupervisionHolderAndIsProfileOwner_flagOn_SkipsUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(true)

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isTrue()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_SystemSupervisionHolderAndNotProfileOwnerAndUserSetupNotCompleted_flagOn_DoesNotSkipUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(false)
            putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, 0)

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_SystemSupervisionHolderAndIsProfileOwnerAndUserSetupComplete_SkipsUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(true)
            putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, 1)

            mActivityController.setup()

            val captor = argumentCaptor<Consumer<Boolean>>()
            verify(mockRoleManager)
                .addRoleHolderAsUser(any(), any(), any(), any(), any(), captor.capture())
            captor.firstValue.accept(true)

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isTrue()
            assertThat(ShadowDialog.getLatestDialog()).isNull()

            verify(mockSupervisionManager).setSupervisionEnabled(true)

            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
            assertThat(mActivity.isFinishing).isTrue()
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_SystemSupervisionHolderAndNotProfileOwnerAndUserSetupNotCompleted_SkipsUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(false)
            putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, 0)

            mActivityController.setup()

            val captor = argumentCaptor<Consumer<Boolean>>()
            verify(mockRoleManager)
                .addRoleHolderAsUser(any(), any(), any(), any(), any(), captor.capture())
            captor.firstValue.accept(true)

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isTrue()
            assertThat(ShadowDialog.getLatestDialog()).isNull()

            verify(mockSupervisionManager).setSupervisionEnabled(true)

            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
            assertThat(mActivity.isFinishing).isTrue()
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_CONFIRMATION_DIALOG_BYPASS)
    fun onCreate_SystemSupervisionHolderAndNotProfileOwnerAndUserSetupCompletedBypassFlagDisabled_CannotSkipUserConfirmation() =
        runBlocking {
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
            whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))
            whenever(mockDevicePolicyManager.isProfileOwnerApp(any())).thenReturn(false)
            putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, 1)
            val resourceId =
                mActivity.resources.getIdentifier(
                    "config_allowedSupervisionRolePackages",
                    "string",
                    "android",
                )
            SettingsShadowResources.overrideResource(resourceId, "some.other.package")

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()

            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
            assertThat(mActivity.isFinishing).isFalse()
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun packageInAllowedSupervisionRolePackages_isAllowed() = runBlocking {
        val resourceId =
            mActivity.resources.getIdentifier(
                "config_allowedSupervisionRolePackages",
                "string",
                "android",
            )
        SettingsShadowResources.overrideResource(
            resourceId,
            "com.example.caller;com.example.other.caller",
        )

        mActivityController.setup()

        assertThat(mActivity.isAllowedPackage(callingPackage)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun packageNotInAllowedSupervisionRolePackages_isNotAllowed() = runBlocking {
        val resourceId =
            mActivity.resources.getIdentifier(
                "config_allowedSupervisionRolePackages",
                "string",
                "android",
            )
        SettingsShadowResources.overrideResource(
            resourceId,
            "com.example.not.that.caller;com.example.other.caller",
        )

        mActivityController.setup()

        assertThat(mActivity.isAllowedPackage(callingPackage)).isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_noCredentials_noRoleApprovalMethods_startsSetupSupervisionActivity() {
        confirmSupervisionApproval(hasSupervisionCredentials = false)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_hasCredentials_noRoleApprovalMethods_doesNotStartSetupSupervisionActivity() {
        confirmSupervisionApproval(hasSupervisionCredentials = true)
    }

    private fun confirmSupervisionApproval(hasSupervisionCredentials: Boolean) {
        val intent = Intent(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        val shadowPackageManager = shadowOf(mActivity.packageManager)
        val originalResolveInfo = mActivity.packageManager.resolveActivity(intent, 0)

        try {
            shadowPackageManager.removeResolveInfosForIntent(intent, callingPackage)

            whenever(mockSupervisionManager.hasSupervisionCredentials())
                .thenReturn(hasSupervisionCredentials)
            whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))

            mActivityController.setup()

            if (hasSupervisionCredentials) {
                shadowOf(Looper.getMainLooper()).runToEndOfTasks()
                assertThat(shadowActivity.nextStartedActivity).isNull()
            } else {
                val startedIntent = shadowActivity.nextStartedActivity
                assertThat(startedIntent.component!!.className)
                    .isEqualTo(SetupSupervisionActivity::class.java.name)
            }
        } finally {
            // Restore state for other tests
            shadowPackageManager.addResolveInfoForIntent(intent, originalResolveInfo)
        }
    }

    // TODO: b/393418334 - Add show dialog tests when full versions are supported and
    //  setDeviceUpgrading faking is possible.

    private companion object {
        const val SUPERVISING_USER_ID = 5
        val SUPERVISING_USER_INFO =
            UserInfo(
                SUPERVISING_USER_ID,
                /* name */ "supervising",
                /* iconPath */ "",
                /* flags */ 0,
                USER_TYPE_PROFILE_SUPERVISING,
            )
    }
}
