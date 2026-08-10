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

package com.android.settings.accounts

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowContentResolver
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowContentResolver::class])
class ManageAccountsApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var apiTester: ApiTester

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        apiTester = ApiTester(ManageAccountsApiScreen(), context)
    }

    @After
    fun tearDown() {
        ShadowContentResolver.reset()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagsEnabled_returnsScreenInfo() {
        val screenInfo = apiTester.getScreen()

        assertThat(screenInfo).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_migrationFlagDisabled_returnsNull() {
        val screenInfo = apiTester.getScreen()

        assertThat(screenInfo).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAutoSyncAccountData_enableAutoSync_returnsTrue() {
        ShadowContentResolver.setMasterSyncAutomatically(0, true)

        val value = apiTester.get<Boolean>(ManageAccountsApiScreen.AUTO_SYNC_KEY)

        assertThat(value).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAutoSyncAccountData_disableAutoSync_returnsFalse() {
        ShadowContentResolver.setMasterSyncAutomatically(0, false)

        val value = apiTester.get<Boolean>(ManageAccountsApiScreen.AUTO_SYNC_KEY)

        assertThat(value).isFalse()
    }
}
