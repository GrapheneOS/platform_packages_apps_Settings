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
import android.service.notification.ZenPolicy
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.notification.modes.ZenModeCallsApiScreen.Companion.PREF_KEY_ALLOWED_CALLS
import com.android.settings.notification.modes.ZenModeCallsApiScreen.Companion.PREF_KEY_REPEAT_CALLERS
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.InvalidPreferenceException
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
import org.mockito.ArgumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ZenModeCallsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(ZenModeCallsApiScreen())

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
            Parameters(ZenModeCallsApiScreen.PARAM_MODE_NAME to mode.name)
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

    // --- PREF_KEY_ALLOWED_CALLS ---

    @Test
    fun getAllowedCalls_starredContacts_returnsStarredContacts() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_STARRED).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Int>(PREF_KEY_ALLOWED_CALLS))
            .isEqualTo(CallerType.STARRED_CONTACTS.asApiValue)
    }

    @Test
    fun getAllowedCalls_contacts_returnsContacts() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_CONTACTS).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Int>(PREF_KEY_ALLOWED_CALLS))
            .isEqualTo(CallerType.CONTACTS.asApiValue)
    }

    @Test
    fun getAllowedCalls_anyone_returnsAnyone() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Int>(PREF_KEY_ALLOWED_CALLS)).isEqualTo(CallerType.ANYONE.asApiValue)
    }

    @Test
    fun getAllowedCalls_none_returnsNone() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_NONE).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Int>(PREF_KEY_ALLOWED_CALLS)).isEqualTo(CallerType.NONE.asApiValue)
    }

    @Test
    fun setAllowedCalls_starredContacts_callsBackend() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_ALLOWED_CALLS, CallerType.STARRED_CONTACTS.asApiValue)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.priorityCallSenders).isEqualTo(ZenPolicy.PEOPLE_TYPE_STARRED)
    }

    // --- PREF_KEY_REPEAT_CALLERS ---

    @Test
    fun getRepeatCallers_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowRepeatCallers(true).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_REPEAT_CALLERS)).isTrue()
    }

    @Test
    fun getRepeatCallers_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowRepeatCallers(false).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_REPEAT_CALLERS)).isFalse()
    }

    @Test
    fun getRepeatCallers_anyoneAllowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_REPEAT_CALLERS)).isTrue()
    }

    @Test
    fun setRepeatCallers_true_callsBackend() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowRepeatCallers(false).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_REPEAT_CALLERS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.priorityCategoryRepeatCallers)
            .isEqualTo(ZenPolicy.STATE_ALLOW)
    }

    @Test
    fun setRepeatCallers_false_callsBackend() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(ZenPolicy.Builder().allowRepeatCallers(true).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_REPEAT_CALLERS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.priorityCategoryRepeatCallers)
            .isEqualTo(ZenPolicy.STATE_DISALLOW)
    }

    @Test
    fun setRepeatCallers_anyoneAllowed_throwsException() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                .setZenPolicy(ZenPolicy.Builder().allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).build())
                .build()
        setupBackendAndParameters(mode)

        // This should probably validate otherScreen/PrefKey but those are not present in the
        // exception (or indeed even stored in the InvalidPreference result) today.
        val failure =
            assertFailsWith<InvalidPreferenceException> {
                tester.set(PREF_KEY_REPEAT_CALLERS, false)
            }
        assertThat(failure).hasMessageThat().contains("Calls from anyone are allowed to interrupt")
    }

    // --- PRECONDITIONS ---

    @Test
    fun getLaunchIntent_modeNotFound_throwsException() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)
        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    companion object {
        private const val TEST_MODE_NAME = "Test mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}
