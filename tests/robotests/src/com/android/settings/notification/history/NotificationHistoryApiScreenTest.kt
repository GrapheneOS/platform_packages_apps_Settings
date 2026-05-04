/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.notification.history

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationHistoryApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(NotificationHistoryApiScreen())

    @Before
    fun setUp() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.NOTIFICATION_HISTORY_ENABLED,
            0,
        )
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_isNotNull() {
        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
        assertThat(intent.component?.className)
            .isEqualTo(NotificationHistoryActivity::class.java.name)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getNotificationHistory_returnsFalseByDefault() {
        assertThat(tester.get<Boolean>(NotificationHistoryApiScreen.PREF_KEY_HISTORY)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getNotificationHistory_returnsTrueWhenEnabled() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.NOTIFICATION_HISTORY_ENABLED,
            1,
        )
        assertThat(tester.get<Boolean>(NotificationHistoryApiScreen.PREF_KEY_HISTORY)).isTrue()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setNotificationHistory_updatesSetting() {
        tester.set(NotificationHistoryApiScreen.PREF_KEY_HISTORY, true)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.NOTIFICATION_HISTORY_ENABLED,
                    0,
                )
            )
            .isEqualTo(1)

        tester.set(NotificationHistoryApiScreen.PREF_KEY_HISTORY, false)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.NOTIFICATION_HISTORY_ENABLED,
                    0,
                )
            )
            .isEqualTo(0)
    }
}
