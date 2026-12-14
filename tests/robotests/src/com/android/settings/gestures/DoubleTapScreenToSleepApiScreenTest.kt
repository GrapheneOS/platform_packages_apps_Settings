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

package com.android.settings.gestures

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.R
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.HardwareUnsupportedException
import com.android.settings.testutils2.MissingPermissionException
import com.android.systemui.Flags.FLAG_DOUBLE_TAP_TO_SLEEP
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Config(shadows = [SettingsShadowResources::class])
@RunWith(AndroidJUnit4::class)
class DoubleTapScreenToSleepApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(DoubleTapScreenToSleepApiScreen())

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4, FLAG_DOUBLE_TAP_TO_SLEEP)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    fun getLaunchIntent_withSupportAndFlag_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    fun getLaunchIntent_withoutHardwareSupport_throwsHardwareUnsupportedException() {
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, false)

        assertFailsWith<HardwareUnsupportedException> { tester.getLaunchIntent() }
    }

    @Test
    @DisableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    fun getScreen_withoutSystemUIFlag_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getMainSwitchPreference_defaultOn_returnTrue() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.DOUBLE_TAP_TO_SLEEP,
            DoubleTapScreenToSleepApiScreen.ON,
        )

        assertThat(tester.get<Boolean>(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY)).isTrue()
    }

    @Test
    fun getMainSwitchPreference_defaultOff_returnFalse() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.DOUBLE_TAP_TO_SLEEP,
            DoubleTapScreenToSleepApiScreen.OFF,
        )

        assertThat(tester.get<Boolean>(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY)).isFalse()
    }

    @Test
    fun setMainSwitchPreference_asTrue_returnOn() {
        tester.set(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY, true)

        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.DOUBLE_TAP_TO_SLEEP,
                    DoubleTapScreenToSleepApiScreen.OFF,
                )
            )
            .isEqualTo(DoubleTapScreenToSleepApiScreen.ON)
    }

    @Test
    fun setMainSwitchPreference_asFalse_returnOff() {
        tester.set(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY, false)

        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.DOUBLE_TAP_TO_SLEEP,
                    DoubleTapScreenToSleepApiScreen.ON,
                )
            )
            .isEqualTo(DoubleTapScreenToSleepApiScreen.OFF)
    }

    @Test
    fun combinedSwitchUpdatesHomeAndLockOnly() {
        val resolver = context.contentResolver
        Settings.Secure.putInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN, 1)
        Settings.Secure.putInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN, 0)
        Settings.Secure.putInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR, 0)

        assertThat(tester.get<Boolean>(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY)).isFalse()
        tester.set(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY, true)
        assertThat(
                Settings.Secure.getInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN)
            )
            .isEqualTo(1)
        assertThat(Settings.Secure.getInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR))
            .isEqualTo(0)
    }

    @Test
    fun setMainSwitchPreference_noPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)

        assertFailsWith<MissingPermissionException> {
            tester.set(DoubleTapScreenToSleepApiScreen.MAIN_SWITCH_KEY, true)
        }
    }
}
