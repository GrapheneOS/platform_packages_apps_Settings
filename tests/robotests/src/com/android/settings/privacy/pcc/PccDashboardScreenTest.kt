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

package com.android.settings.privacy.pcc

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.ACTION_PRIVATE_COMPUTE_CORE_AUDIT_LOG_DASHBOARD
import androidx.test.core.app.ApplicationProvider
import com.android.settings.api.SettingsApiContext
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PccDashboardScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tester = ApiTester(PccDashboardScreen(), context)
    }

    @Test
    @EnableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun getLaunchIntent_intentResolvable_returnsIntent() {
        registerFakeActivity()
        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
        assertThat(intent.action).isEqualTo(ACTION_PRIVATE_COMPUTE_CORE_AUDIT_LOG_DASHBOARD)
    }

    @Test
    @EnableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun getLaunchIntent_intentNotResolvable_throwsException() {
        val componentName =
            android.content.ComponentName(context.packageName, PCC_DASHBOARD_ACTIVITY)
        context.packageManager.setComponentEnabledSetting(
            componentName,
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            android.content.pm.PackageManager.DONT_KILL_APP,
        )

        assertThrows(DisabledByDeviceConfigurationException::class.java) {
            tester.getLaunchIntent()
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun precondition_whenIntentResolvable_allowed() {
        runBlocking {
            registerFakeActivity()
            val screen = PccDashboardScreen()
            val operationContext =
                ApiOperationContext(
                    context = context,
                    apiContext = SettingsApiContext(context),
                    parameters = ValidatedKeyParameters.EMPTY,
                )

            val results = screen.screenPreconditions.map { it.evaluate(operationContext) }

            assertThat(results).containsExactly(Allowed)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_PCC_KOTLIN_MIGRATION_ENABLED)
    fun precondition_whenIntentNotResolvable_disabled() {
        runBlocking {
            val componentName =
                android.content.ComponentName(context.packageName, PCC_DASHBOARD_ACTIVITY)
            context.packageManager.setComponentEnabledSetting(
                componentName,
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP,
            )
            val screen = PccDashboardScreen()
            val operationContext =
                ApiOperationContext(
                    context = context,
                    apiContext = SettingsApiContext(context),
                    parameters = ValidatedKeyParameters.EMPTY,
                )

            val results = screen.screenPreconditions.map { it.evaluate(operationContext) }

            assertThat(results.first()).isInstanceOf(DisabledByDeviceConfiguration::class.java)
        }
    }

    private fun registerFakeActivity() {
        val packageManager = context.packageManager
        val shadowPackageManager = shadowOf(packageManager)
        val intent =
            Intent(ACTION_PRIVATE_COMPUTE_CORE_AUDIT_LOG_DASHBOARD).apply {
                setPackage(context.packageName)
            }
        val resolveInfo =
            ResolveInfo().apply {
                activityInfo =
                    ActivityInfo().apply {
                        packageName = context.packageName
                        name = PCC_DASHBOARD_ACTIVITY
                    }
            }
        shadowPackageManager.addResolveInfoForIntent(intent, listOf(resolveInfo))
    }

    companion object {
        private const val PCC_DASHBOARD_ACTIVITY =
            "com.android.settings.Settings\$PccDashboardActivity"
    }
}
