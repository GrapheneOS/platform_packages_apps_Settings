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

package com.android.settings.applications.specialaccess

import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowAlarmsAndRemindersAppDetailApiFirstScreen::class])
class AlarmsAndRemindersAppDetailApiFirstScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val screen = AlarmsAndRemindersAppDetailApiFirstScreen()
    private val tester = ApiTester(screen)

    @Before
    fun setUp() {
        ShadowAlarmsAndRemindersAppDetailApiFirstScreen.appList = emptyList()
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
    fun key_isCorrect() {
        assertThat(screen.key).isEqualTo(AlarmsAndRemindersAppDetailApiFirstScreen.KEY)
    }

    @Test
    fun category_isApps() {
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.APPS)
    }

    @Test
    fun getSpaRoute_returnsCorrectRoute() {
        val packageName = "com.android.test.app"
        ShadowAlarmsAndRemindersAppDetailApiFirstScreen.appList = listOf(packageName)

        val keyParameters =
            screen.parametersSchema!!.prepare(
                AlarmsAndRemindersAppDetailApiFirstScreen.ARG_PACKAGE_NAME to packageName
            )
        screen.initializeParameters(keyParameters)

        val route = screen.getSpaRoute()

        assertThat(route)
            .isEqualTo(
                "TogglePermissionAppInfoPage/AlarmsAndReminders/$packageName/${UserHandle.myUserId()}"
            )
    }
}

@Implements(AlarmsAndRemindersAppDetailApiFirstScreen::class)
internal class ShadowAlarmsAndRemindersAppDetailApiFirstScreen {
    companion object {
        var appList: List<String> = emptyList()
    }

    @Implementation fun getAlarmsAndRemindersAppList(): List<String> = appList
}
