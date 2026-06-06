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

package com.android.settings.accessibility

import android.app.Application
import android.content.Context
import android.content.Intent
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Tests for [AccessibilityEditShortcutsActivity]. */
@RunWith(RobolectricTestRunner::class)
class AccessibilityEditShortcutsActivityTest {

    @get:Rule val setFlagsRule: SetFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        AccessibilityRepositoryProvider.resetInstanceForTesting()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SETUPLIB_IN_A11Y_SETUP_PAGE)
    fun onCreate_setupIncomplete_redirectsToSuw() {
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 0)
        val intent =
            Intent(Settings.ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS).apply {
                setClass(context, AccessibilityEditShortcutsActivity::class.java)
            }

        ActivityScenario.launch<AccessibilityEditShortcutsActivity>(intent).use { scenario ->
            val shadowApplication =
                shadowOf(ApplicationProvider.getApplicationContext<Context>() as Application)
            val nextStartedActivity = shadowApplication.nextStartedActivity

            assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
            assertThat(nextStartedActivity).isNotNull()
            assertThat(nextStartedActivity.action)
                .isEqualTo(Settings.ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS)
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SETUPLIB_IN_A11Y_SETUP_PAGE)
    fun onCreate_flagOff_noRedirection() {
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 0)
        val intent =
            Intent(Settings.ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS).apply {
                setClass(context, AccessibilityEditShortcutsActivity::class.java)
            }

        ActivityScenario.launch<AccessibilityEditShortcutsActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val nextStartedActivity = shadowActivity.nextStartedActivity

                assertThat(activity.isFinishing).isFalse()
                assertThat(nextStartedActivity).isNull()
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SETUPLIB_IN_A11Y_SETUP_PAGE)
    fun onCreate_setupComplete_noRedirection() {
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 1)
        val intent =
            Intent(Settings.ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS).apply {
                setClass(context, AccessibilityEditShortcutsActivity::class.java)
            }

        ActivityScenario.launch<AccessibilityEditShortcutsActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val shadowActivity = shadowOf(activity)
                val nextStartedActivity = shadowActivity.nextStartedActivity

                assertThat(activity.isFinishing).isFalse()
                assertThat(nextStartedActivity).isNull()
            }
        }
    }
}
