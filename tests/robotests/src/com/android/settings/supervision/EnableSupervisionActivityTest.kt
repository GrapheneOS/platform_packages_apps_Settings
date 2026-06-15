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
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.content.pm.UserInfo
import android.os.Bundle
import android.os.Looper
import android.os.UserManager
import android.os.UserManager.USER_TYPE_PROFILE_SUPERVISING
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Secure.USER_SETUP_COMPLETE
import android.provider.Settings.Secure.putInt
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.google.android.setupcompat.partnerconfig.PartnerConfigHelper
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.util.WizardManagerHelper
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.R as SetupR
import com.google.android.setupdesign.util.ThemeHelper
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
import org.robolectric.shadows.ShadowContextThemeWrapper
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
        PartnerConfigHelper.applyGlifExpressiveBundle = null
        PartnerConfigHelper.suwDayNightEnabledBundle = null
        PartnerConfigHelper.resetInstance()
    }

    @Test
    fun onCreate_addsHideNonSystemOverlayMixin() {
        mActivityController.setup()

        val windowFlags = mActivity.window.attributes.privateFlags
        assertThat(windowFlags and SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
            .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
    }

    @Test
    fun onCreate_startedInNewTask_finishesWithCanceled() {
        val intent = Intent().apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        mActivityController =
            Robolectric.buildActivity(EnableSupervisionActivity::class.java, intent)
        mActivity = mActivityController.get()
        shadowActivity = shadowOf(mActivity)
        shadowActivity.setCallingPackage(callingPackage)

        mActivityController.create()

        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(mActivity.isFinishing).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_callerAcquiredSupervisionRole_flagOff_enablesSupervision() = runBlocking {
        setupSupervisingUser()

        mActivityController.setup()

        grantSupervisionRole(isSuccessful = true)
        verifySupervisionEnabled()
        verifyActivityFinishingWithResult(Activity.RESULT_OK)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_callerAcquiredSupervisionRole_enablesSupervision() = runBlocking {
        setupSupervisingUser()

        mActivityController.setup()
        acceptConfirmationDialog()

        grantSupervisionRole(isSuccessful = true)
        verifySupervisionEnabled()
        verifyActivityFinishingWithResult(Activity.RESULT_OK)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun onCreate_callerDoesNotAcquireSupervisionRole_flagOff_doesNotEnableSupervision() =
        runBlocking {
            setupSupervisingUser()

            mActivityController.setup()

            grantSupervisionRole(isSuccessful = false)
            verifySupervisionNotEnabled()
            verifyActivityFinishingWithResult(Activity.RESULT_CANCELED)
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_callerDoesNotAcquireSupervisionRole_doesNotEnableSupervision() = runBlocking {
        setupSupervisingUser()

        mActivityController.setup()
        acceptConfirmationDialog()

        grantSupervisionRole(isSuccessful = false)
        verifySupervisionNotEnabled()
        verifyActivityFinishingWithResult(Activity.RESULT_CANCELED)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_systemSupervisionHolderAndIsProfileOwnerAndUserSetupComplete_skipsUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = true, userSetupComplete = 1) {
            grantSupervisionRole(isSuccessful = true)

            verifyConfirmationSkippedAndSupervisionEnabled()
        }

    @Test
    @DisableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP,
        Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT,
    )
    fun onCreate_systemSupervisionHolderAndNotProfileOwnerAndUserSetupNotCompleted_flagOff_skipsUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = false, userSetupComplete = 0) {
            grantSupervisionRole(isSuccessful = true)

            verifyConfirmationSkippedAndSupervisionEnabled()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_systemSupervisionHolderAndNotProfileOwnerAndUserSetupNotCompleted_doesNotSkipUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = false, userSetupComplete = 0) {
            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
            assertThat(mActivity.isFinishing).isFalse()
        }

    @Test
    @DisableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP,
        Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT,
    )
    fun onCreate_noCredentials_noRoleApprovalMethods_flagOff_startsSetupSupervisionActivity() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = false,
            hasCustomApprovalMethod = false,
        ) {
            verifySetupSupervisionActivityStarted()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_noCredentials_noRoleApprovalMethods_startsSetupSupervisionActivity() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = false,
            hasCustomApprovalMethod = false,
        ) {
            acceptConfirmationDialog()
            verifySetupSupervisionActivityStarted()
        }

    @Test
    @DisableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP,
        Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT,
    )
    fun onCreate_hasCredentials_noRoleApprovalMethods_flagOff_doesNotStartSetupSupervisionActivity() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = true,
            hasCustomApprovalMethod = false,
        ) {
            verifyNoActivityStarted()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_hasCredentials_noRoleApprovalMethods_doesNotStartSetupSupervisionActivity() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = true,
            hasCustomApprovalMethod = false,
        ) {
            acceptConfirmationDialog()
            verifyNoActivityStarted()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_notSystemSupervisionHolderAndIsProfileOwner_flagOn_doesNotSkipUserConfirmation() =
        runBlocking {
            setupSupervisingUser()
            setupSystemSupervision("some.other.package")
            setupProfileOwner(callingPackage, isProfileOwner = true)

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_systemSupervisionHolderAndIsProfileOwner_flagOn_skipsUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = true, userSetupComplete = 1) {
            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isTrue()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_notSystemSupervisionHolderAndIsProfileOwnerAndUserSetupCompleted_doesNotSkipUserConfirmation() =
        runBlocking {
            setupSupervisingUser()
            setupSystemSupervision("some.other.package")
            setupProfileOwner(callingPackage, isProfileOwner = true)
            putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, 1)

            mActivityController.setup()

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    fun canSkipUserConfirmation_systemSupervisionHolderAndNotProfileOwnerAndUserSetupNotCompleted_flagOn_doesNotSkipUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = false, userSetupComplete = 0) {
            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_systemSupervisionHolderAndNotProfileOwnerAndUserSetupCompletedBypassFlagDisabled_cannotSkipUserConfirmation() =
        withSystemSupervisionRole(isProfileOwner = false, userSetupComplete = 1) {
            val resourceId =
                mActivity.resources.getIdentifier(
                    "config_allowedSupervisionRolePackages",
                    "string",
                    "android",
                )
            SettingsShadowResources.overrideResource(resourceId, "some.other.package")

            assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isFalse()

            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
            assertThat(mActivity.isFinishing).isFalse()
        }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP,
        Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT,
    )
    fun onCreate_fullScreenConsentFlagEnabled_showsFullScreenConsent() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = false,
            hasCustomApprovalMethod = false,
        ) {
            acceptConfirmationFullScreen()
            verifySetupSupervisionActivityStarted()
        }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP,
        Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT,
    )
    fun onCreate_fullScreenConsentFlagEnabled_packageNotFound_finishesWithCanceledResult() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            setupSupervisionPackage = false,
        ) {
            assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
            assertThat(mActivity.isFinishing).isTrue()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_ROLE_CONSENT_IN_USER_SETUP)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_fullScreenConsentFlagDisabled_showsDialog() =
        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasCustomApprovalMethod = false,
        ) {
            assertThat(ShadowDialog.getLatestDialog()).isNotNull()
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
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_expressiveThemeEnabled_appliesExpressiveTheme() {
        setTestConfigs(expressiveEnabled = true, dayNightEnabled = false)

        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = false,
            hasCustomApprovalMethod = false,
        ) {
            verifyThemeName(SetupR.style.SudThemeGlifExpressive_Light)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_FULL_SCREEN_CONSENT)
    fun onCreate_expressiveThemeDisabled_appliesDefaultTheme() {
        setTestConfigs(expressiveEnabled = false, dayNightEnabled = false)

        val intent =
            Intent()
                .putExtra(WizardManagerHelper.EXTRA_THEME, ThemeHelper.THEME_GLIF_V4_LIGHT)
                .putExtra(WizardManagerHelper.EXTRA_IS_SETUP_FLOW, true)
        mActivity.intent = intent

        withSystemSupervisionRole(
            isProfileOwner = false,
            userSetupComplete = 0,
            hasSupervisionCredentials = false,
            hasCustomApprovalMethod = false,
        ) {
            verifyThemeName(R.style.GlifV4Theme_Light)
        }
    }

    private fun verifyThemeName(expectedResId: Int) {
        val shadowContextThemeWrapper = Shadow.extract(mActivity) as ShadowContextThemeWrapper
        val themeResId = shadowContextThemeWrapper.callGetThemeResId()
        val actualName = mActivity.resources.getResourceName(themeResId)
        val expectedName = mActivity.resources.getResourceName(expectedResId)
        assertThat(actualName).isEqualTo(expectedName)
    }

    private fun setTestConfigs(expressiveEnabled: Boolean, dayNightEnabled: Boolean) {
        PartnerConfigHelper.resetInstance()

        val expressiveBundle = Bundle()
        expressiveBundle.putBoolean(
            PartnerConfigHelper.IS_GLIF_EXPRESSIVE_ENABLED,
            expressiveEnabled,
        )
        PartnerConfigHelper.applyGlifExpressiveBundle = expressiveBundle

        val dayNightBundle = Bundle()
        dayNightBundle.putBoolean(
            PartnerConfigHelper.IS_SUW_DAY_NIGHT_ENABLED_METHOD,
            dayNightEnabled,
        )
        PartnerConfigHelper.suwDayNightEnabledBundle = dayNightBundle
    }

    // TODO: b/393418334 - Add show dialog tests when full versions are supported and
    //  setDeviceUpgrading faking is possible.

    private fun withSystemSupervisionRole(
        isProfileOwner: Boolean,
        userSetupComplete: Int,
        hasSupervisionCredentials: Boolean = true,
        setupSupervisionPackage: Boolean = true,
        hasCustomApprovalMethod: Boolean = true,
        action: suspend () -> Unit,
    ) = runBlocking {
        val shadowPackageManager = shadowOf(mActivity.packageManager)
        val intent = Intent(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)

        if (hasCustomApprovalMethod) {
            val resolveInfo =
                ResolveInfo().apply {
                    activityInfo =
                        ActivityInfo().apply {
                            packageName = callingPackage
                            name = "TestActivity"
                        }
                }
            shadowPackageManager.addResolveInfoForIntent(intent, resolveInfo)
        } else {
            shadowPackageManager.removeResolveInfosForIntent(intent, callingPackage)
        }

        if (setupSupervisionPackage) {
            setupSupervisionPackageInfo()
        }
        setupSupervisingUser()
        setupSystemSupervision(callingPackage)
        setupProfileOwner(callingPackage, isProfileOwner = isProfileOwner)
        putInt(mActivity.contentResolver, USER_SETUP_COMPLETE, userSetupComplete)
        whenever(mockSupervisionManager.hasSupervisionCredentials())
            .thenReturn(hasSupervisionCredentials)

        mActivityController.setup()

        action()
    }

    private fun setupSupervisingUser() {
        whenever(mockUserManager.users).thenReturn(listOf(SUPERVISING_USER_INFO))
    }

    private fun setupSystemSupervision(packageName: String) {
        whenever(mockRoleManager.getRoleHolders(RoleManager.ROLE_SYSTEM_SUPERVISION))
            .thenReturn(listOf(packageName))
    }

    private fun setupProfileOwner(packageName: String, isProfileOwner: Boolean) {
        whenever(mockDevicePolicyManager.isProfileOwnerApp(packageName)).thenReturn(isProfileOwner)
    }

    private fun setupSupervisionPackageInfo() {
        val shadowPackageManager = shadowOf(mActivity.packageManager)
        val packageInfo =
            PackageInfo().apply {
                packageName = callingPackage
                applicationInfo =
                    ApplicationInfo().apply {
                        packageName = callingPackage
                        name = "TestApp"
                    }
            }
        shadowPackageManager.addPackage(packageInfo)
    }

    private fun grantSupervisionRole(isSuccessful: Boolean) {
        val captor = argumentCaptor<Consumer<Boolean>>()
        verify(mockRoleManager)
            .addRoleHolderAsUser(any(), any(), any(), any(), any(), captor.capture())
        captor.firstValue.accept(isSuccessful)
    }

    private fun acceptConfirmationDialog() {
        assertThat(ShadowDialog.getLatestDialog()).isNotNull()
        val dialog = ShadowDialog.getLatestDialog()
        dialog.findViewById<TextView>(android.R.id.button1).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun acceptConfirmationFullScreen() {
        shadowOf(Looper.getMainLooper()).idle()
        val layout = mActivity.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        assertThat(layout).isNotNull()

        val description = mActivity.findViewById<TextView>(R.id.supervision_description)
        assertThat(description).isNotNull()
        // verify application label is in the description
        assertThat(description.text.toString()).contains("TestApp")

        val mixin = layout.getMixin(FooterBarMixin::class.java)
        mixin.primaryButton.onClick(null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun verifyConfirmationSkippedAndSupervisionEnabled() {
        assertThat(mActivity.canSkipUserConfirmation(callingPackage)).isTrue()
        assertThat(ShadowDialog.getLatestDialog()).isNull()
        verifySupervisionEnabled()
        verifyActivityFinishingWithResult(Activity.RESULT_OK)
    }

    private fun verifySupervisionEnabled() {
        verify(mockSupervisionManager).setSupervisionEnabled(true)
    }

    private fun verifySupervisionNotEnabled() {
        verify(mockSupervisionManager, never()).setSupervisionEnabled(any())
    }

    private fun verifyActivityFinishingWithResult(expectedResult: Int) {
        assertThat(shadowActivity.resultCode).isEqualTo(expectedResult)
        assertThat(mActivity.isFinishing).isTrue()
    }

    private fun verifySetupSupervisionActivityStarted() {
        val startedIntent = shadowActivity.nextStartedActivity
        assertThat(startedIntent.component!!.className)
            .isEqualTo(SetupSupervisionActivity::class.java.name)
    }

    private fun verifyNoActivityStarted() {
        assertThat(shadowActivity.nextStartedActivity).isNull()
    }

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
