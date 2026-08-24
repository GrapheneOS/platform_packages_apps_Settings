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
import android.app.role.RoleManager
import android.app.supervision.flags.Flags
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.overlay.FeatureFactory
import com.android.settings.supervision.ipc.PreferenceData
import com.android.settings.supervision.ipc.SupervisionMessengerClient
import com.android.settings.supervision.shared.SupervisionHelper.INSTALL_SUPERVISION_APP_ACTION
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settingslib.drawer.DashboardCategory
import com.android.settingslib.drawer.TileUtils
import com.android.settingslib.ipc.MessengerService
import com.android.settingslib.ipc.MessengerServiceRule
import com.android.settingslib.ipc.PermissionChecker
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.stub
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.shadows.ShadowRoleManager

private val fakePreferenceDataApi = TestPreferenceDataApiImp()
private val fakeIsSupervisorAccountApi = TestIsSupervisorAccountApiImp()

class FakeSupervisionMessengerService :
    MessengerService(
        listOf(fakePreferenceDataApi, fakeIsSupervisorAccountApi),
        PermissionChecker { _, _, _ -> true },
    )

@Config(shadows = [SettingsShadowResources::class])
@ExperimentalCoroutinesApi
@RunWith(AndroidJUnit4::class)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
class SupervisionDashboardLoadingActivityTest {

    private lateinit var activityScenario: ActivityScenario<SupervisionDashboardLoadingActivity>
    private lateinit var featureFactory: FeatureFactory
    private lateinit var applicationContext: Context
    private lateinit var shadowPackageManager: ShadowPackageManager
    private val testSupervisionPackage = "com.google.android.test.supervision"
    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @get:Rule val setFlagsRule = SetFlagsRule()

    @get:Rule
    val serviceRule =
        MessengerServiceRule<SupervisionMessengerClient>(
            FakeSupervisionMessengerService::class.java
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_systemSupervision,
            testSupervisionPackage,
        )

        featureFactory = FakeFeatureFactory.setupForTest()
        featureFactory.stub {
            on { dashboardFeatureProvider.getTilesForCategory(any()) } doReturn
                DashboardCategory("DashboardCategoryKey")
        }

        applicationContext = ApplicationProvider.getApplicationContext<Context>()
        shadowPackageManager = shadowOf(applicationContext.packageManager)

        fakePreferenceDataApi.preferenceData =
            mapOf(
                SupervisionPromoFooterPreference.KEY to
                    PreferenceData(icon = 1, title = "Title 1", summary = "Summary 1"),
                SupervisionAocFooterPreference.KEY to
                    PreferenceData(icon = 2, title = "Title 2", summary = "Summary 2"),
            )
        fakeIsSupervisorAccountApi.isSupervisorAccount = false
        ShadowRoleManager.addRoleHolder(
            RoleManager.ROLE_SYSTEM_SUPERVISION,
            testSupervisionPackage,
            Process.myUserHandle(),
        )
    }

    @After
    fun tearDown() {
        ShadowRoleManager.reset()
        if (::activityScenario.isInitialized) {
            activityScenario.close()
        }
        Dispatchers.resetMain()
    }

    @Test
    fun onCreate_addsHideNonSystemOverlayMixin() {
        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        activityScenario.onActivity { activity ->
            val windowFlags = activity.window.attributes.privateFlags
            assertThat(windowFlags and SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
                .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
        }
    }

    @Test
    fun enableSupervisionApp_success_startDashboardActivity() = testScope.runTest {
        setUpMessengerComponent()

        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        advanceUntilIdle()

        activityScenario.onActivity { activity ->
            runBlocking { delay(2000L) }
            advanceUntilIdle()
            val nextActivity = shadowOf(activity).nextStartedActivity
            assertThat(nextActivity.component?.className)
                .isEqualTo(SupervisionDashboardActivity::class.java.name)
            assertThat(activity.isFinishing).isTrue()
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun enableSupervisionApp_supervisorAccount_success_startDashboardActivity() =
        testScope.runTest {
            fakeIsSupervisorAccountApi.isSupervisorAccount = true
            fakePreferenceDataApi.preferenceData =
                mapOf(
                    SupervisionParentAppPreference.KEY to
                        PreferenceData(icon = 1, title = "Title 1", summary = "Summary 1")
                )

            setUpMessengerComponent()

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            activityScenario.onActivity { activity ->
                runBlocking { delay(2000L) }
                advanceUntilIdle()
                val nextActivity = shadowOf(activity).nextStartedActivity
                assertThat(nextActivity.component?.className)
                    .isEqualTo(SupervisionDashboardActivity::class.java.name)
                assertThat(activity.isFinishing).isTrue()
            }
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun enableSupervisionApp_notASupervisorAccount_success_startDashboardActivity() =
        testScope.runTest {
            fakeIsSupervisorAccountApi.isSupervisorAccount = false
            fakePreferenceDataApi.preferenceData =
                mapOf(
                    SupervisionPromoFooterPreference.KEY to
                        PreferenceData(icon = 1, title = "Title 1", summary = "Summary 1"),
                    SupervisionAocFooterPreference.KEY to
                        PreferenceData(icon = 2, title = "Title 2", summary = "Summary 2"),
                )

            setUpMessengerComponent()

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            activityScenario.onActivity { activity ->
                runBlocking { delay(2000L) }
                advanceUntilIdle()
                val nextActivity = shadowOf(activity).nextStartedActivity
                assertThat(nextActivity.component?.className)
                    .isEqualTo(SupervisionDashboardActivity::class.java.name)
                assertThat(activity.isFinishing).isTrue()
            }
        }

    @Test
    fun enableSupervisionApp_finishBeforeResolved_resultCanceled() = testScope.runTest {
        activityScenario =
            ActivityScenario.launchActivityForResult(
                SupervisionDashboardLoadingActivity::class.java
            )

        activityScenario.onActivity { activity ->
            activity.finish()
            val nextActivity = shadowOf(activity).nextStartedActivity
            assertThat(nextActivity).isNull()
        }

        assertThat(activityScenario.result.resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }

    @Test
    fun enableSupervisionApp_noSupervisionComponent_startInstallActivity() = testScope.runTest {
        val activityComponentName = ComponentName(testSupervisionPackage, "FakeClassName")
        val intentFilter = IntentFilter(INSTALL_SUPERVISION_APP_ACTION)

        shadowPackageManager.addActivityIfNotPresent(activityComponentName)
        shadowPackageManager.addIntentFilterForActivity(activityComponentName, intentFilter)

        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        advanceUntilIdle()

        activityScenario.onActivity { activity ->
            val nextActivity = shadowOf(activity).nextStartedActivity
            assertThat(nextActivity.action).isEqualTo(INSTALL_SUPERVISION_APP_ACTION)
            assertThat(activity.isFinishing).isTrue()
        }
    }

    @Test
    fun enableSupervisionApp_alreadyEnabled_doesNotThrow() = testScope.runTest {
        ShadowRoleManager.addRoleHolder(
            RoleManager.ROLE_SUPERVISION,
            testSupervisionPackage,
            Process.myUserHandle(),
        )
        setUpMessengerComponent()

        try {
            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            activityScenario.onActivity { activity ->
                runBlocking { delay(2000L) }
                advanceUntilIdle()
                val nextActivity = shadowOf(activity).nextStartedActivity
                assertThat(nextActivity.component?.className)
                    .isEqualTo(SupervisionDashboardActivity::class.java.name)
                assertThat(activity.isFinishing).isTrue()
            }
        } catch (e: SecurityException) {
            fail("Should not have thrown $e")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onResume_packageUsageApiFlagEnabled_settingsSessionUpdatesFlagEnabled_disablesInjectedAppLimitsComponent() =
        testScope.runTest {
            installSupervisionPackage(testSupervisionPackage)

            val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
            addInjectedAppLimitsActivity(activityComponentName)

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            val componentEnabledSetting =
                applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
            assertThat(componentEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onResume_packageUsageApiFlagDisabled_doesNotDisableInjectedAppLimitsComponent() =
        testScope.runTest {
            installSupervisionPackage(testSupervisionPackage)

            val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
            addInjectedAppLimitsActivity(activityComponentName)

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            val componentEnabledSetting =
                applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
            assertThat(componentEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onResume_settingsSessionUpdatesFlagDisabled_doesNotDisableInjectedAppLimitsComponent() =
        testScope.runTest {
            installSupervisionPackage(testSupervisionPackage)

            val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
            addInjectedAppLimitsActivity(activityComponentName)

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            val componentEnabledSetting =
                applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
            assertThat(componentEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }

    @Test
    @DisableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onResume_bothFlagsDisabled_doesNotDisableInjectedAppLimitsComponent() = testScope.runTest {
        installSupervisionPackage(testSupervisionPackage)

        val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
        addInjectedAppLimitsActivity(activityComponentName)

        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        advanceUntilIdle()

        val componentEnabledSetting =
            applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
        assertThat(componentEnabledSetting)
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onResume_flagsEnabled_otherInjectedActivity_doesNotDisableComponent() = testScope.runTest {
        installSupervisionPackage(testSupervisionPackage)

        val activityComponentName = ComponentName(testSupervisionPackage, "OtherFeatureActivity")
        addInjectedAppLimitsActivity(
            activityComponentName,
            keyhint = "supervision.features.other_feature",
        )

        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        advanceUntilIdle()

        val componentEnabledSetting =
            applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
        assertThat(componentEnabledSetting)
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onResume_flagsEnabled_noInjectedAppLimitsActivity_doesNotThrow() = testScope.runTest {
        installSupervisionPackage(testSupervisionPackage)

        activityScenario = ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
        advanceUntilIdle()

        activityScenario.onActivity { activity -> assertThat(activity.isFinishing).isFalse() }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS,
        Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES,
    )
    fun onResume_supervisionPackageInitiallyDisabled_disablesInjectedAppLimitsComponent() =
        testScope.runTest {
            installSupervisionPackage(testSupervisionPackage, enabled = false)

            val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
            addInjectedAppLimitsActivity(activityComponentName)

            activityScenario =
                ActivityScenario.launch(SupervisionDashboardLoadingActivity::class.java)
            advanceUntilIdle()

            val componentEnabledSetting =
                applicationContext.packageManager.getComponentEnabledSetting(activityComponentName)
            assertThat(componentEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }

    @Test
    fun queryIntentActivities_packageDisabled_withoutMatchDisabledComponents_returnsEmpty() {
        installSupervisionPackage(testSupervisionPackage, enabled = false)

        val activityComponentName = ComponentName(testSupervisionPackage, "AppLimitsActivity")
        addInjectedAppLimitsActivity(activityComponentName)

        val intent =
            Intent(TileUtils.IA_SETTINGS_ACTION).apply { setPackage(testSupervisionPackage) }

        // Without MATCH_DISABLED_COMPONENTS, queryIntentActivities cannot find components in a
        // disabled package.
        val resolveInfosWithoutFlag =
            applicationContext.packageManager.queryIntentActivities(
                intent,
                PackageManager.GET_META_DATA,
            )
        assertThat(resolveInfosWithoutFlag).isEmpty()

        // With MATCH_DISABLED_COMPONENTS, queryIntentActivities discovers the component even
        // when its package is disabled.
        val resolveInfosWithFlag =
            applicationContext.packageManager.queryIntentActivities(
                intent,
                PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_META_DATA,
            )
        assertThat(resolveInfosWithFlag).isNotEmpty()
    }

    private fun installSupervisionPackage(packageName: String, enabled: Boolean = true) {
        val packageInfo =
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo =
                    ApplicationInfo().apply {
                        this.packageName = packageName
                        this.enabled = enabled
                    }
            }
        shadowPackageManager.installPackage(packageInfo)
    }

    private fun addInjectedAppLimitsActivity(
        componentName: ComponentName,
        keyhint: String? = "supervision.features.app_limits",
    ) {
        val activityInfo =
            ActivityInfo().apply {
                packageName = componentName.packageName
                name = componentName.className
                if (keyhint != null) {
                    metaData =
                        Bundle().apply {
                            putString(TileUtils.META_DATA_PREFERENCE_KEYHINT, keyhint)
                        }
                }
            }
        val intentFilter = IntentFilter(TileUtils.IA_SETTINGS_ACTION)
        shadowPackageManager.addOrUpdateActivity(activityInfo)
        shadowPackageManager.addIntentFilterForActivity(componentName, intentFilter)
    }

    private fun setUpMessengerComponent() {
        val serviceIntentAction =
            SupervisionMessengerClient.SUPERVISION_MESSENGER_SERVICE_BIND_ACTION
        val fakeServiceClassName = "FakeSupervisionMessengerService"
        val serviceComponentName = ComponentName(testSupervisionPackage, fakeServiceClassName)
        val intentFilter = IntentFilter(serviceIntentAction)

        shadowPackageManager.addServiceIfNotPresent(serviceComponentName)
        shadowPackageManager.addIntentFilterForService(serviceComponentName, intentFilter)
    }
}
