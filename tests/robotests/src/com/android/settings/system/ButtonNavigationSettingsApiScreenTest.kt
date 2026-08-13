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
import com.android.settings.flags.Flags
import com.android.settings.gestures.ButtonNavigationSettingsApiScreen.ButtonNavigationOrder
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.MissingPermissionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowApplication

@RunWith(AndroidJUnit4::class)
class ButtonNavigationSettingsApiScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication: ShadowApplication = shadowOf(context as Application)
    private val tester = ApiTester(ButtonNavigationSettingsApiScreen())
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    fun getButtonOrder() {
        // Default value is enabled.
        assertThat(tester.get<Int>("prf_navigation_button_order"))
            .isEqualTo(ButtonNavigationOrder.BACK_HOME_RECENTS.asApiValue)

        setButtonOrder(1)
        assertThat(tester.get<Int>("prf_navigation_button_order"))
            .isEqualTo(ButtonNavigationOrder.RECENTS_HOME_BACK.asApiValue)

        setButtonOrder(0)
        assertThat(tester.get<Int>("prf_navigation_button_order"))
            .isEqualTo(ButtonNavigationOrder.BACK_HOME_RECENTS.asApiValue)
    }

    @Test
    fun set_noPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)

        assertFailsWith<MissingPermissionException> {
            tester.set(
                "prf_navigation_button_order",
                ButtonNavigationOrder.RECENTS_HOME_BACK.asApiValue,
            )
        }
    }

    @Test
    fun setButtonOrder() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        tester.set(
            "prf_navigation_button_order",
            ButtonNavigationOrder.RECENTS_HOME_BACK.asApiValue,
        )
        assertThat(getButtonOrderFromSecureSettings())
            .isEqualTo(ButtonNavigationOrder.RECENTS_HOME_BACK.asApiValue)

        tester.set(
            "prf_navigation_button_order",
            ButtonNavigationOrder.BACK_HOME_RECENTS.asApiValue,
        )
        assertThat(getButtonOrderFromSecureSettings())
            .isEqualTo(ButtonNavigationOrder.BACK_HOME_RECENTS.asApiValue)
    }

    private fun getButtonOrderFromSecureSettings(): Int {
        return Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.NAVIGATIONBAR_KEY_ORDER,
            0,
        )
    }

    private fun setButtonOrder(value: Int) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.NAVIGATIONBAR_KEY_ORDER,
            value,
        )
    }
}
