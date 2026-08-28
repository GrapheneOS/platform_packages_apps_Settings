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

package com.android.settings.personalcontext

import android.Manifest.permission.PERSONAL_CONTEXT_WRITE_SETTINGS
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.service.personalcontext.PersonalContextManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.MissingPermissionException
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class PersonalContextSettingsApiScreenTest {
    private val tester = ApiTester(PersonalContextSettingsApiScreen())
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication: ShadowApplication = shadowOf(context as Application)
    private val manager = mock<PersonalContextManager>()

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(PERSONAL_CONTEXT_WRITE_SETTINGS)
        shadowApplication.setSystemService(Context.PERSONAL_CONTEXT_SERVICE, manager)
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enablePersonalContextManagerService,
            true,
        )
        SettingsShadowResources.overrideResource(R.bool.config_personalContextSystemSettings, true)
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getLaunchIntent_preconditionNotMet_isNull() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enablePersonalContextManagerService,
            false,
        )

        assertThrows(FailedPreconditionException::class.java) { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getLaunchIntent_preconditionMet_isNotNull() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getSetting_enabled() {
        manager.stub { on { isEnabled } doReturn true }
        assertThat(tester.get<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY))
            .isTrue()
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getSetting_disabled() {
        manager.stub { on { isEnabled } doReturn false }
        assertThat(tester.get<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY))
            .isFalse()
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun setSetting_true() {
        tester.set<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY, true)
        verify(manager).isEnabled = true
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun setSetting_false() {
        tester.set<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY, false)
        verify(manager).isEnabled = false
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun personalContextConfigDisabled_throwsException() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enablePersonalContextManagerService,
            false,
        )

        assertThrows(FailedPreconditionException::class.java) {
            tester.get<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY)
        }

        assertThrows(FailedPreconditionException::class.java) {
            tester.set<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY, true)
        }
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun personalContextSystemSettingsConfigDisabled_throwsException() {
        SettingsShadowResources.overrideResource(R.bool.config_personalContextSystemSettings, false)

        assertThrows(FailedPreconditionException::class.java) {
            tester.get<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY)
        }

        assertThrows(FailedPreconditionException::class.java) {
            tester.set<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY, true)
        }
    }

    @Test
    @EnableFlags(android.service.personalcontext.Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun setSetting_failWritePermission() {
        shadowApplication.denyPermissions(PERSONAL_CONTEXT_WRITE_SETTINGS)
        assertThrows(MissingPermissionException::class.java) {
            tester.set<Boolean>(PersonalContextSettingsApiScreen.MAIN_SWITCH_PREFERENCE_KEY, true)
        }
    }
}
