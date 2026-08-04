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
import android.service.notification.ZenPolicy
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.notification.modes.TestModeBuilder
import com.android.settingslib.notification.modes.ZenMode
import com.android.settingslib.notification.modes.ZenModesBackend
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ZenModeApiScreenBaseTest {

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
    }

    @Test
    fun validateMode_modeNotFound_fails() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>("test_validation_enabled")
        }
    }

    @Test
    fun validateMode_disabled_fails() {
        val mode =
            TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).setEnabled(false).build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>("test_validation_enabled")
        }
    }

    @Test
    fun validateMode_cannotEditPolicy_fails() {
        val mode =
            TestModeBuilder()
                .makeManualDnd()
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS)
                .setActive(true)
                .build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to mode.name)
        )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>("test_validation_edit_policy")
        }
    }

    @Test
    fun validateMode_filterAll_fails() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
                .build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>("test_validation_filter")
        }
    }

    @Test
    fun validateMode_allPass_success() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        assertThat(tester.get<Boolean>("test_validation_all")).isTrue()
    }

    @Test
    fun updateMode_callsBackend() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        tester.set("test_update_mode", true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.id).isEqualTo(TEST_MODE_ID)
    }

    @Test
    fun updatePolicy_callsBackend() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)
        val tester = ApiTester(TestBaseScreen())
        tester.initializeScreenParameters(
            Parameters(ZenModeApiScreenBase.PARAM_MODE_NAME to TEST_MODE_NAME)
        )

        tester.set("test_update_policy", true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(ZenPolicy.PRIORITY_CATEGORY_ALARMS, true))
            .isEqualTo(true)
    }

    companion object {
        private const val TEST_MODE_NAME = "Test Mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}

@ProvidePreferenceScreen("test_base_screen", parameterized = true)
class TestBaseScreen :
    PreferencesApiScreen(
        key = "test_base_screen",
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = androidx.fragment.app.Fragment::class,
        purpose = 0,
    ),
    ZenModeApiScreenBase {
    init {
        parameters {
            parameter(
                name = ZenModeApiScreenBase.PARAM_MODE_NAME,
                purpose = 0,
                required = true,
                type = ZenModes,
            )
        }

        preference(
            key = "test_validation_enabled",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            preconditions(0) { validateMode(setOf(ZenModeApiScreenBase.Validation.IS_ENABLED)) }
            get { execute { true } }
        }

        preference(
            key = "test_validation_edit_policy",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            preconditions(0) {
                validateMode(setOf(ZenModeApiScreenBase.Validation.CAN_EDIT_POLICY))
            }
            get { execute { true } }
        }

        preference(
            key = "test_validation_filter",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            preconditions(0) {
                validateMode(setOf(ZenModeApiScreenBase.Validation.HAS_INTERRUPTION_FILTER))
            }
            get { execute { true } }
        }

        preference(
            key = "test_validation_all",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            preconditions(0) {
                validateMode(
                    setOf(
                        ZenModeApiScreenBase.Validation.IS_ENABLED,
                        ZenModeApiScreenBase.Validation.CAN_EDIT_POLICY,
                        ZenModeApiScreenBase.Validation.HAS_INTERRUPTION_FILTER,
                    )
                )
            }
            get { execute { true } }
        }

        preference(
            key = "test_update_mode",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            get { execute { true } }
            set { execute { value -> updateMode { /* do nothing */ } } }
        }

        preference(
            key = "test_update_policy",
            purpose = R.string.preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            get { execute { true } }
            set {
                execute { value ->
                    updatePolicy { allowCategory(ZenPolicy.PRIORITY_CATEGORY_ALARMS, value) }
                }
            }
        }
    }
}
