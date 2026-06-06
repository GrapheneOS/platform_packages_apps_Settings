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

package com.android.settings.print

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.print.PrintJobScreenApi.Companion.EXTRA_PRINT_JOB_ID
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.wifi.factory.WifiFeatureProvider
import com.android.settings.api.SettingsApiContext
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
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
class PrintJobScreenApiTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsApiContext = SettingsApiContext(context)
    private lateinit var provider: WifiFeatureProvider
    private val mockPrintRepository = mock<PrintRepository>()
    private val fakePrintJobIds = MutableStateFlow(listOf(TEST_PRINT_JOB_ID))
    private lateinit var tester: ApiTester

    private lateinit var screen: PrintJobScreenApi

    @Before
    fun setUp() = runTest {
        provider = FakeFeatureFactory.setupForTest().wifiFeatureProvider
        provider.stub { on { printRepository } doReturn mockPrintRepository }
        mockPrintRepository.stub { on { printJobIdsFlow() } doReturn fakePrintJobIds }

        screen = PrintJobScreenApi()
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)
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
    fun launchScreenExtra_parameterized_returnsCorrectExtras() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val extras = screen.getLaunchScreenExtra(context)

        assertThat(extras.getString(EXTRA_PRINT_JOB_ID)).isEqualTo(TEST_PRINT_JOB_ID)
    }

    private companion object {
        const val TEST_PRINT_JOB_ID = "a1111111-b222-c333-d444-e55555555555"
    }
}
