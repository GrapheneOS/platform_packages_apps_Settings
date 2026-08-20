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

package com.android.settings.network.apn

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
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
class ApnEditScreenApiTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsApiContext = SettingsApiContext(context)
    private val mockApnsRepository = mock<ApnsRepository>()
    private lateinit var screen: ApnEditScreenApi
    private lateinit var tester: ApiTester

    @Before
    fun setUp() = runTest {
        val factory = FakeFeatureFactory.setupForTest()
        factory.mTelephonyFeatureProvider.stub { on { apnsRepository } doReturn mockApnsRepository }

        mockApnsRepository.stub {
            onBlocking { getApnList() } doReturn listOf(TEST_APN_DATA)
            on { getApnKeyData(TEST_KEY) } doReturn TEST_APN_DATA
        }

        screen = ApnEditScreenApi()
        tester = ApiTester(screen)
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
    fun getSpaRoute_edit_returnsCorrectRoute() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val route = screen.getSpaRoute()

        assertThat(route).isEqualTo("ApnEdit/editUrl/YXBpX3VyaS8x/1")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getParameterOptions_returnsCorrectOptions() = runTest {
        val options = tester.getParameterOptions(ApnEditScreenApi.PARAMETER_KEY)

        assertThat(options).contains(TEST_KEY)
    }

    @Test
    fun getScreenTags_containsAppFunctionMobileData() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_MOBILE_DATA)
    }

    private companion object {
        const val TEST_KEY = "1/api_uri/1"
        val TEST_APN_DATA =
            ApnsRepository.ApnKeyData(
                key = TEST_KEY,
                subId = 1,
                apnUri = "api_uri/1",
                apnId = 1,
                apnName = "apn_name",
                description = "description",
            )
    }
}
