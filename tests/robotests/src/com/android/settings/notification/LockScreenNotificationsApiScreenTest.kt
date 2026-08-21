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

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Secure
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q2
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q4
import com.android.settings.notification.LockScreenNotificationsApiScreen.Companion.KEY_LOCK_SCREEN_NOTIFICATIONS
import com.android.settings.notification.LockScreenNotificationsGlobalPreferenceController.OFF
import com.android.settings.notification.LockScreenNotificationsGlobalPreferenceController.ON
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class LockScreenNotificationsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tester = ApiTester(LockScreenNotificationsApiScreen(), context)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun get_lockScreenNotifications_returnsValueFromSettings() {
        Secure.putInt(context.contentResolver, Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS, ON)
        assertThat(tester.get<Boolean>(KEY_LOCK_SCREEN_NOTIFICATIONS)).isTrue()

        Secure.putInt(context.contentResolver, Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS, OFF)
        assertThat(tester.get<Boolean>(KEY_LOCK_SCREEN_NOTIFICATIONS)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    fun set_lockScreenNotifications_updatesSettings() {
        shadowOf(context as Application).grantPermissions(WRITE_SECURE_SETTINGS)
        tester.set(KEY_LOCK_SCREEN_NOTIFICATIONS, true)
        assertThat(Secure.getInt(context.contentResolver, Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS))
            .isEqualTo(ON)

        tester.set(KEY_LOCK_SCREEN_NOTIFICATIONS, false)
        assertThat(Secure.getInt(context.contentResolver, Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS))
            .isEqualTo(OFF)
    }
}
