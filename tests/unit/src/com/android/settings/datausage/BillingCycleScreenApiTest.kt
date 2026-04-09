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
import android.telephony.SubscriptionInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.network.telephony.SubscriptionSettingsRepository
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub

@RunWith(AndroidJUnit4::class)
class BillingCycleScreenApiTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var tester: ApiTester
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val subInfo1 =
        SubscriptionInfo.Builder().setId(TEST_SUB_ID).setDisplayName("test_1").build()
    private val mockSubscriptionRepository = mock<SubscriptionSettingsRepository>()

    @Before
    fun setUp() = runTest {
        val telephonyFeatureProvider = FakeFeatureFactory.setupForTest().telephonyFeatureProvider
        telephonyFeatureProvider.stub {
            on { subscriptionRepository } doReturn mockSubscriptionRepository
        }

        mockSubscriptionRepository.stub {
            on { visibleActiveSubscriptionInfoList } doReturn listOf(subInfo1)
        }
        val billingCycleScreenApi = BillingCycleScreenApi()
        val allParameters = billingCycleScreenApi.getAllPossibleParameters(context).first()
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

    companion object {
        const val TEST_SUB_ID = 1
    }
}
