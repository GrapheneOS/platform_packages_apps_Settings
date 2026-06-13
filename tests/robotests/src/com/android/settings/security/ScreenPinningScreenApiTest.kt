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

package com.android.settings.security

import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.testing.TestableContext
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowLockPatternUtils
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.CannotSetException
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.testutils2.InvalidPreferenceException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowLockPatternUtils::class])
class ScreenPinningScreenApiTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context = TestableContext(ApplicationProvider.getApplicationContext())
    private val tester = ApiTester(ScreenPinningScreenApi(), context)

    @Before
    fun setUp() {
        Settings.System.putInt(context.contentResolver, Settings.System.LOCK_TO_APP_ENABLED, 0)
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCK_TO_APP_EXIT_LOCKED, 0)
        ShadowLockPatternUtils.reset()
    }

    @After
    fun tearDown() {
        ShadowLockPatternUtils.reset()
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
    fun useAppPinning_get_works() {
        assertThat(tester.get<Boolean>(ScreenPinningScreenApi.KEY_USE_APP_PINNING)).isFalse()

        Settings.System.putInt(context.contentResolver, Settings.System.LOCK_TO_APP_ENABLED, 1)
        assertThat(tester.get<Boolean>(ScreenPinningScreenApi.KEY_USE_APP_PINNING)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun useAppPinning_set_throwsCannotSetException() {
        assertFailsWith<CannotSetException> {
            tester.set(ScreenPinningScreenApi.KEY_USE_APP_PINNING, true)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun useScreenLock_get_works() {
        Settings.System.putInt(context.contentResolver, Settings.System.LOCK_TO_APP_ENABLED, 1)
        ShadowLockPatternUtils.setKeyguardStoredPasswordQuality(1) // secure

        assertThat(tester.get<Boolean>(ScreenPinningScreenApi.KEY_USE_SCREEN_LOCK)).isFalse()

        Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCK_TO_APP_EXIT_LOCKED, 1)
        assertThat(tester.get<Boolean>(ScreenPinningScreenApi.KEY_USE_SCREEN_LOCK)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun useScreenLock_preconditionAppPinningDisabled_fails() {
        assertFailsWith<InvalidPreferenceException> {
            tester.get<Boolean>(ScreenPinningScreenApi.KEY_USE_SCREEN_LOCK)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun useScreenLock_set_throwsCannotSetException() {
        Settings.System.putInt(context.contentResolver, Settings.System.LOCK_TO_APP_ENABLED, 1)
        ShadowLockPatternUtils.setKeyguardStoredPasswordQuality(1) // secure

        assertFailsWith<CannotSetException> {
            tester.set(ScreenPinningScreenApi.KEY_USE_SCREEN_LOCK, true)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_configShowScreenPinningTrue_succeeds() {
        context
            .getOrCreateTestableResources()
            .addOverride(R.bool.config_show_screen_pinning_settings, true)

        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_configShowScreenPinningFalse_throwsException() {
        context
            .getOrCreateTestableResources()
            .addOverride(R.bool.config_show_screen_pinning_settings, false)

        assertFailsWith<DisabledByDeviceConfigurationException> { tester.getLaunchIntent() }
    }
}
