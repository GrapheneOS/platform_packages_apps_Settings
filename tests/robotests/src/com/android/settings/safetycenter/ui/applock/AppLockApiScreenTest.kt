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

package com.android.settings.safetycenter.ui.applock

import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.security.Flags.FLAG_APP_LOCK_APIS
import android.security.Flags.FLAG_APP_LOCK_CORE
import android.security.applock.AppLockManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q4
import com.android.settings.testutils.shadow.ShadowUtils
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledForUserException
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.HardwareUnsupportedException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUtils::class])
class AppLockApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(AppLockApiScreen())
    private lateinit var mockAppLockManager: AppLockManager

    @Before
    fun setUp() {
        ShadowUtils.reset()
        // TODO(b/507668866): Create a proper ShadowAppLockManager instead of manually
        //  mocking it here.
        mockAppLockManager = mock(AppLockManager::class.java)
        shadowOf(context as Application)
            .setSystemService(Context.APP_LOCK_SERVICE, mockAppLockManager)
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(true)
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(true)
    }

    @After
    fun tearDown() {
        ShadowUtils.reset()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    @EnableFlags(FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getScreen_catalystFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    @DisableFlags(FLAG_APP_LOCK_APIS)
    fun getScreen_apisFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    @DisableFlags(FLAG_APP_LOCK_CORE)
    fun getScreen_coreFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getLaunchIntent_appLockManagerNull_throwsHardwareUnsupportedException() {
        shadowOf(context as Application).setSystemService(Context.APP_LOCK_SERVICE, null)

        assertFailsWith<HardwareUnsupportedException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getLaunchIntent_appLockNotSupportedOnDevice_throwsHardwareUnsupportedException() {
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(false)

        assertFailsWith<HardwareUnsupportedException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getLaunchIntent_appLockNotSupportedForUser_throwsDisabledForUserException() {
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(false)

        assertFailsWith<DisabledForUserException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS, FLAG_APP_LOCK_CORE)
    fun getLaunchIntent_supported_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4)
    @DisableFlags(FLAG_APP_LOCK_APIS)
    fun getLaunchIntent_apisFlagDisabled_throwsFailedPreconditionException() {
        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q4, FLAG_APP_LOCK_APIS)
    @DisableFlags(FLAG_APP_LOCK_CORE)
    fun getLaunchIntent_coreFlagDisabled_throwsFailedPreconditionException() {
        assertFailsWith<FailedPreconditionException> { tester.getLaunchIntent() }
    }
}
