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

import android.app.Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntelligenceBundlePreferenceApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tester = ApiTester(IntelligenceBundlePreferenceApiScreen(), context)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun getScreen_flagsEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun getScreen_noNmContextual_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @EnableFlags(FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }
}
