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
import android.app.admin.DevicePolicyManager
import android.app.supervision.ISupervisionManager
import android.app.supervision.SupervisionManager
import android.app.supervision.flags.Flags
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.never
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowServiceManager

@RunWith(RobolectricTestRunner::class)
class SupervisionRestrictionBypassActivityTest {
    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mockDevicePolicyManager: DevicePolicyManager = mock()
    private val mockSupervisionManager: ISupervisionManager = mock()
    private val mockActivityManager = mock<ActivityManager>()

    @Before
    fun setUp() {
        ShadowServiceManager.addBinderService(
            Context.SUPERVISION_SERVICE,
            ISupervisionManager::class.java,
            mockSupervisionManager,
        )

        // Mock the DevicePolicyManager service using ShadowContextImpl
        val shadowContext = Shadow.extract<ShadowContextImpl>((context as Application).baseContext)
        shadowContext.setSystemService(Context.DEVICE_POLICY_SERVICE, mockDevicePolicyManager)
        shadowContext.setSystemService(Context.ACTIVITY_SERVICE, mockActivityManager)

        SupervisionSessionController.instance = null

        // Clear any previous invocations on mocks between tests
        clearInvocations(mockDevicePolicyManager, mockSupervisionManager)
    }

    @Test
    fun onCreate_addsHideNonSystemOverlayMixin() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
            }
        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val windowFlags = activity.window.attributes.privateFlags
                assertThat(windowFlags and SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
                    .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
            }
        }
    }

    @Test
    fun onCreate_invalidIntentData_noUserRestrictionExtra_finishesActivity() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
            }
        val scenario =
            ActivityScenario.launchActivityForResult<SupervisionRestrictionBypassActivity>(intent)
        assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
    }

    @Test
    fun onCreate_invalidIntentData_emptyRestriction_finishesActivity() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, "")
            }

        val scenario =
            ActivityScenario.launchActivityForResult<SupervisionRestrictionBypassActivity>(intent)
        assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_CANCELED)
        assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
    }

    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCreate_validIntentData_flagDisabled_launchesConfirmCredentialsActivity() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
            }

        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertThat(activity.isFinishing).isFalse()

                val startedActivity = shadowOf(activity).nextStartedActivityForResult
                assertThat(startedActivity).isNotNull()
                assertThat(startedActivity.intent.component?.className)
                    .isEqualTo(ConfirmSupervisionCredentialsActivity::class.java.name)
                assertThat(
                        startedActivity.intent.getBooleanExtra(
                            ConfirmSupervisionCredentialsActivity.EXTRA_FORCE_CONFIRMATION,
                            false,
                        )
                    )
                    .isFalse()
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCreate_validIntentData_flagEnabled_launchesConfirmCredentialsActivityWithForceConfirmation() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
            }

        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertThat(activity.isFinishing).isFalse()

                val startedActivity = shadowOf(activity).nextStartedActivityForResult
                assertThat(startedActivity).isNotNull()
                assertThat(startedActivity.intent.component?.className)
                    .isEqualTo(ConfirmSupervisionCredentialsActivity::class.java.name)
                assertThat(
                        startedActivity.intent.getBooleanExtra(
                            ConfirmSupervisionCredentialsActivity.EXTRA_FORCE_CONFIRMATION,
                            false,
                        )
                    )
                    .isTrue()
            }
        }
    }

    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultOk_clearsRestriction_flagDisabled() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
            }
        // Launch with a valid intent so restriction is set
        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val launchedConfirmCredentialsIntent =
                    shadowActivity.nextStartedActivityForResult?.intent

                assertThat(launchedConfirmCredentialsIntent).isNotNull()
                shadowActivity.receiveResult(
                    launchedConfirmCredentialsIntent,
                    Activity.RESULT_OK,
                    null,
                )

                verify(mockDevicePolicyManager)
                    .clearUserRestriction(
                        SupervisionManager.SUPERVISION_SYSTEM_ENTITY,
                        TEST_RESTRICTION,
                        context.userId,
                    )
                verify(mockSupervisionManager, never())
                    .setUserRestrictionForUser(any(), any(), any())
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultOk_clearsRestriction_flagEnabled() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
                putExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY, "test_key")
            }
        // Launch with a valid intent so restriction is set
        val scenario =
            ActivityScenario.launchActivityForResult<SupervisionRestrictionBypassActivity>(intent)
        scenario.onActivity { activity ->
            val shadowActivity = shadowOf(activity)
            val launchedConfirmCredentialsIntent =
                shadowActivity.nextStartedActivityForResult?.intent
            val sessionsRepository = SupervisionSessionController.getInstance(context)

            assertThat(sessionsRepository.isSessionActive(TEST_RESTRICTION)).isFalse()

            assertThat(launchedConfirmCredentialsIntent).isNotNull()
            setupDashboardAsRunningTask()
            shadowActivity.receiveResult(launchedConfirmCredentialsIntent, Activity.RESULT_OK, null)

            ShadowLooper.idleMainLooper()

            verify(mockSupervisionManager)
                .setUserRestrictionForUser(context.userId, TEST_RESTRICTION, false)
            verify(mockDevicePolicyManager, never()).clearUserRestriction(any(), any(), any())
            assertThat(activity.isFinishing).isTrue()
            assertThat(sessionsRepository.isSessionActive(TEST_RESTRICTION)).isTrue()
        }
        assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_OK)
        val resultData = scenario.result.resultData
        assertThat(resultData.getStringExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY))
            .isEqualTo("test_key")
        assertThat(resultData.getStringExtra(Settings.EXTRA_SUPERVISION_RESTRICTION))
            .isEqualTo(TEST_RESTRICTION)
    }

    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultOk_clearsAddUserAndGrantAdmin_flagDisabled() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, UserManager.DISALLOW_ADD_USER)
            }
        // Launch with a valid intent so restriction is set
        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val launchedConfirmCredentialsIntent =
                    shadowActivity.nextStartedActivityForResult?.intent

                assertThat(launchedConfirmCredentialsIntent).isNotNull()
                shadowActivity.receiveResult(
                    launchedConfirmCredentialsIntent,
                    Activity.RESULT_OK,
                    null,
                )

                verify(mockDevicePolicyManager)
                    .clearUserRestriction(
                        SupervisionManager.SUPERVISION_SYSTEM_ENTITY,
                        UserManager.DISALLOW_ADD_USER,
                        context.userId,
                    )
                verify(mockSupervisionManager, never())
                    .setUserRestrictionForUser(any(), any(), any())
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultOk_clearsAddUserAndGrantAdmin_flagEnabled() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, UserManager.DISALLOW_ADD_USER)
                putExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY, "test_key")
            }
        // Launch with a valid intent so restriction is set
        val scenario =
            ActivityScenario.launchActivityForResult<SupervisionRestrictionBypassActivity>(intent)
        scenario.onActivity { activity ->
            val shadowActivity = shadowOf(activity)
            val launchedConfirmCredentialsIntent =
                shadowActivity.nextStartedActivityForResult?.intent
            val sessionsRepository = SupervisionSessionController.getInstance(context)

            assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_ADD_USER)).isFalse()
            assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_GRANT_ADMIN))
                .isFalse()

            assertThat(launchedConfirmCredentialsIntent).isNotNull()
            setupDashboardAsRunningTask()
            shadowActivity.receiveResult(launchedConfirmCredentialsIntent, Activity.RESULT_OK, null)

            ShadowLooper.idleMainLooper()

            verify(mockSupervisionManager)
                .setUserRestrictionForUser(context.userId, UserManager.DISALLOW_ADD_USER, false)
            verify(mockSupervisionManager)
                .setUserRestrictionForUser(context.userId, UserManager.DISALLOW_GRANT_ADMIN, false)
            verify(mockDevicePolicyManager, never()).clearUserRestriction(any(), any(), any())
            assertThat(activity.isFinishing).isTrue()
            assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_ADD_USER)).isTrue()
            assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_GRANT_ADMIN))
                .isTrue()
        }
        assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_OK)
        val resultData = scenario.result.resultData
        assertThat(resultData.getStringExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY))
            .isEqualTo("test_key")
        assertThat(resultData.getStringExtra(Settings.EXTRA_SUPERVISION_RESTRICTION))
            .isEqualTo(UserManager.DISALLOW_ADD_USER)
    }

    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultCancelled_doesNotClearRestrictionAndFinishes() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, TEST_RESTRICTION)
            }

        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val launchedConfirmCredentialsIntent =
                    shadowActivity.nextStartedActivityForResult?.intent

                assertThat(launchedConfirmCredentialsIntent).isNotNull()
                shadowActivity.receiveResult(
                    launchedConfirmCredentialsIntent,
                    Activity.RESULT_CANCELED,
                    null,
                )

                verify(mockDevicePolicyManager, never()).clearUserRestriction(any(), any(), any())
                verify(mockSupervisionManager, never())
                    .setUserRestrictionForUser(any(), any(), any())
                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    @Test
    fun onCredentialConfirmed_resultCancelled_doesNotStartSession_flagEnabled() {
        val intent =
            Intent(context, SupervisionRestrictionBypassActivity::class.java).apply {
                action = Settings.ACTION_BYPASS_SUPERVISION_RESTRICTION
                putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, UserManager.DISALLOW_ADD_USER)
            }

        ActivityScenario.launch<SupervisionRestrictionBypassActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val launchedConfirmCredentialsIntent =
                    shadowActivity.nextStartedActivityForResult?.intent
                val sessionsRepository = SupervisionSessionController.getInstance(context)

                assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_ADD_USER))
                    .isFalse()
                assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_GRANT_ADMIN))
                    .isFalse()

                assertThat(launchedConfirmCredentialsIntent).isNotNull()
                shadowActivity.receiveResult(
                    launchedConfirmCredentialsIntent,
                    Activity.RESULT_CANCELED,
                    null,
                )
                setupDashboardAsRunningTask()

                ShadowLooper.idleMainLooper()

                verify(mockDevicePolicyManager, never()).clearUserRestriction(any(), any(), any())
                verify(mockSupervisionManager, never())
                    .setUserRestrictionForUser(any(), any(), any())
                assertThat(activity.isFinishing).isTrue()
                assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_ADD_USER))
                    .isFalse()
                assertThat(sessionsRepository.isSessionActive(UserManager.DISALLOW_GRANT_ADMIN))
                    .isFalse()
            }
        }
    }

    private fun setupDashboardAsRunningTask() {
        val mockTask =
            mock<ActivityManager.AppTask>().stub {
                on { taskInfo } doReturn SUPERVISION_DASHBOARD_TASK_INFO
            }
        whenever(mockActivityManager.appTasks).thenReturn(listOf(mockTask))
    }

    private companion object {
        val TEST_RESTRICTION = UserManager.DISALLOW_FACTORY_RESET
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
