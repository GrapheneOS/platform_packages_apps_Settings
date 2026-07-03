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
import android.security.applock.AppLockManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController
import com.android.settings.testutils.shadow.ShadowUtils
import com.google.common.truth.Truth.assertThat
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
class AppLockPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var mockAppLockManager: AppLockManager
    private lateinit var controller: AppLockPreferenceController

    @Before
    fun setUp() {
        ShadowUtils.reset()
        context = ApplicationProvider.getApplicationContext()
        // TODO(b/507668866): Create a proper ShadowAppLockManager instead of manually
        //  mocking it here.
        mockAppLockManager = mock(AppLockManager::class.java)
        shadowOf(context as Application)
            .setSystemService(Context.APP_LOCK_SERVICE, mockAppLockManager)
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(true)

        controller = AppLockPreferenceController(context, PREF_KEY)
    }

    @After
    fun tearDown() {
        ShadowUtils.reset()
    }

    @Test
    @DisableFlags(android.security.Flags.FLAG_APP_LOCK_APIS)
    fun availability_apisFlagDisabled_returnsConditionallyUnavailable() {
        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @DisableFlags(android.security.Flags.FLAG_APP_LOCK_CORE)
    fun availability_coreFlagDisabled_returnsConditionallyUnavailable() {
        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_appLockNotSupportedOnDevice_returnsUnsupportedOnDevice() {
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(false)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_appLockManagerNull_returnsUnsupportedOnDevice() {
        shadowOf(context as Application).setSystemService(Context.APP_LOCK_SERVICE, null)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_appLockNotSupportedForUser_returnsDisabledForUser() {
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(false)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.DISABLED_FOR_USER)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_supported_returnsAvailable() {
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(true)

        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isTrue()
    }

    companion object {
        private const val PREF_KEY = "app_lock_page"
    }
}
