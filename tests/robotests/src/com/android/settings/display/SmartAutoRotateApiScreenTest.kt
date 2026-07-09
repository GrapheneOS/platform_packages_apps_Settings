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
package com.android.settings.display

import android.Manifest.permission.WRITE_SETTINGS
import android.app.Application
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.view.RotationPolicy
import com.android.settings.R
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q2
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowRotationPolicy
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// LINT.IfChange
@RunWith(AndroidJUnit4::class)
@Config(shadows = [SettingsShadowResources::class, ShadowRotationPolicy::class])
class SmartAutoRotateApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(SmartAutoRotateApiScreen())
    private val shadowApplication = shadowOf(ApplicationProvider.getApplicationContext<Application>())

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SETTINGS)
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
    fun getLaunchIntent_isNotNull() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q3)
    fun get_autoRotate_returnsCorrectValue() {
        RotationPolicy.setRotationLock(ApplicationProvider.getApplicationContext(), false, "test")
        assertThat(tester.get<Boolean>("prf_auto_rotate_enabled")).isTrue()

        RotationPolicy.setRotationLock(ApplicationProvider.getApplicationContext(), true, "test")
        assertThat(tester.get<Boolean>("prf_auto_rotate_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q3)
    fun set_autoRotate_setsCorrectValue() {
        tester.set("prf_auto_rotate_enabled", true)
        assertThat(RotationPolicy.isRotationLocked(ApplicationProvider.getApplicationContext())).isFalse()

        tester.set("prf_auto_rotate_enabled", false)
        assertThat(RotationPolicy.isRotationLocked(ApplicationProvider.getApplicationContext())).isTrue()
    }

}
// LINT.ThenChange(SmartAutoRotatePreferenceFragmentTest.java, SmartAutoRotatePreferenceControllerTest.java, SmartAutoRotateControllerTest.java)
