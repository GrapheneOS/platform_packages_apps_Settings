/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the \"License\");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an \"AS IS\" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.datausage

import android.content.Context
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.datausage.BillingCycleScreenApi.Companion.DATA_LIMIT_BYTES_KEY
import com.android.settings.datausage.BillingCycleScreenApi.Companion.DATA_LIMIT_SWITCH_KEY
import com.android.settings.datausage.BillingCycleScreenApi.Companion.DATA_WARNING_SWITCH_KEY
import com.android.settings.datausage.lib.NetworkPolicyRepository
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class BillingCycleScreenApiTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockNetworkPolicyRepository: NetworkPolicyRepository

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsApiContext = SettingsApiContext(context)
    private lateinit var tester: ApiTester

    @Before
    fun setUp() = runTest {
        val telephonyFeatureProvider = FakeFeatureFactory.setupForTest().telephonyFeatureProvider
        telephonyFeatureProvider.stub {
            on { networkPolicyRepository } doReturn mockNetworkPolicyRepository
        }

        val billingCycleScreenApi = BillingCycleScreenApi()
        val allParameters =
            billingCycleScreenApi.getAllPossibleParameters(context, settingsApiContext).first()
        billingCycleScreenApi.initializeParameters(allParameters)
        tester = ApiTester(billingCycleScreenApi)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionMobileData() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_MOBILE_DATA)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun prepareScreenExtras_putParameterToIntentExtra() {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val extras: Bundle = tester.getLaunchScreenExtras()
        assertThat(extras.getInt(BillingCycleScreenApi.PARAM_KEY)).isEqualTo(TEST_SUB_ID)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_isNotNull() {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataWarningSwitch_dataWarningIsEnabled_returnTrue() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { isDataWarningEnabled(TEST_SUB_ID) } doReturn true
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<Boolean>(DATA_WARNING_SWITCH_KEY, parameters)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataWarningSwitch_dataWarningIsNotEnabled_returnTrue() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { isDataWarningEnabled(TEST_SUB_ID) } doReturn false
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<Boolean>(DATA_WARNING_SWITCH_KEY, parameters)

        assertThat(result).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataWarningSwitch_toTrue_setDataWarningEnabledTrue() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(DATA_WARNING_SWITCH_KEY, true, parameters)

        verify(mockNetworkPolicyRepository).setDataWarningEnabled(TEST_SUB_ID, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataWarningSwitch_toFalse_setDataWarningEnabledFalse() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(DATA_WARNING_SWITCH_KEY, false, parameters)

        verify(mockNetworkPolicyRepository).setDataWarningEnabled(TEST_SUB_ID, false)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataWarningBytes_returnBytes() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { getPolicyWarningBytes(TEST_SUB_ID) } doReturn 2000000000L
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<String>(BillingCycleScreenApi.DATA_WARNING_BYTES_KEY, parameters)

        assertThat(result).isEqualTo("2000000000")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataWarningBytes_setPolicyWarningBytes() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(BillingCycleScreenApi.DATA_WARNING_BYTES_KEY, "3000000000", parameters)

        verify(mockNetworkPolicyRepository).setPolicyWarningBytes(TEST_SUB_ID, 3000000000L)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataLimitSwitch_dataLimitIsEnabled_returnTrue() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { isDataLimitEnabled(TEST_SUB_ID) } doReturn true
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<Boolean>(DATA_LIMIT_SWITCH_KEY, parameters)

        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataLimitSwitch_dataLimitIsNotEnabled_returnFalse() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { isDataLimitEnabled(TEST_SUB_ID) } doReturn false
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<Boolean>(DATA_LIMIT_SWITCH_KEY, parameters)

        assertThat(result).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataLimitSwitch_toTrue_setDataLimitEnabledTrue() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(DATA_LIMIT_SWITCH_KEY, true, parameters)

        verify(mockNetworkPolicyRepository).setDataLimitEnabled(TEST_SUB_ID, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataLimitSwitch_toFalse_setDataLimitEnabledFalse() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(DATA_LIMIT_SWITCH_KEY, false, parameters)

        verify(mockNetworkPolicyRepository).setDataLimitEnabled(TEST_SUB_ID, false)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataLimitBytes_returnBytes() = runTest {
        mockNetworkPolicyRepository.stub {
            onBlocking { getPolicyLimitBytes(TEST_SUB_ID) } doReturn 5000000000L
        }
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        val result = tester.get<String>(DATA_LIMIT_BYTES_KEY, parameters)

        assertThat(result).isEqualTo("5000000000")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setDataLimitBytes_setPolicyLimitBytes() = runTest {
        val parameters = Parameters(Settings.EXTRA_SUB_ID to TEST_SUB_ID.toString())
        tester.initializeScreenParameters(parameters)

        tester.set(DATA_LIMIT_BYTES_KEY, "6000000000", parameters)

        verify(mockNetworkPolicyRepository).setPolicyLimitBytes(TEST_SUB_ID, 6000000000L)
    }

    companion object {
        const val TEST_SUB_ID = 1
    }
}
