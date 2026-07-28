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
import android.app.ActivityManager
import android.app.Application
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.app.settings.SettingsEnums
import android.app.supervision.ISupervisionManager
import android.app.supervision.SupervisionManager
import android.app.supervision.SupervisionRecoveryInfo
import android.app.supervision.SupervisionRecoveryInfo.STATE_PENDING
import android.app.supervision.flags.Flags
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.content.pm.UserInfo
import android.hardware.biometrics.BiometricManager
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.os.UserManager.USER_TYPE_PROFILE_SUPERVISING
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.supervision.ConfirmSupervisionCredentialsActivity.Companion.EXTRA_FORCE_CONFIRMATION
import com.android.settings.supervision.SupervisionSessionController.Companion.SUPERVISION_AUTH_SESSION_KEY
import com.android.settings.testutils.MetricsRule
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowKeyguardManager
import org.robolectric.shadows.ShadowServiceManager

@RunWith(AndroidJUnit4::class)
class ConfirmSupervisionCredentialsActivityTest {
    @get:Rule val metricsRule = MetricsRule()
    private val mockUserManager = mock<UserManager>()
    private val mockActivityManager = mock<ActivityManager>()
    private val mockSupervisionManager = mock<SupervisionManager>()
    private val mockISupervisionManager = mock<ISupervisionManager>()
    private val mockRoleManager = mock<RoleManager>()

    @get:Rule val setFlagsRule = SetFlagsRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val currentUser = context.user

    private lateinit var mActivity: ConfirmSupervisionCredentialsActivity
    private lateinit var mActivityController:
        ActivityController<ConfirmSupervisionCredentialsActivity>

    private lateinit var shadowActivity: ShadowActivity
    private lateinit var shadowKeyguardManager: ShadowKeyguardManager

    private val callingPackage = "com.example.caller"

    @Before
    fun setUp() {
        setUpActivity(forceConfirm = false)
        SupervisionAuthController.sInstance = null
        SupervisionSessionController.instance = null
        ShadowServiceManager.addBinderService(
            Context.SUPERVISION_SERVICE,
            ISupervisionManager::class.java,
            mockISupervisionManager,
        )
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(emptyList())
        whenever(mockRoleManager.getRoleHolders(any())).thenReturn(emptyList())
    }

    @Test
    fun onCreate_addsHideNonSystemOverlayMixin() {
        setupDefaultMocks()
        mActivityController.setup()

        val windowFlags = mActivity.window.attributes.privateFlags
        assertThat(windowFlags and SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
            .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
    }

    @Test
    fun onCreate_supervisingCredentialSet_doesNotFinish() {
        setupDefaultMocks()
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()

        // Ensure that the supervising profile is started
        val userCaptor = argumentCaptor<UserHandle>()
        verify(mockActivityManager).startProfile(userCaptor.capture())
        assert(userCaptor.lastValue.identifier == SUPERVISING_USER_ID)
    }

    @Test
    fun onCreate_failsToStartSupervisingProfile_finish() {
        setupDefaultMocks(startProfileResult = false)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_authSessionActiveUsingLegacyAuthController_finishWithResultOK() {
        setupDefaultMocks()
        setupActiveAuthSession()

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_authSessionActive_finishWithResultOK() {
        setupDefaultMocks()
        SupervisionSessionController.getInstance(context)
            .startSession(mActivity.taskId, SUPERVISION_AUTH_SESSION_KEY)

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_authSessionActiveUsingLegacyAuthController_forceConfirmation_doesNotFinish() {
        setupDefaultMocks()
        setupActiveAuthSession()

        setUpActivity(forceConfirm = true)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()

        // Ensure that the supervising profile is started
        val userCaptor = argumentCaptor<UserHandle>()
        verify(mockActivityManager).startProfile(userCaptor.capture())
        assert(userCaptor.lastValue.identifier == SUPERVISING_USER_ID)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_authSessionActive_forceConfirmation_doesNotFinish() {
        setupDefaultMocks()
        SupervisionSessionController.getInstance(context)
            .startSession(mActivity.taskId, SUPERVISION_AUTH_SESSION_KEY)

        setUpActivity(forceConfirm = true)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()

        // Ensure that the supervising profile is started
        val userCaptor = argumentCaptor<UserHandle>()
        verify(mockActivityManager).startProfile(userCaptor.capture())
        assert(userCaptor.lastValue.identifier == SUPERVISING_USER_ID)
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun onCreate_userIsRunning_savesPromptShownState() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn true }

        mActivityController.setup()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun onCreate_userIsRunning_savesPromptPendingState() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn true }

        mActivityController.setup()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isTrue()
    }

    @Test
    fun onCreate_startsConfirmationActivity_activityFinishing_stopsProfile() {
        setupDefaultMocks()
        mockActivityManager.stub { on { stopProfile(any()) } doReturn true }

        mActivityController.setup()

        // Ensure that the supervising profile is started
        val userCaptor = argumentCaptor<UserHandle>()
        verify(mockActivityManager).startProfile(userCaptor.capture())
        assert(userCaptor.lastValue.identifier == SUPERVISING_USER_ID)
        assertThat(mActivity.mProfileStarted).isTrue()

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)
        assertThat(mActivity.isFinishing).isTrue()
        mActivity.onDestroy()
        verify(mockActivityManager).stopProfile(any())
        assertThat(mActivity.mProfileStarted).isFalse()
    }

    @Test
    fun configurationChange_doesNotStopProfile() {
        setupDefaultMocks()
        mockActivityManager.stub { on { stopProfile(any()) } doReturn true }

        mActivityController.setup()

        // Ensure that the supervising profile is started
        val userCaptor = argumentCaptor<UserHandle>()
        verify(mockActivityManager).startProfile(userCaptor.capture())
        assert(userCaptor.lastValue.identifier == SUPERVISING_USER_ID)
        assertThat(mActivity.mProfileStarted).isTrue()

        mActivityController.recreate()
        verify(mockActivityManager, never()).stopProfile(any())
        assertThat(mActivity.mProfileStarted).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onCreate_noSupervisingCredential_flagDisabled_startSetupActivity() {
        setupDefaultMocks(isDeviceSecure = false)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        assertThat(shadowActivity.nextStartedActivity.component?.className)
            .isEqualTo(SetupSupervisionActivity::class.java.name)
    }

    @Test
    fun onCreate_noSupervisingCredential_noApprovalMethods_finish() {
        setupDefaultMocks(isDeviceSecure = false)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onCreate_noSupervisingCredential_noApprovalMethods_startsSetup() {
        setupDefaultMocks(isDeviceSecure = false)
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(emptyList())

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity.component?.className)
            .isEqualTo(SetupSupervisionActivity::class.java.name)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_legacyAuthController_noSupervisingCredential_oneApprovalMethod_launchesMethodAndHandlesResult() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity.action)
            .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        assertThat(nextActivity.component?.className).isEqualTo("ApprovalActivity")

        shadowActivity.receiveResult(nextActivity, Activity.RESULT_OK, null)
        setupDashboardAsRunningTask()

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun onCreate_withoutWindowFocus_setsPendingBiometricPrompt() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn true }

        // Setup activity without calling visible() so it doesn't gain window focus yet
        mActivityController.create().start().resume()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)

        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isFalse()
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun onWindowFocusChanged_withPendingPrompt_showsBiometricPrompt() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn true }

        // Setup activity without calling visible() so it doesn't gain window focus yet
        mActivityController.create().start().resume()

        mActivity.onWindowFocusChanged(true)

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)

        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isTrue()
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    @DisableFlags(Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA)
    fun onCreate_noSupervisingCredential_oneApprovalMethod_launchesMethodAndHandlesResultCode() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity.action)
            .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        assertThat(nextActivity.component?.className).isEqualTo("ApprovalActivity")

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(nextActivity, Activity.RESULT_OK, resultData)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNull()
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
    )
    fun onCreate_noSupervisingCredential_oneApprovalMethod_launchesMethodAndHandlesResultCodeAndData() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity.action)
            .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        assertThat(nextActivity.component?.className).isEqualTo("ApprovalActivity")

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(nextActivity, Activity.RESULT_OK, resultData)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_legacyAuthController_noSupervisingCredential_oneApprovalMethod_handlingFailureResult() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity).isNotNull()

        shadowActivity.receiveResult(nextActivity, Activity.RESULT_CANCELED, null)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
    )
    fun onCreate_noSupervisingCredential_oneApprovalMethod_handlingFailureResultCodeAndData() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity).isNotNull()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(nextActivity, Activity.RESULT_CANCELED, resultData)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    @DisableFlags(Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA)
    fun onCreate_noSupervisingCredential_oneApprovalMethod_handlingFailureResultCode() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo = createApprovalResolveInfo("com.example.approval", "ApprovalActivity")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo))

        mActivityController.setup()

        val nextActivity = shadowActivity.nextStartedActivity
        assertThat(nextActivity).isNotNull()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(nextActivity, Activity.RESULT_CANCELED, resultData)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(shadowActivity.resultIntent).isNull()
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @DisableFlags(
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onCreate_noSupervisingCredential_legacySessionController_multipleApprovalMethods_showsChooserAndHandlesResultCode() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity1", "method B")
        val resolveInfo2 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity2", "method A")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val dialog = mActivity.supportFragmentManager.findFragmentByTag("ApprovalMethodChooser")
        assertThat(dialog).isInstanceOf(ApprovalMethodChooserDialogFragment::class.java)
        assertThat(dialog?.isAdded).isTrue()

        // Verify the options are sorted alphabetically by label.
        val container =
            dialog?.view?.findViewById<LinearLayout>(R.id.supervision_approval_methods_container)
        assertThat(container?.childCount).isEqualTo(2)

        val firstItemLabel =
            container?.getChildAt(0)?.findViewById<TextView>(R.id.supervision_approval_method_label)
        val secondItemLabel =
            container?.getChildAt(1)?.findViewById<TextView>(R.id.supervision_approval_method_label)

        assertThat(firstItemLabel?.text).isEqualTo("method A")
        assertThat(secondItemLabel?.text).isEqualTo("method B")

        // Verify that a successful result is forwarded correctly.
        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_OK,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        setupDashboardAsRunningTask()
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNull()
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isTrue()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    @DisableFlags(Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA)
    fun onCreate_noSupervisingCredential_multipleApprovalMethods_showsChooserAndHandlesResultCode() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity1", "method B")
        val resolveInfo2 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity2", "method A")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val dialog = mActivity.supportFragmentManager.findFragmentByTag("ApprovalMethodChooser")
        assertThat(dialog).isInstanceOf(ApprovalMethodChooserDialogFragment::class.java)
        assertThat(dialog?.isAdded).isTrue()

        // Verify the options are sorted alphabetically by label.
        val container =
            dialog?.view?.findViewById<LinearLayout>(R.id.supervision_approval_methods_container)
        assertThat(container?.childCount).isEqualTo(2)

        val firstItemLabel =
            container?.getChildAt(0)?.findViewById<TextView>(R.id.supervision_approval_method_label)
        val secondItemLabel =
            container?.getChildAt(1)?.findViewById<TextView>(R.id.supervision_approval_method_label)

        assertThat(firstItemLabel?.text).isEqualTo("method A")
        assertThat(secondItemLabel?.text).isEqualTo("method B")

        // Verify that a successful result is forwarded correctly.
        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_OK,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        setupDashboardAsRunningTask()
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNull()
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
    )
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_noSupervisingCredential_legacySession_multipleApprovalMethods_showsChooserAndHandlesResultCodeAndData() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity1", "method 1")
        val resolveInfo2 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity2", "method 2")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val dialog = mActivity.supportFragmentManager.findFragmentByTag("ApprovalMethodChooser")
        assertThat(dialog).isInstanceOf(ApprovalMethodChooserDialogFragment::class.java)
        assertThat(dialog?.isAdded).isTrue()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_OK,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        setupDashboardAsRunningTask()
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isTrue()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onCreate_noSupervisingCredential_multipleApprovalMethods_showsChooserAndHandlesResultCodeAndData() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity1", "method 1")
        val resolveInfo2 =
            createApprovalResolveInfo("com.example.approval", "ApprovalActivity2", "method 2")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        val dialog = mActivity.supportFragmentManager.findFragmentByTag("ApprovalMethodChooser")
        assertThat(dialog).isInstanceOf(ApprovalMethodChooserDialogFragment::class.java)
        assertThat(dialog?.isAdded).isTrue()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_OK,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        setupDashboardAsRunningTask()
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_legacyAuthController_noSupervisingCredential_multipleApprovalMethods_handlingFailureResult() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity1")
        val resolveInfo2 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity2")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_CANCELED,
                )
            }
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    @DisableFlags(Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA)
    fun onCreate_noSupervisingCredential_multipleApprovalMethods_handlingFailureResultCode() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity1")
        val resolveInfo2 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity2")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_CANCELED,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(shadowActivity.resultIntent).isNull()
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
    )
    fun onCreate_noSupervisingCredential_multipleApprovalMethods_handlingFailureResultCodeAndData() {
        setupDefaultMocks(isDeviceSecure = false)
        val resolveInfo1 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity1")
        val resolveInfo2 = createApprovalResolveInfo("com.example.approval", "ApprovalActivity2")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1, resolveInfo2))

        mActivityController.setup()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        val resultBundle =
            Bundle().apply {
                putInt(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_CODE,
                    Activity.RESULT_CANCELED,
                )
                putParcelable(
                    ApprovalMethodChooserDialogFragment.BUNDLE_KEY_RESULT_DATA,
                    resultData,
                )
            }
        mActivity.supportFragmentManager.setFragmentResult(
            ApprovalMethodChooserDialogFragment.REQUEST_KEY_APPROVAL_RESULT,
            resultBundle,
        )

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onCreate_onStartSetupActivity_onDestroy_notStopProfile() {
        setupDefaultMocks(isDeviceSecure = false)
        mActivityController.setup()

        assertThat(mActivity.isFinishing).isFalse()
        assertThat(shadowActivity.nextStartedActivity.component?.className)
            .isEqualTo(SetupSupervisionActivity::class.java.name)
        assertThat(mActivity.mProfileStarted).isFalse()

        mActivity.onDestroy()
        verify(mockActivityManager, never()).stopProfile(any())
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ALLOW_RESTRICTED_APPROVAL_METHODS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onCreate_restrictApprovalMethodsTrue_filtersMethodsAndDoesNotStartSession() {
        setupDefaultMocks(isDeviceSecure = true)

        whenever(mockRoleManager.getRoleHolders(any())).thenReturn(listOf(callingPackage))

        val callerResolveInfo =
            createApprovalResolveInfo(callingPackage, "CallerActivity", "Caller Method")
        val otherResolveInfo =
            createApprovalResolveInfo("com.other.pkg", "OtherActivity", "Other Method")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(callerResolveInfo, otherResolveInfo))

        val intent = Intent().putExtra(SupervisionManager.EXTRA_RESTRICT_APPROVAL_METHODS, true)
        setUpActivity(forceConfirm = false, intent = intent)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()
        val fallbackOptions = biometricPrompt.getFallbackOptions()

        assertThat(fallbackOptions).hasSize(1)
        assertThat(fallbackOptions[0].getText().toString()).isEqualTo("Caller Method")

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)

        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_ALLOW_RESTRICTED_APPROVAL_METHODS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onCreate_restrictApprovalMethodsFalse_showsAllMethodsAndStartsSession() {
        setupDefaultMocks(isDeviceSecure = true)

        val callerResolveInfo =
            createApprovalResolveInfo(callingPackage, "CallerActivity", "Caller Method")
        val otherResolveInfo =
            createApprovalResolveInfo("com.other.pkg", "OtherActivity", "Other Method")
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(callerResolveInfo, otherResolveInfo))

        val intent = Intent().putExtra(SupervisionManager.EXTRA_RESTRICT_APPROVAL_METHODS, false)
        setUpActivity(forceConfirm = false, intent = intent)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()
        val fallbackOptions = biometricPrompt.getFallbackOptions()

        assertThat(fallbackOptions).hasSize(2)
        val optionLabels = fallbackOptions.map { it.getText().toString() }
        assertThat(optionLabels).containsExactly("Caller Method", "Other Method")

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)

        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun userStateChangeReceiver_receivesUserStopped_restartsProfileAndShowsPrompt() {
        // Arrange: Set up activity but ensure prompt is not shown in onCreate
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn false }
        mActivityController.setup()

        // Act: Simulate the USER_STOPPED broadcast for the supervising user
        val intent =
            Intent(Intent.ACTION_USER_STOPPED)
                .putExtra(Intent.EXTRA_USER_HANDLE, SUPERVISING_USER_ID)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .getReceiversForIntent(intent)
            .first()
            .onReceive(context, intent)

        // Assert: Profile is restarted and prompt state is updated
        verify(mockActivityManager, times(2)).startProfile(SUPERVISING_USER_HANDLE)
        assertThat(mActivity.mProfileStarted).isTrue()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun userStateChangeReceiver_receivesUserStopped_withoutWindowFocus_setsPendingState() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn false }

        // Setup activity without calling visible() so it doesn't gain window focus yet
        mActivityController.create().start().resume()

        val intent =
            Intent(Intent.ACTION_USER_STOPPED)
                .putExtra(Intent.EXTRA_USER_HANDLE, SUPERVISING_USER_ID)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .getReceiversForIntent(intent)
            .first()
            .onReceive(context, intent)

        // Profile is restarted, but prompt is pending due to lack of focus
        verify(mockActivityManager, times(2)).startProfile(SUPERVISING_USER_HANDLE)
        assertThat(mActivity.mProfileStarted).isTrue()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isFalse()
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun userStateChangeReceiver_receivesUserStopped_withWindowFocus_setsPromptShownState() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn false }

        // Setup activity without calling visible() so it doesn't gain window focus yet
        mActivityController.create().start().resume()

        val intent =
            Intent(Intent.ACTION_USER_STOPPED)
                .putExtra(Intent.EXTRA_USER_HANDLE, SUPERVISING_USER_ID)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .getReceiversForIntent(intent)
            .first()
            .onReceive(context, intent)

        // Profile is restarted, but prompt is pending due to lack of focus
        verify(mockActivityManager, times(2)).startProfile(SUPERVISING_USER_HANDLE)
        assertThat(mActivity.mProfileStarted).isTrue()
        assertThat(mActivity.isFinishing).isFalse()

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isFalse()
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isTrue()

        mActivity.onWindowFocusChanged(true)

        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN
                )
            )
            .isTrue()
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isFalse()
    }

    @Test
    fun userStateChangeReceiver_receivesUserStopped_startProfileFails_finishesActivity() {
        // Arrange: Set up activity, mock startProfile to fail on the second call
        setupDefaultMocks(startProfileResult = true) // Initial setup
        whenever(mockActivityManager.startProfile(any()))
            .thenReturn(true) // First call in onCreate succeeds
            .thenReturn(false) // Second call in receiver fails
        whenever(mockActivityManager.isUserRunning(SUPERVISING_USER_ID)).thenReturn(false)
        mActivityController.setup()
        assertThat(mActivity.isFinishing).isFalse()

        // Act: Simulate the USER_STOPPED broadcast
        val intent =
            Intent(Intent.ACTION_USER_STOPPED)
                .putExtra(Intent.EXTRA_USER_HANDLE, SUPERVISING_USER_ID)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .getReceiversForIntent(intent)
            .first()
            .onReceive(context, intent)

        // Assert: Activity finishes with RESULT_CANCELED
        verify(mockActivityManager, times(2)).startProfile(SUPERVISING_USER_HANDLE)
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    fun userStateChangeReceiver_receivesUserStopped_forDifferentUser_doesNothing() {
        // Arrange: Set up activity
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn false }
        mActivityController.setup()

        // Act: Simulate USER_STOPPED broadcast for a different user
        val intent =
            Intent(Intent.ACTION_USER_STOPPED)
                .putExtra(Intent.EXTRA_USER_HANDLE, SUPERVISING_USER_ID + 1)
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .getReceiversForIntent(intent)
            .first()
            .onReceive(context, intent)

        // Assert: No further action is taken
        verify(mockActivityManager, times(1)).startProfile(SUPERVISING_USER_HANDLE)
        assertThat(mActivity.isFinishing).isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun getBiometricPrompt_recoveryEmailExist_showForgotPinButton_flagDisabled() {
        setupDefaultMocks()
        val recoveryInfo = SupervisionRecoveryInfo("email", "default", STATE_PENDING, null)
        whenever(mockSupervisionManager.supervisionRecoveryInfo).thenReturn(recoveryInfo)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        assertThat(biometricPrompt.title)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_title))
        assertThat(biometricPrompt.isConfirmationRequired).isTrue()
        assertThat(biometricPrompt.allowedAuthenticators)
            .isEqualTo(BiometricManager.Authenticators.DEVICE_CREDENTIAL)

        val fallbackOptions = biometricPrompt.getFallbackOptions()
        assertThat(fallbackOptions).isNotNull()
        assertThat(fallbackOptions).hasSize(1)

        val forgotPinOption = fallbackOptions.find {
            it.getText().toString() ==
                mActivity.getString(R.string.supervision_auth_prompt_forgot_pin_button_label)
        }
        assertThat(forgotPinOption).isNotNull()
        assertThat(forgotPinOption!!.getIconType()).isEqualTo(BiometricManager.ICON_TYPE_ACCOUNT)

        mActivity.onForgotPinFallbackClicked()
        verify(metricsRule.metricsFeatureProvider)
            .action(mActivity, SettingsEnums.ACTION_SUPERVISION_FORGOT_PIN_DURING_PIN_INVOCATION)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun getBiometricPrompt_recoveryEmailExist_showForgotPinButton_flagEnabled() {
        setupDefaultMocks()
        setCanLaunchPinRecovery(true)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        assertThat(biometricPrompt.title)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_title))
        assertThat(biometricPrompt.isConfirmationRequired).isTrue()
        assertThat(biometricPrompt.allowedAuthenticators)
            .isEqualTo(BiometricManager.Authenticators.DEVICE_CREDENTIAL)

        val fallbackOptions = biometricPrompt.getFallbackOptions()
        assertThat(fallbackOptions).isNotNull()
        assertThat(fallbackOptions).hasSize(1)

        val forgotPinOption = fallbackOptions.find {
            it.getText().toString() ==
                mActivity.getString(R.string.supervision_auth_prompt_forgot_pin_button_label)
        }
        assertThat(forgotPinOption).isNotNull()
        assertThat(forgotPinOption!!.getIconType()).isEqualTo(BiometricManager.ICON_TYPE_RESET)

        mActivity.onForgotPinFallbackClicked()
        verify(metricsRule.metricsFeatureProvider)
            .action(mActivity, SettingsEnums.ACTION_SUPERVISION_FORGOT_PIN_DURING_PIN_INVOCATION)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun getBiometricPrompt_recoveryInfoEmpty_noForgotPinButton_flagDisabled() {
        setupDefaultMocks()
        whenever(mockSupervisionManager.supervisionRecoveryInfo).thenReturn(null)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        assertThat(biometricPrompt.title)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_title))
        assertThat(biometricPrompt.isConfirmationRequired).isTrue()
        assertThat(biometricPrompt.allowedAuthenticators)
            .isEqualTo(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        assertThat(biometricPrompt.getFallbackOptions()).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun getBiometricPrompt_recoveryInfoEmpty_noForgotPinButton_flagEnabled() {
        setupDefaultMocks()
        setCanLaunchPinRecovery(false)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        assertThat(biometricPrompt.title)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_title))
        assertThat(biometricPrompt.isConfirmationRequired).isTrue()
        assertThat(biometricPrompt.allowedAuthenticators)
            .isEqualTo(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        assertThat(biometricPrompt.getFallbackOptions()).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @DisableFlags(Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA)
    fun getBiometricPrompt_withApprovalMethods_showsFallbackOptions() {
        setupDefaultMocks()
        val activityInfo1 =
            ActivityInfo().apply {
                packageName = "pkg"
                name = "Activity1"
            }
        val resolveInfo1 =
            ResolveInfo().apply {
                activityInfo = activityInfo1
                nonLocalizedLabel = "Method 1"
            }
        val activityInfo2 =
            ActivityInfo().apply {
                packageName = "pkg"
                name = "Activity2"
            }
        val resolveInfo2 =
            ResolveInfo().apply {
                activityInfo = activityInfo2
                nonLocalizedLabel = "Method 2"
            }
        val approvalMethods = listOf(resolveInfo1, resolveInfo2)
        val componentName = ComponentName("pkg", "test")
        val extras = Bundle().apply { putBoolean("key_boolean", true) }
        val intentWithExtras = Intent().putExtras(extras)
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(approvalMethods)
        setUpActivity(forceConfirm = false, intent = intentWithExtras)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        val fallbackOptions = biometricPrompt.getFallbackOptions()
        assertThat(fallbackOptions).isNotNull()
        assertThat(fallbackOptions).hasSize(2)
        assertThat(fallbackOptions[0].getIconType())
            .isEqualTo(BiometricManager.ICON_TYPE_SUPERVISED)
        assertThat(fallbackOptions.map { it.getText().toString() })
            .containsExactly("Method 1", "Method 2")

        mActivity.onApprovalMethodsClicked(componentName)

        val startedActivity = shadowActivity.nextStartedActivity
        assertThat(startedActivity).isNotNull()
        assertThat(startedActivity.action)
            .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        assertThat(startedActivity.extras?.getBoolean("key_boolean")).isTrue()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(startedActivity, Activity.RESULT_OK, resultData)
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNull()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES,
        Flags.FLAG_FORWARD_ALTERNATIVE_APPROVAL_ACTIVITIES_RESULT_DATA,
    )
    fun getBiometricPrompt_withApprovalMethods_showsFallbackOptionsAndForwardResultData() {
        setupDefaultMocks()
        val activityInfo1 =
            ActivityInfo().apply {
                packageName = "pkg"
                name = "Activity1"
            }
        val resolveInfo1 =
            ResolveInfo().apply {
                activityInfo = activityInfo1
                nonLocalizedLabel = "Method 1"
            }
        val activityInfo2 =
            ActivityInfo().apply {
                packageName = "pkg"
                name = "Activity2"
            }
        val resolveInfo2 =
            ResolveInfo().apply {
                activityInfo = activityInfo2
                nonLocalizedLabel = "Method 2"
            }
        val approvalMethods = listOf(resolveInfo1, resolveInfo2)
        val componentName = ComponentName("pkg", "test")
        val extras = Bundle().apply { putBoolean("key_boolean", true) }
        val intentWithExtras = Intent().putExtras(extras)
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(approvalMethods)
        setUpActivity(forceConfirm = false, intent = intentWithExtras)
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        val fallbackOptions = biometricPrompt.getFallbackOptions()
        assertThat(fallbackOptions).isNotNull()
        assertThat(fallbackOptions).hasSize(2)
        assertThat(fallbackOptions[0].getIconType())
            .isEqualTo(BiometricManager.ICON_TYPE_SUPERVISED)
        assertThat(fallbackOptions.map { it.getText().toString() })
            .containsExactly("Method 1", "Method 2")

        mActivity.onApprovalMethodsClicked(componentName)

        val startedActivity = shadowActivity.nextStartedActivity
        assertThat(startedActivity).isNotNull()
        assertThat(startedActivity.action)
            .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        assertThat(startedActivity.extras?.getBoolean("key_boolean")).isTrue()

        val extraKey = "result_extra_key"
        val extraValue = "result_extra_value"
        val resultData = Intent().apply { putExtra(extraKey, extraValue) }
        shadowActivity.receiveResult(startedActivity, Activity.RESULT_OK, resultData)
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
        assertThat(shadowActivity.resultIntent).isNotNull()
        assertThat(shadowActivity.resultIntent.getStringExtra(extraKey)).isEqualTo(extraValue)
    }

    @Test
    fun getBiometricPrompt_noApprovalMethods_showsNoFallbackOptions() {
        setupDefaultMocks()
        mActivityController.setup()
        val biometricPrompt = mActivity.getBiometricPrompt()

        val fallbackOptions = biometricPrompt.getFallbackOptions()
        assertThat(fallbackOptions).isEmpty()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun getBiometricPrompt_flagDisabled_withApprovalMethods_showsNoFallbackOptions() {
        setupDefaultMocks()
        val activityInfo1 =
            ActivityInfo().apply {
                packageName = "pkg"
                name = "Activity1"
            }
        val resolveInfo1 =
            ResolveInfo().apply {
                activityInfo = activityInfo1
                nonLocalizedLabel = "Method 1"
            }
        whenever(mockISupervisionManager.querySupervisionApprovalActivities(any()))
            .thenReturn(listOf(resolveInfo1))
        mActivityController.setup()
        val biometricPrompt = mActivity.getBiometricPrompt()
        val fallbackOptions = biometricPrompt.getFallbackOptions()

        assertThat(fallbackOptions).isEmpty()
    }

    @Test
    fun getBiometricPrompt_setsUiElements() {
        setupDefaultMocks()
        mActivityController.setup()

        val biometricPrompt = mActivity.getBiometricPrompt()

        assertThat(biometricPrompt.title)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_title))
        assertThat(biometricPrompt.subtitle)
            .isEqualTo(mActivity.getString(R.string.supervision_pin_verification_subtitle))
        assertThat(biometricPrompt.logoDescription)
            .isEqualTo(mActivity.getString(R.string.supervision_settings_title))
        assertThat(biometricPrompt.logoBitmap).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_FIX_SUPERVISION_BIOMETRIC_PROMPT_CRASH)
    fun onForgotPinFallbackClicked_activityDestroyed_doesNotCrash() {
        setupDefaultMocks()
        mActivityController.setup()
        mActivityController.destroy()
        mActivity.onForgotPinFallbackClicked()

        // Assert: No crash occurs, and no new activity is launched
        assertThat(shadowActivity.nextStartedActivity).isNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_FIX_SUPERVISION_BIOMETRIC_PROMPT_CRASH)
    fun onForgotPinFallbackClicked_activityDestroyed_crashes() {
        setupDefaultMocks()
        mActivityController.setup()
        mActivityController.destroy()
        assertThrows(IllegalStateException::class.java) { mActivity.onForgotPinFallbackClicked() }
    }

    @Test
    @EnableFlags(Flags.FLAG_FIX_SUPERVISION_BIOMETRIC_PROMPT_CRASH)
    fun onApprovalMethodsClicked_activityDestroyed_doesNotCrash() {
        setupDefaultMocks()
        mActivityController.setup()
        val componentName = ComponentName("pkg", "test")
        mActivityController.destroy()
        mActivity.onApprovalMethodsClicked(componentName)

        // Assert: No crash occurs, and no new activity is launched
        assertThat(shadowActivity.nextStartedActivity).isNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_FIX_SUPERVISION_BIOMETRIC_PROMPT_CRASH)
    fun onApprovalMethodsClicked_activityDestroyed_crashes() {
        setupDefaultMocks()
        mActivityController.setup()
        val componentName = ComponentName("pkg", "test")
        mActivityController.destroy()
        assertThrows(IllegalStateException::class.java) {
            mActivity.onApprovalMethodsClicked(componentName)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_FIX_SUPERVISION_BIOMETRIC_PROMPT_CRASH)
    fun onDestroy_cancelsBiometricPrompt() {
        setupDefaultMocks()
        mockActivityManager.stub { on { isUserRunning(SUPERVISING_USER_ID) } doReturn true }
        mActivityController.setup()
        mActivity.onWindowFocusChanged(true)

        assertThat(mActivity.mCancellationSignal).isNotNull()
        assertThat(mActivity.mCancellationSignal!!.isCanceled).isFalse()

        mActivityController.destroy()

        // Assert: The signal should now be canceled to dismiss the orphaned prompt
        assertThat(mActivity.mCancellationSignal!!.isCanceled).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onAuthenticationSucceededUsingLegacyAuthController_startsAuthSession_returnsResultOK() {
        setupDefaultMocks()
        setupDashboardAsRunningTask()

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onAuthenticationSucceeded_startsAuthSession_returnsResultOK() {
        setupDefaultMocks()

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onAuthenticationSucceeded_forceConfirmation_doesNotStartAuthSession_returnsResultOK() {
        setupDefaultMocks()
        // Re-initialize the activity with forceConfirm = true
        setUpActivity(forceConfirm = true)
        mActivityController.setup()

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        // Verify that the auth session is NOT started because forceConfirmation is true
        assertThat(
                SupervisionSessionController.getInstance(context)
                    .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            )
            .isFalse()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onAuthenticationSucceededUsingLegacyAuthController_forceConfirmation_startsAuthSession_returnsResultOK() {
        setupDefaultMocks()
        // Re-initialize the activity with forceConfirm = true
        setUpActivity(forceConfirm = true)
        setupDashboardAsRunningTask()
        mActivityController.setup()

        mActivity.mAuthenticationCallback.onAuthenticationSucceeded(null)

        // Verify that the auth session IS started because the flag is disabled (legacy fallback)
        assertThat(SupervisionAuthController.getInstance(context).isSessionActive(mActivity.taskId))
            .isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onCreate_noSupervisingUser_flagDisabled_triggersErrorHandler() {
        // Arrange: Return empty list so supervisingUserHandle() returns null
        mockUserManager.stub { on { users } doReturn emptyList() }

        // Act
        mActivityController.setup()

        // Assert: Activity finishes with RESULT_CANCELED
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    fun onAuthenticationError_setsResultCanceledAndFinishes() {
        // Arrange
        setupDefaultMocks()
        mActivityController.setup()

        // Act: Simulate authentication error
        mActivity.mAuthenticationCallback.onAuthenticationError(
            android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
            "Canceled",
        )

        // Assert: Activity finishes with RESULT_CANCELED
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    fun onAuthenticationFailed_setsResultCanceledAndFinishes() {
        // Arrange
        setupDefaultMocks()
        mActivityController.setup()

        // Act: Simulate authentication failure
        mActivity.mAuthenticationCallback.onAuthenticationFailed()

        // Assert: Activity finishes with RESULT_CANCELED
        assertThat(mActivity.isFinishing).isTrue()
        assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_BIOMETRIC_PROMPT_WHEN_ACTIVITY_GAINS_WINDOW_FOCUS)
    fun onCreate_withSavedInstanceState_restoresStateAndBypassesPrompt() {
        // Arrange
        setupDefaultMocks()
        val savedInstanceState =
            Bundle().apply {
                putBoolean(ConfirmSupervisionCredentialsActivity.KEY_PROFILE_STARTED, true)
                putBoolean(ConfirmSupervisionCredentialsActivity.KEY_BIOMETRIC_PROMPT_SHOWN, true)
                putBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT,
                    false,
                )
            }

        // Act: Create activity with savedInstanceState
        mActivityController
            .create(savedInstanceState)
            .start()
            .restoreInstanceState(savedInstanceState)
            .resume()
            .visible()

        // Assert: State is restored and startProfile is not called again
        assertThat(mActivity.mProfileStarted).isTrue()
        verify(mockActivityManager, never()).startProfile(any())

        val outState = Bundle()
        mActivityController.saveInstanceState(outState)
        assertThat(
                outState.getBoolean(
                    ConfirmSupervisionCredentialsActivity.KEY_PENDING_SHOW_BIOMETRIC_PROMPT
                )
            )
            .isFalse()
    }

    @Test
    fun onDestroy_noSupervisingUser_doesNotAttemptToStopProfile() {
        // Arrange: Setup activity normally so it starts
        setupDefaultMocks()
        mActivityController.setup()

        // Ensure profile is marked as started
        mActivity.mProfileStarted = true

        // Change the mock to return no users, so supervisingUserHandle() returns null during
        // onDestroy
        mockUserManager.stub { on { users } doReturn emptyList() }

        // Act: Finish and destroy the activity
        mActivity.finish()
        mActivityController.destroy()

        // Assert: stopProfile is not called because supervising user is null
        verify(mockActivityManager, never()).stopProfile(any())
    }

    private fun setUpActivity(forceConfirm: Boolean, intent: Intent = Intent()) {
        // Note, we have to use ActivityController (instead of ActivityScenario) in order to access
        // the activity before it is created, so we can set up various mocked responses before they
        // are referenced in onCreate.
        if (forceConfirm) {
            intent.putExtra(EXTRA_FORCE_CONFIRMATION, true)
        }
        mActivityController =
            Robolectric.buildActivity(ConfirmSupervisionCredentialsActivity::class.java, intent)
        mActivity = mActivityController.get()

        shadowActivity = shadowOf(mActivity)
        shadowActivity.setCallingPackage(callingPackage)
        shadowKeyguardManager = shadowOf(mActivity.getSystemService(KeyguardManager::class.java))
        Shadow.extract<ShadowContextImpl>(mActivity.baseContext).apply {
            // Mock the ISupervisionManager service
            setSystemService(Context.SUPERVISION_SERVICE, mockISupervisionManager.asBinder())
            setSystemService(Context.ACTIVITY_SERVICE, mockActivityManager)
            setSystemService(Context.SUPERVISION_SERVICE, mockSupervisionManager)
            setSystemService(Context.USER_SERVICE, mockUserManager)
            setSystemService(Context.ROLE_SERVICE, mockRoleManager)
        }
    }

    private fun setupDefaultMocks(
        isDeviceSecure: Boolean = true,
        startProfileResult: Boolean = true,
    ) {
        mockUserManager.stub { on { users } doReturn listOf(SUPERVISING_USER_INFO) }
        mockActivityManager.stub { on { startProfile(any()) } doReturn startProfileResult }
        shadowKeyguardManager.setIsDeviceSecure(SUPERVISING_USER_ID, isDeviceSecure)
    }

    private fun createApprovalResolveInfo(
        packageName: String,
        className: String,
        label: String? = null,
    ): ResolveInfo {
        val applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
        return ResolveInfo().apply {
            activityInfo =
                ActivityInfo().apply {
                    this.packageName = packageName
                    this.name = className
                    this.nonLocalizedLabel = label
                    this.applicationInfo = applicationInfo
                }
        }
    }

    private fun setCanLaunchPinRecovery(canLaunch: Boolean) {
        whenever(mockISupervisionManager.canLaunchPinRecovery(any())).thenReturn(canLaunch)
    }

    private fun setupActiveAuthSession() {
        SupervisionAuthController.getInstance(context).startSession(mActivity.taskId)
        setupDashboardAsRunningTask()
    }

    private fun setupDashboardAsRunningTask() {
        val mockTask =
            mock<ActivityManager.AppTask>().stub {
                on { taskInfo } doReturn SUPERVISION_DASHBOARD_TASK_INFO
            }
        whenever(mockActivityManager.appTasks).thenReturn(listOf(mockTask))
    }

    private companion object {
        const val SUPERVISING_USER_ID = 5
        val SUPERVISING_USER_HANDLE = UserHandle.of(SUPERVISING_USER_ID)
        val SUPERVISING_USER_INFO =
            UserInfo(
                SUPERVISING_USER_ID,
                /* name */ "supervising",
                /* iconPath */ "",
                /* flags */ 0,
                USER_TYPE_PROFILE_SUPERVISING,
            )
        val SUPERVISION_DASHBOARD_TASK_INFO =
            ActivityManager.RecentTaskInfo().apply {
                taskId = 1
                isRunning = true
                isFocused = true
                topActivity =
                    ComponentName(
                        "com.android.settings",
                        SupervisionDashboardActivity::class.java.name,
                    )
            }
    }
}
