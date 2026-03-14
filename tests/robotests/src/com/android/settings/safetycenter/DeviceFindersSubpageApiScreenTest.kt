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

package com.android.settings.safetycenter.ui

import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.flags.Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceFindersSubpageApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val tester = ApiTester(DeviceFindersSubpageApiScreen())

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun getScreen_bothFlagsEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @EnableFlags(FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun getScreen_catalystFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }
}
