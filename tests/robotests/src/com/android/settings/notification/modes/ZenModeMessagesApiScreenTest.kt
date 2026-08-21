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

package com.android.settings.notification.modes

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.notification.modes.TestModeBuilder
import com.android.settingslib.notification.modes.ZenMode
import com.android.settingslib.notification.modes.ZenModesBackend
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ZenModeMessagesApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(ZenModeMessagesApiScreen())

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)
    private val zenModesBackend = mock<ZenModesBackend>()

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        ZenModesBackend.setInstance(zenModesBackend)
    }

    @After
    fun tearDown() {
        // Leakage: List of ZenModes is cached by DirectFiniteOptionsType.
        com.android.settingslib.metadata.preferencesapi.types.clearCache()
    }

    private fun setupBackendAndParameters(mode: ZenMode) {
        zenModesBackend.stub { on { modes } doReturn listOf(mode) }
        tester.initializeScreenParameters(
            Parameters(ZenModeMessagesApiScreen.PARAM_MODE_NAME to mode.name)
        )
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    fun getLaunchIntent_modeNotFound_throwsException() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)
        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    @Test
    fun getLaunchIntent_modeDisabled_throwsException() {
        val mode =
            TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).setEnabled(false).build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    @Test
    fun getLaunchIntent_cannotEditPolicy_throwsException() {
        val mode =
            TestModeBuilder()
                .makeManualDnd()
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS)
                .setActive(true)
                .build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    @Test
    fun getLaunchIntent_interruptionFilterAll_throwsException() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
                .build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    companion object {
        private const val TEST_MODE_NAME = "Test mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}
