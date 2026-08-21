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
import android.service.notification.ZenDeviceEffects
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.notification.modes.ZenModeDisplayApiScreen.Companion.PARAM_MODE_NAME
import com.android.settings.notification.modes.ZenModeDisplayApiScreen.Companion.PREF_KEY_DARK_THEME
import com.android.settings.notification.modes.ZenModeDisplayApiScreen.Companion.PREF_KEY_DIM_WALLPAPER
import com.android.settings.notification.modes.ZenModeDisplayApiScreen.Companion.PREF_KEY_GRAYSCALE
import com.android.settings.notification.modes.ZenModeDisplayApiScreen.Companion.PREF_KEY_KEEP_SCREEN_DARK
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
class ZenModeDisplayApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(ZenModeDisplayApiScreen())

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

    // --- PREF_KEY_GRAYSCALE ---

    @Test
    fun getGrayscale_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldDisplayGrayscale(true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_GRAYSCALE)).isTrue()
    }

    @Test
    fun getGrayscale_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldDisplayGrayscale(false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_GRAYSCALE)).isEqualTo(false)
    }

    @Test
    fun setGrayscale_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldDisplayGrayscale(false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_GRAYSCALE, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldDisplayGrayscale()).isEqualTo(true)
    }

    @Test
    fun setGrayscale_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldDisplayGrayscale(true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_GRAYSCALE, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldDisplayGrayscale()).isEqualTo(false)
    }

    // --- PREF_KEY_KEEP_SCREEN_DARK ---

    @Test
    fun getKeepScreenDark_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldSuppressAmbientDisplay(true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_KEEP_SCREEN_DARK)).isTrue()
    }

    @Test
    fun getKeepScreenDark_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldSuppressAmbientDisplay(false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_KEEP_SCREEN_DARK)).isEqualTo(false)
    }

    @Test
    fun setKeepScreenDark_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldSuppressAmbientDisplay(false).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_KEEP_SCREEN_DARK, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldSuppressAmbientDisplay()).isEqualTo(true)
    }

    @Test
    fun setKeepScreenDark_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(
                    ZenDeviceEffects.Builder().setShouldSuppressAmbientDisplay(true).build()
                )
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_KEEP_SCREEN_DARK, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldSuppressAmbientDisplay()).isEqualTo(false)
    }

    // --- PREF_KEY_DIM_WALLPAPER ---

    @Test
    fun getDimWallpaper_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldDimWallpaper(true).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_DIM_WALLPAPER)).isTrue()
    }

    @Test
    fun getDimWallpaper_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldDimWallpaper(false).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_DIM_WALLPAPER)).isEqualTo(false)
    }

    @Test
    fun setDimWallpaper_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldDimWallpaper(false).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_DIM_WALLPAPER, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldDimWallpaper()).isEqualTo(true)
    }

    @Test
    fun setDimWallpaper_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldDimWallpaper(true).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_DIM_WALLPAPER, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldDimWallpaper()).isEqualTo(false)
    }

    // --- PREF_KEY_DARK_THEME ---

    @Test
    fun getDarkTheme_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldUseNightMode(true).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_DARK_THEME)).isTrue()
    }

    @Test
    fun getDarkTheme_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldUseNightMode(false).build())
                .build()
        setupBackendAndParameters(mode)

        assertThat(tester.get<Boolean>(PREF_KEY_DARK_THEME)).isEqualTo(false)
    }

    @Test
    fun setDarkTheme_true() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldUseNightMode(false).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_DARK_THEME, true)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldUseNightMode()).isEqualTo(true)
    }

    @Test
    fun setDarkTheme_false() {
        val mode =
            TestModeBuilder()
                .setName(TEST_MODE_NAME)
                .setId(TEST_MODE_ID)
                .setDeviceEffects(ZenDeviceEffects.Builder().setShouldUseNightMode(true).build())
                .build()
        setupBackendAndParameters(mode)

        tester.set(PREF_KEY_DARK_THEME, false)

        val captor = ArgumentCaptor.forClass(ZenMode::class.java)
        verify(zenModesBackend).updateMode(captor.capture())
        assertThat(captor.value.deviceEffects.shouldUseNightMode()).isEqualTo(false)
    }

    // --- PRECONDITIONS ---

    @Test
    fun get_modeNotFound_throwsException() {
        val mode = TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).build()
        setupBackendAndParameters(mode)

        zenModesBackend.stub { on { modes } doReturn emptyList() }

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_GRAYSCALE) }
    }

    @Test
    fun get_modeDisabled_throwsException() {
        val mode =
            TestModeBuilder().setName(TEST_MODE_NAME).setId(TEST_MODE_ID).setEnabled(false).build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_GRAYSCALE) }
    }

    @Test
    fun get_cannotEditPolicy_throwsException() {
        // Active manual DND with interruption filter ALARMS should have canEditPolicy() == false
        val mode =
            TestModeBuilder()
                .makeManualDnd()
                .setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS)
                .setActive(true)
                .build()
        setupBackendAndParameters(mode)

        assertFailsWith<FailedPreconditionException> { tester.get<Boolean>(PREF_KEY_GRAYSCALE) }
    }

    companion object {
        private const val TEST_MODE_NAME = "Test mode"
        private const val TEST_MODE_ID = "test_mode_id"
    }
}
