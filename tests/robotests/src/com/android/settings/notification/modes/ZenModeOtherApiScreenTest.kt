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
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.content.Context
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.service.notification.ZenPolicy
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_ALARMS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_EVENTS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_MEDIA
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_REMINDERS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_SYSTEM
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PARAM_MODE_NAME
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PREF_KEY_ALARMS
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PREF_KEY_EVENTS
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PREF_KEY_MEDIA
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PREF_KEY_REMINDERS
import com.android.settings.notification.modes.ZenModeOtherApiScreen.Companion.PREF_KEY_SYSTEM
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
import org.mockito.ArgumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
@EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
class ZenModeOtherApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(ZenModeOtherApiScreen())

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
        tester.initializeScreenParameters(Parameters(PARAM_MODE_NAME to mode.name))
    }

    @Test
    fun getScreen_isNotNull() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    // --- PREF_KEY_ALARMS ---

    @Test
    fun getAlarms_allowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_ALARMS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_ALARMS)).isTrue()
    }

    @Test
    fun getAlarms_disallowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_ALARMS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_ALARMS)).isEqualTo(false)
    }

    @Test
    fun setAlarms_true_allowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_ALARMS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_ALARMS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_ALARMS, true))
            .isEqualTo(true)
    }

    @Test
    fun setAlarms_false_disallowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_ALARMS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_ALARMS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_ALARMS, true))
            .isEqualTo(false)
    }

    // --- PREF_KEY_MEDIA ---

    @Test
    fun getMedia_allowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_MEDIA, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_MEDIA)).isTrue()
    }

    @Test
    fun getMedia_disallowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_MEDIA, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_MEDIA)).isEqualTo(false)
    }

    @Test
    fun setMedia_true_allowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_MEDIA, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_MEDIA, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_MEDIA, true))
            .isEqualTo(true)
    }

    @Test
    fun setMedia_false_disallowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_MEDIA, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_MEDIA, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_MEDIA, true))
            .isEqualTo(false)
    }

    // --- PREF_KEY_SYSTEM ---

    @Test
    fun getSystem_allowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_SYSTEM, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_SYSTEM)).isTrue()
    }

    @Test
    fun getSystem_disallowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_SYSTEM, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_SYSTEM)).isEqualTo(false)
    }

    @Test
    fun setSystem_true_allowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_SYSTEM, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_SYSTEM, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_SYSTEM, true))
            .isEqualTo(true)
    }

    @Test
    fun setSystem_false_disallowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_SYSTEM, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_SYSTEM, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_SYSTEM, true))
            .isEqualTo(false)
    }

    // --- PREF_KEY_REMINDERS ---

    @Test
    fun getReminders_allowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_REMINDERS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_REMINDERS)).isTrue()
    }

    @Test
    fun getReminders_disallowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_REMINDERS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_REMINDERS)).isEqualTo(false)
    }

    @Test
    fun setReminders_true_allowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_REMINDERS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_REMINDERS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_REMINDERS, true))
            .isEqualTo(true)
    }

    @Test
    fun setReminders_false_disallowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_REMINDERS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_REMINDERS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_REMINDERS, true))
            .isEqualTo(false)
    }

    // --- PREF_KEY_EVENTS ---

    @Test
    fun getEvents_allowed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_EVENTS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_EVENTS)).isTrue()
    }

    @Test
    fun getEvents_disallowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_EVENTS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_EVENTS)).isEqualTo(false)
    }

    @Test
    fun setEvents_true_allowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_EVENTS, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_EVENTS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_EVENTS, true))
            .isEqualTo(true)
    }

    @Test
    fun setEvents_false_disallowsCategory() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().allowCategory(PRIORITY_CATEGORY_EVENTS, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_EVENTS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isCategoryAllowed(PRIORITY_CATEGORY_EVENTS, true))
            .isEqualTo(false)
    }

    // --- PRECONDITIONS ---

    @Test
    fun get_modeNotFound_throwsException() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_ALARMS) }
    }

    @Test
    fun get_modeDisabled_throwsException() {
        val mode =
            TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).setEnabled(false).build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_ALARMS) }
    }

    @Test
    fun get_cannotEditPolicy_throwsException() {
        val mode =
            TestModeBuilder()
                .makeManualDnd()
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS)
                .setActive(true)
                .build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_ALARMS) }
    }

    @Test
    fun get_interruptionFilterAll_throwsException() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setInterruptionFilter(INTERRUPTION_FILTER_ALL)
                .build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_ALARMS) }
    }

    companion object {
        private const val TEST_MODE_NAME = "Test Mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}
