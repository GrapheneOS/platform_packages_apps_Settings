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

import android.app.Flags
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StatusBarSettingsNotificationApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var screen: StatusBarSettingsNotificationApiScreen

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        screen = StatusBarSettingsNotificationApiScreen()
        tester = ApiTester(screen, context)
    }

    @Test
    fun metadata_isValid() {
        assertThat(screen.key).isEqualTo(StatusBarSettingsNotificationApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.NOTIFICATIONS)
        assertThat(screen.fragmentClass()).isEqualTo(StatusBarSettings::class.java)
        assertThat(screen.purpose).isEqualTo(R.string.status_bar_settings_screen_purpose)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun isFlagEnabled_flagOn_returnsTrue() {
        assertThat(screen.isFlagEnabled(context)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun isFlagEnabled_flagOff_returnsFalse() {
        assertThat(screen.isFlagEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun getScreen_flagOn_returnsNonNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    fun getScreen_flagOff_returnsNull() {
        assertThat(tester.getScreen()).isNull()
    }
}
