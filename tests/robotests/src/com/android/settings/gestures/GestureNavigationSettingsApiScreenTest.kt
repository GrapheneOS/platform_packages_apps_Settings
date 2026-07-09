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
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.provider.Settings.Secure.BACK_GESTURE_INSET_SCALE_LEFT
import android.provider.Settings.Secure.BACK_GESTURE_INSET_SCALE_RIGHT
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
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
class GestureNavigationSettingsApiScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication: ShadowApplication = shadowOf(context as Application)
    private val screen = GestureNavigationSettingsApiScreen()
    private val tester = ApiTester(screen)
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
    fun getAssistantGestureCornerSwipe() {
        // Default value is enabled.
        assertThat(tester.get<Boolean>("prf_swipe_corner_for_assistant_enabled")).isTrue()

        setAssistTouchGestureEnabled(0)
        assertThat(tester.get<Boolean>("prf_swipe_corner_for_assistant_enabled")).isFalse()

        setAssistTouchGestureEnabled(1)
        assertThat(tester.get<Boolean>("prf_swipe_corner_for_assistant_enabled")).isTrue()
    }

    @Test
    @SuppressLint("VisibleForTests")
    fun setAssistantGestureCornerSwipe() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        tester.set("prf_swipe_corner_for_assistant_enabled", true)
        assertThat(screen.getAssistTouchGestureEnabled(context)).isTrue()

        tester.set("prf_swipe_corner_for_assistant_enabled", false)
        assertThat(screen.getAssistTouchGestureEnabled(context)).isFalse()
    }

    @Test
    fun set_noPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)

        assertFailsWith<MissingPermissionException> {
            tester.set("prf_swipe_corner_for_assistant_enabled", true)
        }
    }

    @Test
    fun leftBackSensitivity_get_returnsDefaultValue() {
        assertThat(tester.get<Int>("prf_gesture_left_back_sensitivity_level")).isEqualTo(1)
    }

    @Test
    fun leftBackSensitivty_get_returnsExpectedValue() {
        val expectedValue = 2
        Settings.Secure.putFloat(
            context.contentResolver,
            BACK_GESTURE_INSET_SCALE_LEFT,
            expectedValue.toFloat(),
        )
        assertThat(tester.get<Int>("prf_gesture_left_back_sensitivity_level")).isEqualTo(expectedValue)
    }

    @Test
    @SuppressLint("VisibleForTests")
    fun leftBackSensitivty_set_updatesValue() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        val newValue = 0
        tester.set("prf_gesture_left_back_sensitivity_level", newValue)

        val updatedValue = screen.getBackGestureSensitivity(context, BACK_GESTURE_INSET_SCALE_LEFT)
        assertThat(updatedValue).isEqualTo(newValue)
    }

    @Test
    fun rightBackSensitivity_get_returnsDefaultValue() {
        assertThat(tester.get<Int>("prf_gesture_right_back_sensitivity_level")).isEqualTo(1)
    }

    @Test
    fun rightBackSensitivty_get_returnsExpectedValue() {
        val expectedValue = 2
        Settings.Secure.putFloat(
            context.contentResolver,
            BACK_GESTURE_INSET_SCALE_RIGHT,
            expectedValue.toFloat(),
        )
        assertThat(tester.get<Int>("prf_gesture_right_back_sensitivity_level")).isEqualTo(expectedValue)
    }

    @Test
    @SuppressLint("VisibleForTests")
    fun rightBackSensitivty_set_updatesValue() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        val newValue = 0
        tester.set("prf_gesture_right_back_sensitivity_level", newValue)

        val updatedValue = screen.getBackGestureSensitivity(context, BACK_GESTURE_INSET_SCALE_RIGHT)
        assertThat(updatedValue).isEqualTo(newValue)
    }

    private fun setAssistTouchGestureEnabled(value: Int) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ASSIST_TOUCH_GESTURE_ENABLED,
            value,
        )
    }
}
