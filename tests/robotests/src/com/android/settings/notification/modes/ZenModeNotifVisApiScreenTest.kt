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
import android.service.notification.ZenPolicy.VISUAL_EFFECT_AMBIENT
import android.service.notification.ZenPolicy.VISUAL_EFFECT_FULL_SCREEN_INTENT
import android.service.notification.ZenPolicy.VISUAL_EFFECT_NOTIFICATION_LIST
import android.service.notification.ZenPolicy.VISUAL_EFFECT_PEEK
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.notification.modes.ZenModeNotifVisApiScreen.Companion.PARAM_MODE_NAME
import com.android.settings.notification.modes.ZenModeNotifVisApiScreen.Companion.PREF_KEY_POP_UP_NOTIFICATIONS
import com.android.settings.notification.modes.ZenModeNotifVisApiScreen.Companion.PREF_KEY_SHOW_IN_LIST
import com.android.settings.notification.modes.ZenModeNotifVisApiScreen.Companion.PREF_KEY_TURN_ON_SCREEN
import com.android.settings.notification.modes.ZenModeNotifVisApiScreen.Companion.PREF_KEY_WAKE_FOR_NOTIFICATIONS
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
class ZenModeNotifVisApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(ZenModeNotifVisApiScreen())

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

    // --- PREF_KEY_TURN_ON_SCREEN ---

    @Test
    fun getTurnOnScreen_suppressed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_FULL_SCREEN_INTENT, false)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)).isTrue()
    }

    @Test
    fun getTurnOnScreen_allowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_FULL_SCREEN_INTENT, true)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)).isEqualTo(false)
    }

    @Test
    fun setTurnOnScreen_true_suppressesEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_FULL_SCREEN_INTENT, true)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_TURN_ON_SCREEN, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(
                captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_FULL_SCREEN_INTENT, true)
            )
            .isEqualTo(false)
    }

    @Test
    fun setTurnOnScreen_false_allowsEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_FULL_SCREEN_INTENT, false)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_TURN_ON_SCREEN, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(
                captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_FULL_SCREEN_INTENT, true)
            )
            .isEqualTo(true)
    }

    // --- PREF_KEY_WAKE_FOR_NOTIFICATIONS ---

    @Test
    fun getWakeForNotifications_suppressed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_AMBIENT, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_WAKE_FOR_NOTIFICATIONS)).isTrue()
    }

    @Test
    fun getWakeForNotifications_allowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_AMBIENT, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_WAKE_FOR_NOTIFICATIONS)).isEqualTo(false)
    }

    @Test
    fun setWakeForNotifications_true_suppressesEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_AMBIENT, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_WAKE_FOR_NOTIFICATIONS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_AMBIENT, true))
            .isEqualTo(false)
    }

    @Test
    fun setWakeForNotifications_false_allowsEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_AMBIENT, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_WAKE_FOR_NOTIFICATIONS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_AMBIENT, true))
            .isEqualTo(true)
    }

    // --- PREF_KEY_SHOW_IN_LIST ---

    @Test
    fun getShowInList_suppressed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_NOTIFICATION_LIST, false)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_SHOW_IN_LIST)).isTrue()
    }

    @Test
    fun getShowInList_allowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_NOTIFICATION_LIST, true)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_SHOW_IN_LIST)).isEqualTo(false)
    }

    @Test
    fun setShowInList_true_suppressesEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_NOTIFICATION_LIST, true)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_SHOW_IN_LIST, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_NOTIFICATION_LIST, true))
            .isEqualTo(false)
    }

    @Test
    fun setShowInList_false_allowsEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder()
                        .showVisualEffect(VISUAL_EFFECT_NOTIFICATION_LIST, false)
                        .build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_SHOW_IN_LIST, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_NOTIFICATION_LIST, true))
            .isEqualTo(true)
    }

    // --- PREF_KEY_POP_UP_NOTIFICATIONS ---

    @Test
    fun getPopUpNotifications_suppressed_returnsTrue() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_PEEK, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_POP_UP_NOTIFICATIONS)).isTrue()
    }

    @Test
    fun getPopUpNotifications_allowed_returnsFalse() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_PEEK, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_POP_UP_NOTIFICATIONS)).isEqualTo(false)
    }

    @Test
    fun setPopUpNotifications_true_suppressesEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_PEEK, true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_POP_UP_NOTIFICATIONS, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_PEEK, true))
            .isEqualTo(false)
    }

    @Test
    fun setPopUpNotifications_false_allowsEffect() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setZenPolicy(
                    ZenPolicy.Builder().showVisualEffect(VISUAL_EFFECT_PEEK, false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_POP_UP_NOTIFICATIONS, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.policy.isVisualEffectAllowed(VISUAL_EFFECT_PEEK, true))
            .isEqualTo(true)
    }

    // --- PRECONDITIONS ---

    @Test
    fun get_modeNotFound_throwsException() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)
        }
    }

    @Test
    fun get_modeDisabled_throwsException() {
        val mode =
            TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).setEnabled(false).build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)
        }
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

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)
        }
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

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(PREF_KEY_TURN_ON_SCREEN)
        }
    }

    companion object {
        private const val TEST_MODE_NAME = "Test mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}
