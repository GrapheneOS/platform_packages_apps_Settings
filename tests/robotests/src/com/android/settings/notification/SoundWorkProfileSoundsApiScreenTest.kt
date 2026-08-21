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

package com.android.settings.notification

import android.content.Context
import android.content.pm.UserInfo
import android.media.AudioSystem
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.api.SettingsApiContext
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.HardwareUnsupportedException
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.ApiPreference
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(AndroidJUnit4::class)
@Config(
    shadows =
        [SoundWorkProfileSoundsApiScreenTest.ShadowAudioSystem::class, ShadowUserManager::class]
)
class SoundWorkProfileSoundsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(SoundWorkProfileSoundsApiScreen())

    @Before
    fun setUp() {
        ShadowAudioSystem.setIsSingleVolume(false)
    }

    private fun setUpWorkProfile(userId: Int = 10) {
        val shadowUm = ShadowUserManager.getShadow()
        shadowUm.addUser(UserHandle.myUserId(), "Test personal profile", 0)
        shadowUm.addProfile(
            UserHandle.myUserId(),
            userId,
            "Test work profile",
            UserInfo.FLAG_MANAGED_PROFILE,
        )
        shadowUm.addUserProfile(UserHandle.of(userId))
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        setUpWorkProfile()
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        setUpWorkProfile()
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test(expected = EnterpriseRestrictionException::class)
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_noWorkProfile_throwsEnterpriseRestrictionException() {
        // No work profile set up
        tester.getLaunchIntent()
    }

    @Test(expected = HardwareUnsupportedException::class)
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_singleVolume_throwsHardwareUnsupportedException() {
        setUpWorkProfile()
        ShadowAudioSystem.setIsSingleVolume(true)
        tester.getLaunchIntent()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun get_workUsePersonalSounds_returnsValueFromSettings() {
        val workUserId = 10
        setUpWorkProfile(workUserId)

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.SYNC_PARENT_SOUNDS,
            1,
            workUserId,
        )
        assertThat(tester.get<Boolean>("prf_work_use_personal_sounds_enabled")).isTrue()

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.SYNC_PARENT_SOUNDS,
            0,
            workUserId,
        )
        assertThat(tester.get<Boolean>("prf_work_use_personal_sounds_enabled")).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun set_workUsePersonalSounds_updatesSettings() {
        val workUserId = 10
        setUpWorkProfile(workUserId)

        tester.set("prf_work_use_personal_sounds_enabled", true)
        assertThat(
                Settings.Secure.getIntForUser(
                    context.contentResolver,
                    Settings.Secure.SYNC_PARENT_SOUNDS,
                    0,
                    workUserId,
                )
            )
            .isEqualTo(1)

        tester.set("prf_work_use_personal_sounds_enabled", false)
        assertThat(
                Settings.Secure.getIntForUser(
                    context.contentResolver,
                    Settings.Secure.SYNC_PARENT_SOUNDS,
                    0,
                    workUserId,
                )
            )
            .isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun get_workUsePersonalSounds_currentUserIsManagedProfile_returnsValueFromSettings() {
        val workUserId = 10
        setUpWorkProfile(workUserId)

        val screen = SoundWorkProfileSoundsApiScreen()
        val preference =
            screen.preferences.first { it.key == "prf_work_use_personal_sounds_enabled" }
                as ApiPreference<Boolean, Boolean>
        val opContext =
            ApiOperationContext(
                context = context,
                apiContext = SettingsApiContext(context),
                userId = workUserId,
                userHandle = UserHandle.of(workUserId),
                parameters = ValidatedKeyParameters.EMPTY,
            )

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.SYNC_PARENT_SOUNDS,
            1,
            workUserId,
        )
        assertThat(runBlocking { preference.get.execute(opContext) }).isTrue()

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.SYNC_PARENT_SOUNDS,
            0,
            workUserId,
        )
        assertThat(runBlocking { preference.get.execute(opContext) }).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun set_workUsePersonalSounds_currentUserIsManagedProfile_updatesSettings() {
        val workUserId = 10
        setUpWorkProfile(workUserId)

        val screen = SoundWorkProfileSoundsApiScreen()
        val preference =
            screen.preferences.first { it.key == "prf_work_use_personal_sounds_enabled" }
                as ApiPreference<Boolean, Boolean>
        val opContext =
            ApiOperationContext(
                context = context,
                apiContext = SettingsApiContext(context),
                userId = workUserId,
                userHandle = UserHandle.of(workUserId),
                parameters = ValidatedKeyParameters.EMPTY,
            )

        runBlocking { preference.set!!.execute(opContext, true) }
        assertThat(
                Settings.Secure.getIntForUser(
                    context.contentResolver,
                    Settings.Secure.SYNC_PARENT_SOUNDS,
                    0,
                    workUserId,
                )
            )
            .isEqualTo(1)

        runBlocking { preference.set!!.execute(opContext, false) }
        assertThat(
                Settings.Secure.getIntForUser(
                    context.contentResolver,
                    Settings.Secure.SYNC_PARENT_SOUNDS,
                    0,
                    workUserId,
                )
            )
            .isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun workUsePersonalSounds_warning_onlyWhenTurningOn() {
        val screen = SoundWorkProfileSoundsApiScreen()
        val preference =
            screen.preferences.first { it.key == "prf_work_use_personal_sounds_enabled" }
                as ApiPreference<Boolean, Boolean>
        val setConfig = preference.set!!
        val warning = setConfig.warning!!

        assertThat(warning.warningRes).isEqualTo(R.string.work_sync_dialog_message)

        val opContext =
            ApiOperationContext(
                context = context,
                apiContext = SettingsApiContext(context),
                parameters = ValidatedKeyParameters.EMPTY,
            )

        runBlocking {
            val valuePrecondition = warning.valuePreconditions.first()

            // When turning on (value = true), warning should be allowed (shown)
            val resultTrue = valuePrecondition.evaluate(opContext, true)
            assertThat(resultTrue).isEqualTo(Allowed)

            // When turning off (value = false), warning should be disallowed (not shown)
            val resultFalse = valuePrecondition.evaluate(opContext, false)
            assertThat(resultFalse).isInstanceOf(Custom::class.java)
            assertThat((resultFalse as Custom).getReason(context))
                .isEqualTo(
                    context.getString(
                        R.string.sound_work_profiles_use_personal_sounds_warning_not_showing
                    )
                )
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun get_workUsePersonalSounds_settingNotSet_returnsFalse() {
        val workUserId = 10
        setUpWorkProfile(workUserId)

        // Verifies that when the setting is not explicitly set, it defaults to false (0)
        assertThat(tester.get<Boolean>("prf_work_use_personal_sounds_enabled")).isFalse()
    }

    @Implements(AudioSystem::class)
    object ShadowAudioSystem {
        private var isSingleVolume = false

        fun setIsSingleVolume(single: Boolean) {
            isSingleVolume = single
        }

        @Implementation
        @JvmStatic
        fun isSingleVolume(context: Context): Boolean {
            return isSingleVolume
        }
    }
}
