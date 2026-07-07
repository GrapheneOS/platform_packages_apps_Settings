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

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.Display
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.testutils2.FailedPreconditionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class GestureNavigationDemoApiScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(GestureNavigationDemoApiScreen())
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
        registerFakeActivity()
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getIntent_intentNotResolvable_throwsException() {
        // No fake activity registered, so intent won't resolve
        assertFailsWith<DisabledByDeviceConfigurationException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getIntent_invalidDisplay_throwsException() {
        registerFakeActivity()
        val invalidDisplayContext =
            object : ContextWrapper(context) {
                override fun getDisplayId(): Int = Display.INVALID_DISPLAY
            }
        val invalidDisplayTester =
            ApiTester(GestureNavigationDemoApiScreen(), invalidDisplayContext)

        assertFailsWith<FailedPreconditionException> { invalidDisplayTester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getIntent_validActivity() {
        registerFakeActivity()

        val result = tester.getLaunchIntent()

        assertThat(result).isNotNull()
        assertThat(result.action)
            .isEqualTo(GestureNavigationSettingsFragment.ACTION_GESTURE_SANDBOX)
        assertThat(result.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        assertThat(result.getBooleanExtra("use_tutorial_menu", false)).isTrue()
    }

    private fun registerFakeActivity() {
        val packageManager = context.packageManager
        val shadowPackageManager = shadowOf(packageManager)
        val intent = Intent(GestureNavigationSettingsFragment.ACTION_GESTURE_SANDBOX)
        val resolveInfo =
            ResolveInfo().apply {
                activityInfo =
                    ActivityInfo().apply {
                        packageName = "com.fake.launcher"
                        name = "FakeActivity"
                    }
            }
        shadowPackageManager.addResolveInfoForIntent(intent, resolveInfo)
    }
}
