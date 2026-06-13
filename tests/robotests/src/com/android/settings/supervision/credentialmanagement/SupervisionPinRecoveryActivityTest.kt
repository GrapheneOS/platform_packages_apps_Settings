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
package com.android.settings.supervision.credentialmanagement

import android.app.Activity
import android.app.Application
import android.app.role.RoleManager.ROLE_SYSTEM_SUPERVISION
import android.app.settings.SettingsEnums
import android.app.supervision.ISupervisionManager
import android.app.supervision.SupervisionManager
import android.app.supervision.SupervisionRecoveryInfo
import android.app.supervision.SupervisionRecoveryInfo.EXTRA_SUPERVISION_RECOVERY_INFO
import android.app.supervision.SupervisionRecoveryInfo.STATE_PENDING
import android.app.supervision.SupervisionRecoveryInfo.STATE_VERIFIED
import android.app.supervision.flags.Flags
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.UserInfo
import android.os.PersistableBundle
import android.os.UserHandle
import android.os.UserManager
import android.os.UserManager.USER_TYPE_PROFILE_SUPERVISING
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory
import com.android.settings.password.ChooseLockGeneric
import com.android.settings.password.ChooseLockPassword
import com.android.settings.supervision.ConfirmSupervisionCredentialsActivity
import com.android.settings.supervision.ConfirmSupervisionCredentialsActivity.Companion.EXTRA_FORCE_CONFIRMATION
import com.android.settings.testutils.MetricsRule
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.shadows.ShadowRoleManager
import org.robolectric.shadows.ShadowServiceManager

@RunWith(RobolectricTestRunner::class)
class SupervisionPinRecoveryActivityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var shadowPackageManager: ShadowPackageManager
    private val mockSupervisionManager = mock<SupervisionManager>()
    private val mockUserManager = mock<UserManager>()
    private val mockISupervisionManager = mock<ISupervisionManager>()

    @get:Rule val metricsRule = MetricsRule()
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        ShadowRoleManager.addRoleHolder(ROLE_SYSTEM_SUPERVISION, CALLING_PACKAGE, context.user)
        shadowPackageManager = shadowOf(context.packageManager)
        ShadowServiceManager.addBinderService(
            Context.SUPERVISION_SERVICE,
            ISupervisionManager::class.java,
            mockISupervisionManager,
        )

        // Intent filter for ConfirmSupervisionCredentialsActivity.
        val confirmPinIntentFilter = IntentFilter(ACTION_CONFIRM_PIN)
        val confirmPinComponentName =
            ComponentName(CALLING_PACKAGE, ConfirmSupervisionCredentialsActivity::class.java.name)
        shadowPackageManager.addActivityIfNotPresent(confirmPinComponentName)
        shadowPackageManager.addIntentFilterForActivity(
            confirmPinComponentName,
            confirmPinIntentFilter,
        )

        // Intent filters for PinRecoveryActivity actions.
        val recoveryComponentName = ComponentName(CALLING_PACKAGE, "SupervisionRecoveryActivity")
        val recoveryIntentFilter =
            IntentFilter(ACTION_SETUP_PIN_RECOVERY).apply {
                addAction(ACTION_UPDATE_PIN_RECOVERY)
                addAction(ACTION_VERIFY_PIN_RECOVERY)
                addAction(ACTION_SET_VERIFIED_PIN_RECOVERY)
                addAction(ACTION_POST_SETUP_VERIFY_PIN_RECOVERY)
            }
        shadowPackageManager.addActivityIfNotPresent(recoveryComponentName)
        shadowPackageManager.addIntentFilterForActivity(recoveryComponentName, recoveryIntentFilter)

        // Dummy activity for ACTION_CONFIRM_SUPERVISION_APPROVAL
        val approvalComponentName = ComponentName(CALLING_PACKAGE, "SupervisionApprovalActivity")
        val approvalIntentFilter =
            IntentFilter(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        shadowPackageManager.addActivityIfNotPresent(approvalComponentName)
        shadowPackageManager.addIntentFilterForActivity(approvalComponentName, approvalIntentFilter)

        Shadow.extract<ShadowContextImpl>((context as Application).baseContext).apply {
            setSystemService(Context.SUPERVISION_SERVICE, mockSupervisionManager)
            setSystemService(Context.USER_SERVICE, mockUserManager)
        }
        mockUserManager.stub {
            on { users } doReturn listOf(SUPERVISING_USER_INFO)
            on {
                createProfileForUserEvenWhenDisallowed(
                    /* name= */ "Supervising",
                    /* userType= */ USER_TYPE_PROFILE_SUPERVISING,
                    /* flags= */ 0,
                    /* userId= */ UserHandle.USER_NULL,
                    /* disallowedPackages = */ null,
                )
            } doReturn SUPERVISING_USER_INFO
            on { removeUserEvenWhenDisallowed(SUPERVISING_USER_ID) } doReturn true
        }
    }

    @Test
    fun onCreate_addsHideNonSystemOverlayMixin() {
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val windowFlags = activity.window.attributes.privateFlags
                assertThat(windowFlags and SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
                    .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
            }
        }
    }

    @Test
    fun onCreate_nullAction_activityCanceled() {
        val intent = Intent(context, SupervisionPinRecoveryActivity::class.java)
        ActivityScenario.launchActivityForResult<SupervisionPinRecoveryActivity>(intent).use {
            scenario ->
            assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
            assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        }
    }

    @Test
    fun onCreate_setupVerifiedAction_startsConfirmPinActivity() {
        // Verifies that ACTION_SETUP_VERIFIED starts ConfirmSupervisionCredentialsActivity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_CONFIRM_PIN)
                assertThat(startedIntent.getBooleanExtra(EXTRA_FORCE_CONFIRMATION, false)).isTrue()
            }
        }
    }

    @Test
    fun onCreate_updateAction_startsConfirmPinActivity() {
        // Verifies that ACTION_UPDATE starts ConfirmSupervisionCredentialsActivity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_UPDATE
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_CONFIRM_PIN)
                assertThat(startedIntent.getBooleanExtra(EXTRA_FORCE_CONFIRMATION, false))
                    .isEqualTo(true)
            }
        }
    }

    @Test
    fun onCreate_postSetupVerifyAction_startsConfirmPinActivity() {
        // Verifies that ACTION_POST_SETUP_VERIFY starts ConfirmSupervisionCredentialsActivity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_CONFIRM_PIN)
                assertThat(startedIntent.getBooleanExtra(EXTRA_FORCE_CONFIRMATION, false))
                    .isEqualTo(true)
            }
        }
    }

    @Test
    fun onCreate_setupAction_startsPinRecoveryActivity() {
        // Verifies that ACTION_SETUP starts the setup pin recovery activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_SETUP_PIN_RECOVERY)
            }
        }
    }

    @Test
    fun onCreate_recoveryAction_startsPinRecoveryActivity() {
        // Verifies that ACTION_RECOVERY starts the verify pin recovery activity.
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_VERIFY_PIN_RECOVERY)
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @Test
    fun onCreate_recoveryAction_noApprovalMethods_pending_startsEmailRecovery() {
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_PENDING_SUPERVISION_RECOVERY_INFO
        }
        mockISupervisionManager.stub {
            on { querySupervisionApprovalActivities(any()) } doReturn emptyList()
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_VERIFY_PIN_RECOVERY)
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @Test
    fun onCreate_recoveryAction_noApprovalMethods_verified_startsEmailRecovery() {
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        mockISupervisionManager.stub {
            on { querySupervisionApprovalActivities(any()) } doReturn emptyList()
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action).isEqualTo(ACTION_VERIFY_PIN_RECOVERY)
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @Test
    fun onCreate_recoveryAction_noEmail_oneApprovalMethod_startsApprovalActivity() {
        shadowPackageManager.removeActivity(
            ComponentName(CALLING_PACKAGE, "SupervisionRecoveryActivity")
        )
        val resolveInfo =
            context.packageManager.resolveActivity(
                Intent(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL),
                PackageManager.ResolveInfoFlags.of(0),
            )
        mockISupervisionManager.stub {
            on { querySupervisionApprovalActivities(any()) } doReturn listOf(resolveInfo)
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val startedIntent = shadowOf(activity).nextStartedActivity
                assertThat(startedIntent.action)
                    .isEqualTo(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    @Test
    fun onCreate_recoveryAction_noEmail_multipleApprovalMethods_showsChooser() {
        shadowPackageManager.removeActivity(
            ComponentName(CALLING_PACKAGE, "SupervisionRecoveryActivity")
        )
        val resolveInfo1 = createApprovalResolveInfo(label = "method B")
        val resolveInfo2 = createApprovalResolveInfo(label = "method A")
        mockISupervisionManager.stub {
            on { querySupervisionApprovalActivities(any()) } doReturn
                listOf(resolveInfo1, resolveInfo2)
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val dialog =
                    activity.supportFragmentManager.findFragmentByTag("ApprovalMethodChooser")
                assertThat(dialog).isNotNull()

                // Verify the options are sorted alphabetically by label.
                val container =
                    dialog
                        ?.view
                        ?.findViewById<LinearLayout>(R.id.supervision_approval_methods_container)
                assertThat(container?.childCount).isEqualTo(2)

                val firstItemLabel =
                    container
                        ?.getChildAt(0)
                        ?.findViewById<TextView>(R.id.supervision_approval_method_label)
                val secondItemLabel =
                    container
                        ?.getChildAt(1)
                        ?.findViewById<TextView>(R.id.supervision_approval_method_label)

                assertThat(firstItemLabel?.text).isEqualTo("method A")
                assertThat(secondItemLabel?.text).isEqualTo("method B")
            }
        }
    }

    @Test
    fun onPinConfirmed_setupVerifiedAction_canceledResult_finishesWithCanceled() {
        // Test scenario where PIN confirmation for SETUP_VERIFIED action is canceled.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent = shadowActivity.nextStartedActivity
                val testActivityResult = Activity.RESULT_CANCELED

                shadowActivity.receiveResult(startedIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinConfirmed_setupVerifiedAction_successfulResult_startsPinRecoveryActivity() {
        // Test scenario where PIN confirmation for SETUP_VERIFIED action is successful,
        // leading to the start of the SET_VERIFIED_PIN_RECOVERY activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // Simulates successful result of confirm PIN
                val startedIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(startedIntent, Activity.RESULT_OK, null)

                assertThat(shadowActivity.nextStartedActivity.action)
                    .isEqualTo(ACTION_SET_VERIFIED_PIN_RECOVERY)
            }
        }
    }

    // TODO: b/460563813 - Merge these test cases with the existing ones that cover the same flows
    // when cleaning up the flag
    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_setupAction_successfulResult_logsSuccessMetric() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_ADD_RECOVERY_ON_SETUP_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val testActivityResult = Activity.RESULT_OK
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    testActivityResult,
                    resultIntent,
                )

                verify(FeatureFactory.featureFactory.metricsFeatureProvider)
                    .action(eq(activity), eq(expectedMetric), eq(true))
            }
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_setupAction_noMetricsLogWhenFlagDisabled() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_ADD_RECOVERY_ON_SETUP_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                verify(metricsRule.metricsFeatureProvider, never())
                    .action(any(), eq(expectedMetric), eq(false))
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_setupVerifiedAction_successfulResult_logsPostSetupAddMetric() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_ADD_RECOVERY_POST_SETUP_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    null,
                )
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                verify(FeatureFactory.featureFactory.metricsFeatureProvider)
                    .action(eq(activity), eq(expectedMetric), eq(true))
            }
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_setupVerifiedAction_noMetricsLogWhenFlagDisabled() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_ADD_RECOVERY_POST_SETUP_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    null,
                )
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                verify(metricsRule.metricsFeatureProvider, never())
                    .action(any(), eq(expectedMetric), eq(false))
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_postSetupVerifyAction_successfulResult_logsVerifyMetric() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_VERIFY_RECOVERY_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    null,
                )
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                verify(FeatureFactory.featureFactory.metricsFeatureProvider)
                    .action(eq(activity), eq(expectedMetric), eq(true))
            }
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_PIN_METRICS)
    fun onVerification_postSetupVerifyAction_noMetricsLogWhenFlagDisabled() {
        val expectedMetric = SettingsEnums.ACTION_SUPERVISION_VERIFY_RECOVERY_SUCCESS
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        val resultIntent =
            Intent().apply {
                putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, EXPECTED_SUPERVISION_RECOVERY_INFO)
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    null,
                )
                shadowActivity.receiveResult(
                    shadowActivity.nextStartedActivity,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                verify(metricsRule.metricsFeatureProvider, never())
                    .action(any(), eq(expectedMetric), eq(false))
            }
        }
    }

    @Test
    fun onVerification_setupVerifiedAction_successfulResult_setsRecoveryInfoAndFinishes() {
        // Test scenario where the PIN recovery verification for SETUP_VERIFIED action completes
        // successfully,
        // setting the recovery info and finishing the activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // First, simulates successful PIN confirmation
                val confirmPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(confirmPinIntent, Activity.RESULT_OK, null)

                // Now, simulates successful verification after setting verified
                val resultIntent =
                    Intent().apply {
                        putExtra(
                            EXTRA_SUPERVISION_RECOVERY_INFO,
                            EXPECTED_SUPERVISION_RECOVERY_INFO,
                        )
                    }
                val testActivityResult = Activity.RESULT_OK

                val setVerifiedIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setVerifiedIntent, testActivityResult, resultIntent)

                // Verifies that supervisionRecoveryInfo is set correctly.
                verifySupervisionRecoveryInfo(EXPECTED_SUPERVISION_RECOVERY_INFO)
                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_setupVerifiedAction_canceledResult_finishesWithCanceled() {
        // Test scenario where verification is canceled for SETUP_VERIFIED action.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP_VERIFIED
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)

                // First, simulates successful PIN confirmation (for ACTION_CONFIRM_PIN)
                val confirmPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(confirmPinIntent, Activity.RESULT_OK, null)

                // After successful PIN confirmation, ACTION_SET_VERIFIED_PIN_RECOVERY is started.
                // Simulates canceled verification for ACTION_SET_VERIFIED_PIN_RECOVERY
                val setVerifiedIntent = shadowActivity.nextStartedActivity
                val testActivityResult = Activity.RESULT_CANCELED
                shadowActivity.receiveResult(setVerifiedIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinConfirmed_updateAction_canceledResult_finishesWithCanceled() {
        // Test scenario where PIN confirmation is canceled for UPDATE action.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_UPDATE
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent = shadowActivity.nextStartedActivity
                val testActivityResult = Activity.RESULT_CANCELED

                shadowActivity.receiveResult(startedIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinConfirmed_updateAction_successfulResult_startsPinRecoveryActivity() {
        // Test scenario where PIN confirmation for UPDATE action is successful,
        // leading to the start of the UPDATE_PIN_RECOVERY activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_UPDATE
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // Simulates successful result of confirm PIN
                val startedIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(startedIntent, Activity.RESULT_OK, null)

                assertThat(shadowActivity.nextStartedActivity.action)
                    .isEqualTo(ACTION_UPDATE_PIN_RECOVERY)
            }
        }
    }

    @Test
    fun onVerification_updateAction_successfulResult_setsRecoveryInfoAndFinishes() {
        // Test scenario where the UPDATE action completes successfully,
        // setting the recovery info and finishing the activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_UPDATE
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // First, simulates successful PIN confirmation
                val confirmPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(confirmPinIntent, Activity.RESULT_OK, null)

                // Then, simulates successful verification after update
                val resultIntent =
                    Intent().apply {
                        putExtra(
                            EXTRA_SUPERVISION_RECOVERY_INFO,
                            EXPECTED_SUPERVISION_RECOVERY_INFO,
                        )
                    }
                val testActivityResult = Activity.RESULT_OK

                val updatePinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(updatePinIntent, testActivityResult, resultIntent)

                // Verifies that supervisionRecoveryInfo is set correctly.
                verifySupervisionRecoveryInfo(EXPECTED_SUPERVISION_RECOVERY_INFO)

                verifyNoInteractions(FeatureFactory.featureFactory.metricsFeatureProvider)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_updateAction_canceledResult_finishesWithCanceled() {
        // Test scenario where the UPDATE action is canceled during verification.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_UPDATE
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // First, simulates successful PIN confirmation
                val confirmPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(confirmPinIntent, Activity.RESULT_OK, null)

                // Then, simulates canceled verification after update
                val updatePinIntent = shadowActivity.nextStartedActivity
                val testActivityResult = Activity.RESULT_CANCELED

                shadowActivity.receiveResult(updatePinIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinConfirmed_postSetupVerifyAction_canceledResult_finishesWithCanceled() {
        // Test scenario where PIN confirmation for POST_SETUP_VERIFY action is canceled.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val startedIntent = shadowActivity.nextStartedActivity
                val testActivityResult = Activity.RESULT_CANCELED

                shadowActivity.receiveResult(startedIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinConfirmed_postSetupVerifyAction_successfulResult_startsPinRecoveryActivity() {
        // Test scenario where PIN confirmation for POST_SETUP_VERIFY action is successful,
        // leading to the start of the POST_SETUP_VERIFY_PIN_RECOVERY activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // Simulates successful result of confirm PIN
                val startedIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(startedIntent, Activity.RESULT_OK, null)

                assertThat(shadowActivity.nextStartedActivity.action)
                    .isEqualTo(ACTION_POST_SETUP_VERIFY_PIN_RECOVERY)
            }
        }
    }

    @Test
    fun onVerification_postSetupVerifyAction_successfulResult_setsRecoveryInfoAndFinishes() {
        // Test scenario where the POST_SETUP_VERIFY action completes successfully,
        // setting the recovery info and finishing the activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_POST_SETUP_VERIFY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // First, simulates successful PIN confirmation
                val confirmPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(confirmPinIntent, Activity.RESULT_OK, null)

                // Then, simulates successful verification after post setup verify
                val resultIntent =
                    Intent().apply {
                        putExtra(
                            EXTRA_SUPERVISION_RECOVERY_INFO,
                            EXPECTED_SUPERVISION_RECOVERY_INFO,
                        )
                    }

                val postSetupVerifyIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(
                    postSetupVerifyIntent,
                    Activity.RESULT_OK,
                    resultIntent,
                )

                // Verifies that supervisionRecoveryInfo is set correctly.
                verifySupervisionRecoveryInfo(EXPECTED_SUPERVISION_RECOVERY_INFO)
                assertThat(shadowActivity.resultCode).isEqualTo(Activity.RESULT_OK)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_recoveryAction_supervisionEnabled_successfulResult_startsSetPinActivity() {
        // Test scenario where the RECOVERY action successfully verifies,
        // leading to the start of the ChooseLockGeneric activity (to set PIN).
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        mockSupervisionManager.stub { on { isSupervisionEnabled } doReturn true }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val testActivityResult = Activity.RESULT_OK

                val verifyPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(verifyPinIntent, testActivityResult, null)

                val startedIntent = shadowActivity.nextStartedActivity
                assertThat(startedIntent.component?.className)
                    .isEqualTo(ChooseLockGeneric::class.java.name)
            }
        }
    }

    @Test
    fun onVerification_recoveryAction_supervisionDisabled_successfulResult_startsSetPinActivity() {
        // Test scenario where the RECOVERY action successfully verifies,
        // leading to the start of the ChooseLockGeneric activity (to set PIN).
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        mockSupervisionManager.stub { on { isSupervisionEnabled } doReturn false }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val testActivityResult = Activity.RESULT_OK

                val verifyPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(verifyPinIntent, testActivityResult, null)

                val startedIntent = shadowActivity.nextStartedActivity
                assertThat(startedIntent.component?.className)
                    .isEqualTo(ChooseLockGeneric::class.java.name)
            }
        }
    }

    @Test
    fun onVerification_recoveryAction_canceledResult_finishesWithCanceled() {
        // Test scenario where the RECOVERY action is canceled during verification.
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val testActivityResult = Activity.RESULT_CANCELED

                val verifyPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(verifyPinIntent, testActivityResult, null)

                verify(metricsRule.metricsFeatureProvider)
                    .action(activity, SettingsEnums.ACTION_SUPERVISION_PIN_RESET_SUCCEED, false)
                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onVerification_recoveryAction_successfulResult_setsSupervisionResetExtra() {
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
            on { isSupervisionEnabled } doReturn true
        }

        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }

        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val verificationIntent = shadowActivity.nextStartedActivity

                shadowActivity.receiveResult(verificationIntent, Activity.RESULT_OK, null)
                val setPinIntent = shadowActivity.nextStartedActivity

                assertThat(
                        setPinIntent.getBooleanExtra(
                            ChooseLockPassword.EXTRA_KEY_FOR_SUPERVISION_RESET,
                            false,
                        )
                    )
                    .isTrue()
            }
        }
    }

    @Test
    fun onPinSet_recoveryAction_successfulResult_finishesWithOk() {
        // Test scenario where the RECOVERY action successfully sets the PIN.
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // Simulates successful verification and starting of SetPinActivity
                val verifyIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(verifyIntent, Activity.RESULT_OK, null)

                // Simulates successful SetPinActivity
                val testActivityResult = Activity.RESULT_FIRST_USER
                val setPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setPinIntent, testActivityResult, null)

                verify(metricsRule.metricsFeatureProvider)
                    .action(activity, SettingsEnums.ACTION_SUPERVISION_PIN_RESET_SUCCEED, true)
                assertEquals(Activity.RESULT_OK, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onPinSet_recoveryAction_canceledResult_finishesWithCanceled() {
        // Test scenario where the RECOVERY action is canceled during PIN setting.
        mockSupervisionManager.stub {
            on { getSupervisionRecoveryInfo() } doReturn EXPECTED_SUPERVISION_RECOVERY_INFO
        }
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_RECOVERY
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                // Simulates successful verification and starting of SetPinActivity
                val verifyIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(verifyIntent, Activity.RESULT_OK, null)

                // Simulates canceled SetPinActivity
                val testActivityResult = Activity.RESULT_CANCELED
                val setPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setPinIntent, testActivityResult, null)

                verify(metricsRule.metricsFeatureProvider)
                    .action(activity, SettingsEnums.ACTION_SUPERVISION_PIN_RESET_SUCCEED, false)
                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_setupAction_successfulResult_setsRecoveryInfoAndFinishes() {
        // Test scenario where the SETUP action completes successfully,
        // setting the recovery info to PENDING and finishing the activity.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val resultIntent =
                    Intent().apply {
                        putExtra(
                            EXTRA_SUPERVISION_RECOVERY_INFO,
                            EXPECTED_PENDING_SUPERVISION_RECOVERY_INFO,
                        )
                    }
                val testActivityResult = Activity.RESULT_OK

                val setupPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setupPinIntent, testActivityResult, resultIntent)

                // Verifies that supervisionRecoveryInfo is set correctly with PENDING state.
                verifySupervisionRecoveryInfo(EXPECTED_PENDING_SUPERVISION_RECOVERY_INFO)
                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_setupAction_canceledResult_finishesWithCanceled() {
        // Test scenario where SETUP setup action is canceled during verification.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val testActivityResult = Activity.RESULT_CANCELED

                val setupPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setupPinIntent, testActivityResult, null)

                assertEquals(testActivityResult, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun onVerification_setupAction_invalidResult_finishesWithCanceled() {
        // Test scenario where SETUP setup action is finished with invalid data during verification.
        val intent =
            Intent(context, SupervisionPinRecoveryActivity::class.java).apply {
                action = SupervisionPinRecoveryActivity.ACTION_SETUP
            }
        ActivityScenario.launch<SupervisionPinRecoveryActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val resultIntent =
                    Intent().apply { putExtra(EXTRA_SUPERVISION_RECOVERY_INFO, "dummy") }
                val setupPinIntent = shadowActivity.nextStartedActivity
                shadowActivity.receiveResult(setupPinIntent, Activity.RESULT_OK, resultIntent)

                // Verifies that the activity finishes with result CANCELED.
                verify(mockSupervisionManager, never()).setSupervisionRecoveryInfo(any())
                assertEquals(Activity.RESULT_CANCELED, shadowActivity.resultCode)
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun activity_isDeclaredTransparentInManifest() {
        val componentName = ComponentName(context, SupervisionPinRecoveryActivity::class.java)
        val activityInfo = context.packageManager.getActivityInfo(componentName, 0)
        assertThat(activityInfo.themeResource).isEqualTo(com.android.settings.R.style.Transparent)
    }

    /**
     * Helper function to verify that the SupervisionRecoveryInfo is set correctly.
     *
     * @param expectedInfo The expected SupervisionRecoveryInfo.
     */
    private fun verifySupervisionRecoveryInfo(expectedInfo: SupervisionRecoveryInfo) {
        verify(mockSupervisionManager).supervisionRecoveryInfo = argThat { info ->
            info != null &&
                info.accountName == expectedInfo.accountName &&
                info.accountType == expectedInfo.accountType &&
                info.state == expectedInfo.state &&
                info.accountData.getString("id") == expectedInfo.accountData.getString("id")
        }
    }

    /**
     * Helper function to create a ResolveInfo object for testing approval methods.
     *
     * @param packageName The package name of the approval method activity.
     * @param className The class name of the approval activity.
     * @param label The non-localized label of the activity, used for sorting.
     */
    private fun createApprovalResolveInfo(
        packageName: String? = null,
        className: String? = null,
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

    companion object {
        // Intent actions used by SupervisionPinRecoveryActivity and related activities.
        const val ACTION_CONFIRM_PIN =
            "android.app.supervision.action.CONFIRM_SUPERVISION_CREDENTIALS"
        const val ACTION_SETUP_PIN_RECOVERY = "android.settings.supervision.action.SET_PIN_RECOVERY"
        const val ACTION_VERIFY_PIN_RECOVERY =
            "android.settings.supervision.action.VERIFY_PIN_RECOVERY"
        const val ACTION_UPDATE_PIN_RECOVERY =
            "android.settings.supervision.action.UPDATE_PIN_RECOVERY"
        const val ACTION_SET_VERIFIED_PIN_RECOVERY =
            "android.settings.supervision.action.SET_VERIFIED_PIN_RECOVERY"
        const val ACTION_POST_SETUP_VERIFY_PIN_RECOVERY =
            "android.settings.supervision.action.POST_SETUP_VERIFY_PIN_RECOVERY"

        // Constants for a supervising user.
        const val SUPERVISING_USER_ID = 5
        const val CALLING_PACKAGE = "com.android.settings"
        val SUPERVISING_USER_INFO =
            UserInfo(
                SUPERVISING_USER_ID,
                /* name */ "supervising",
                /* iconPath */ "",
                /* flags */ 0,
                USER_TYPE_PROFILE_SUPERVISING,
            )

        // Common expected SupervisionRecoveryInfo for verification
        val EXPECTED_SUPERVISION_RECOVERY_INFO =
            SupervisionRecoveryInfo(
                /* accountName */
                "test@example.com",
                /* accountType */
                "default",
                /* state */
                STATE_VERIFIED,
                /* accountData */
                PersistableBundle().apply { putString("id", "testId") },
            )

        val EXPECTED_PENDING_SUPERVISION_RECOVERY_INFO =
            SupervisionRecoveryInfo(
                /* accountName */
                "test@example.com",
                /* accountType */
                "default",
                /* state */
                STATE_PENDING,
                /* accountData */
                null,
            )
    }
}
