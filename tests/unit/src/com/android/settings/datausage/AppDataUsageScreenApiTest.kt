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

package com.android.settings.datausage

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.api.SettingsApiContext
import com.android.settings.applications.AppInfoBase
import com.android.settings.datausage.AppDataUsageScreenApi.Companion.KEY_APP_BACKGROUND_DATA_SWITCH
import com.android.settings.datausage.AppDataUsageScreenApi.Companion.KEY_APP_PACKAGE_NAME
import com.android.settings.datausage.AppDataUsageScreenApi.Companion.KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.android.settings.wifi.repository.DataUsageRepository
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.ApiPreference
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.stub

@RunWith(AndroidJUnit4::class)
class AppDataUsageScreenApiTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var repository: DataUsageRepository
    @Mock private lateinit var mockPackageManager: PackageManager

    private lateinit var context: Context
    private lateinit var screen: AppDataUsageScreenApi
    private lateinit var tester: ApiTester
    private lateinit var systemServiceWrapper: SettingsApiContext

    private val packageName = "com.android.settings"
    private val testUid = 1000

    @Before
    fun setUp() = runTest {
        val realContext = ApplicationProvider.getApplicationContext<Context>()
        context =
            object : ContextWrapper(realContext) {
                override fun getPackageManager(): PackageManager = mockPackageManager
            }
        val factory = FakeFeatureFactory.setupForTest()
        FeatureFactory.setFactory(realContext, factory)
        systemServiceWrapper = SettingsApiContext(context)

        factory.mWifiFeatureProvider.stub { on { dataUsageRepository } doReturn repository }

        repository.stub {
            onBlocking { getPackageUid(packageName) } doReturn testUid
            onBlocking { isPolicyAllowAvailable(packageName) } doReturn true
            onBlocking { isPolicyAllow(packageName) } doReturn true
            onBlocking { isPolicyReject(packageName) } doReturn false
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn false
        }

        screen = AppDataUsageScreenApi()
        tester = ApiTester(screen)
        tester.initializeScreenParameters(Parameters(KEY_APP_PACKAGE_NAME to packageName))
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun key_isCorrect() {
        assertThat(screen.key).isEqualTo(AppDataUsageScreenApi.KEY)
    }

    @Test
    fun topLevelSettingsCategory_isApps() {
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.APPS)
    }

    @Test
    fun fragmentClass_isAppDataUsage() {
        assertThat(screen.fragmentClass()).isEqualTo(AppDataUsage::class.java)
    }

    @Test
    fun purpose_isCorrect() {
        assertThat(context.resources.getResourceEntryName(screen.purpose))
            .isEqualTo("app_data_usage_screen_purpose")
    }

    @Test
    fun alreadyPartiallyMigrated_isDataUsageAppDetailScreen() {
        assertThat(screen.alreadyPartiallyMigrated).isEqualTo(DataUsageAppDetailScreen::class)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun metadata_parameters_areConfiguredCorrectly() {
        val parametersSchema = screen.parametersSchema
        assertThat(parametersSchema).isNotNull()
        assertThat(parametersSchema!!.schema.size).isEqualTo(1)

        val parameter = parametersSchema.schema[KEY_APP_PACKAGE_NAME]!!
        assertThat(parameter.name).isEqualTo(KEY_APP_PACKAGE_NAME)
        assertThat(parameter.purpose).isEqualTo(R.string.app_data_usage_parameter_purpose)
        assertThat(parameter.required).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun prepareScreenExtras_addsPackageNameAndUid() = runTest {
        repository.stub { onBlocking { getPackageUid(packageName) } doReturn testUid }
        val parameters = screen.parametersSchema!!.prepare(KEY_APP_PACKAGE_NAME to packageName)
        screen.initializeParameters(parameters)

        val extras = screen.getLaunchScreenExtra(context)

        assertThat(extras.getString(KEY_APP_PACKAGE_NAME)).isEqualTo(packageName)
        assertThat(extras.getInt(AppInfoBase.ARG_PACKAGE_UID)).isEqualTo(testUid)
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun isFlagEnabled_flagDisabled_returnsFalse() {
        assertThat(screen.isFlagEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun isFlagEnabled_flagEnabled_returnsTrue() {
        assertThat(screen.isFlagEnabled(context)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun preferences_size_isCorrect() {
        assertThat(screen.preferences.size).isEqualTo(2)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun backgroundDataSwitch_isConfiguredCorrectly() {
        val preference =
            screen.preferences.first { it.key == KEY_APP_BACKGROUND_DATA_SWITCH }
                as ApiPreference<*, *>

        assertThat(preference.purpose).isEqualTo(R.string.app_background_data_switch_purpose)
        assertThat(preference.sensitivityLevel).isEqualTo(SensitivityLevel.DEEP_LINK_ONLY)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getBackgroundDataSwitch_isNotPolicyReject_returnsTrue() = runTest {
        repository.stub {
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn false
            onBlocking { isPolicyReject(packageName) } doReturn false
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_BACKGROUND_DATA_SWITCH, parameters)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getBackgroundDataSwitch_isPolicyReject_returnsFalse() = runTest {
        repository.stub {
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn false
            onBlocking { isPolicyReject(packageName) } doReturn true
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_BACKGROUND_DATA_SWITCH, parameters)

        assertThat(result).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun setBackgroundDataSwitch_setsPolicyRejectCorrectly() = runTest {
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        tester.set(KEY_APP_BACKGROUND_DATA_SWITCH, true, parameters)

        org.mockito.kotlin.verify(repository).setPolicyReject(packageName, false)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun unrestrictedMobileDataSwitch_isConfiguredCorrectly() {
        val preference =
            screen.preferences.first { it.key == KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH }
                as ApiPreference<*, *>

        assertThat(preference.purpose)
            .isEqualTo(R.string.app_unrestricted_mobile_data_usage_switch_purpose)
        assertThat(preference.sensitivityLevel).isEqualTo(SensitivityLevel.DEEP_LINK_ONLY)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getUnrestrictedMobileDataSwitch_isPolicyAllow_returnsTrue() = runTest {
        repository.stub {
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn false
            onBlocking { isPolicyAllow(packageName) } doReturn true
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH, parameters)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getUnrestrictedMobileDataSwitch_isNotPolicyAllow_returnsFalse() = runTest {
        repository.stub {
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn false
            onBlocking { isPolicyAllow(packageName) } doReturn false
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH, parameters)

        assertThat(result).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun setUnrestrictedMobileDataSwitch_setsPolicyAllowCorrectly() = runTest {
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        tester.set(KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH, true, parameters)

        org.mockito.kotlin.verify(repository).setPolicyAllow(packageName, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun unrestrictedMobileDataSwitchPreconditions_isPolicyAllowAvailable_returnsAllowed() =
        runTest {
            repository.stub { onBlocking { isPolicyAllowAvailable(packageName) } doReturn true }
            val preference =
                screen.preferences.first { it.key == KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH }
            val parameters = screen.parametersSchema!!.prepare(KEY_APP_PACKAGE_NAME to packageName)
            val operationContext =
                ApiOperationContext(
                    context,
                    apiContext = systemServiceWrapper,
                    parameters = parameters,
                )

            val result = preference.preconditions.first().evaluate(operationContext)

            assertThat(result).isEqualTo(Allowed)
        }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun unrestrictedMobileDataSwitchPreconditions_isNotPolicyAllowAvailable_returnsCustom() =
        runTest {
            repository.stub { onBlocking { isPolicyAllowAvailable(packageName) } doReturn false }
            val preference =
                screen.preferences.first { it.key == KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH }
            val parameters = screen.parametersSchema!!.prepare(KEY_APP_PACKAGE_NAME to packageName)
            val operationContext =
                ApiOperationContext(
                    context,
                    apiContext = systemServiceWrapper,
                    parameters = parameters,
                )

            val result = preference.preconditions.first().evaluate(operationContext)

            assertThat(result).isNotEqualTo(Allowed)
        }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun backgroundDataSwitchPreconditions_isImmutable_changeIsNotAllowed() = runTest {
        repository.stub { on { isImmutableBackgroundAndDataSaver(packageName) } doReturn true }
        val preference = screen.preferences.first { it.key == KEY_APP_BACKGROUND_DATA_SWITCH }
        val parameters = screen.parametersSchema!!.prepare(KEY_APP_PACKAGE_NAME to packageName)
        val operationContext =
            ApiOperationContext(context, apiContext = systemServiceWrapper, parameters = parameters)

        val result = preference.set!!.preconditions.first().evaluate(operationContext)

        assertThat(result).isNotEqualTo(Allowed)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getBackgroundDataSwitch_isImmutable_stateIsTrue() = runTest {
        repository.stub {
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn true
            onBlocking { isPolicyReject(packageName) } doReturn true
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_BACKGROUND_DATA_SWITCH, parameters)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun unrestrictedMobileDataSwitchPreconditions_isImmutable_changeIsNotAllowed() = runTest {
        repository.stub { on { isImmutableBackgroundAndDataSaver(packageName) } doReturn true }
        val preference =
            screen.preferences.first { it.key == KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH }
        val parameters = screen.parametersSchema!!.prepare(KEY_APP_PACKAGE_NAME to packageName)
        val operationContext =
            ApiOperationContext(context, apiContext = systemServiceWrapper, parameters = parameters)

        val result = preference.set!!.preconditions.first().evaluate(operationContext)

        assertThat(result).isNotEqualTo(Allowed)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getUnrestrictedMobileDataSwitch_isImmutable_stateIsTrue() = runTest {
        repository.stub {
            onBlocking { isPolicyAllowAvailable(packageName) } doReturn true
            on { isImmutableBackgroundAndDataSaver(packageName) } doReturn true
            onBlocking { isPolicyAllow(packageName) } doReturn false
        }
        val parameters = Parameters(KEY_APP_PACKAGE_NAME to packageName)

        val result = tester.get<Boolean>(KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH, parameters)

        assertThat(result).isTrue()
    }

    @Test
    fun tags_containsMobileDataTag() {
        assertThat(screen.tags(context))
            .asList()
            .contains(PreferencesApiScreen.APP_FUNCTION_MOBILE_DATA)
    }
}
