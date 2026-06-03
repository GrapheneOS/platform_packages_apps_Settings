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

package com.android.settings.binarytransparency

import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(AndroidJUnit4::class)
class BinaryTransparencyFragmentApiScreenTest {
    private val tester = ApiTester(BinaryTransparencyFragmentApiScreen())
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        ShadowSystemProperties.override("android.transparency.enabled", "true")
    }

    @After
    fun tearDown() {
        ShadowSystemProperties.reset()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q3,
        Flags.FLAG_ENABLE_BINARY_TRANSPARENCY_IN_SAFETY_CENTER,
    )
    fun getScreen_enableBinaryTransparencyInSafetyCenterAndCatalystMigration26q3_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_BINARY_TRANSPARENCY_IN_SAFETY_CENTER)
    fun getScreen_disableBinaryTransparencyInSafetyCenter_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_ENABLE_BINARY_TRANSPARENCY_IN_SAFETY_CENTER,
        Flags.FLAG_CATALYST_MIGRATION_26Q3,
    )
    fun getScreen_enableBinaryTransparencyInSafetyCenterAndCatalystMigration26q3_hardwareUnsupported() {
        ShadowSystemProperties.override("android.transparency.enabled", "false")
        assertThrows(FailedPreconditionException::class.java) { tester.getLaunchIntent() }
    }
}
