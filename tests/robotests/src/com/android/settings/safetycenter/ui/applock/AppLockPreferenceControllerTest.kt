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

import android.app.supervision.SupervisionManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settings.testutils.shadow.ShadowUtils
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSupervisionManager

@RunWith(AndroidJUnit4::class)
@Config(
    shadows =
        [
            ShadowUtils::class,
            ShadowDevicePolicyManager::class,
            ShadowSupervisionManager::class,
            ShadowUserManager::class,
            SettingsShadowResources::class,
        ]
)
class AppLockPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var shadowDpm: ShadowDevicePolicyManager
    private lateinit var shadowUm: ShadowUserManager
    private lateinit var shadowSupervision: ShadowSupervisionManager
    private lateinit var controller: AppLockPreferenceController

    @Before
    fun setUp() {
        ShadowUtils.reset()
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enableAppLock,
            true,
        )
        context = ApplicationProvider.getApplicationContext()
        shadowDpm = ShadowDevicePolicyManager.getShadow()
        shadowUm = ShadowUserManager.getShadow()
        shadowSupervision =
            Shadow.extract(context.getSystemService(SupervisionManager::class.java))
                as ShadowSupervisionManager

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
    fun availability_isWatch_returnsUnsupportedOnDevice() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isAutomotive_returnsUnsupportedOnDevice() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_AUTOMOTIVE, true)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isTv_returnsUnsupportedOnDevice() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_resourceConfigEnableAppLockDisabled_returnsUnsupportedOnDevice() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enableAppLock,
            false,
        )

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isProfileUser_returnsDisabledForUser() {
        // Robolectric's ShadowUserManager.isProfile() checks the flags of the current context's
        // user ID (default 0 in tests). To simulate running as a profile user without complex
        // multi-user context switching (createContextAsUser) which is not cleanly supported in
        // robotests, we overwrite User 0 in the shadow map with a UserInfo that has the profile
        // flag.
        shadowUm.addUser(0, "system_user", org.robolectric.shadows.ShadowUserManager.FLAG_PROFILE)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.DISABLED_FOR_USER)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isEnterpriseDevice_returnsDisabledForUser() {
        val admin = ComponentName("com.android.foo", "bar")
        shadowDpm.setDeviceOwner(admin)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.DISABLED_FOR_USER)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isOrganizationOwnedDeviceWithManagedProfile_returnsDisabledForUser() {
        shadowDpm.setOrganizationOwnedDeviceWithManagedProfile(true)

        assertThat(controller.availabilityStatus)
            .isEqualTo(BasePreferenceController.DISABLED_FOR_USER)
        assertThat(AppLockPreferenceController.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun availability_isSupervisedUser_returnsDisabledForUser() {
        shadowSupervision.overrideSupervisionEnabled(true)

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
        // shadowUm is false by default (non-profile)
        shadowSupervision.overrideSupervisionEnabled(false)

        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
        assertThat(AppLockPreferenceController.isAvailable(context)).isTrue()
    }

    companion object {
        private const val PREF_KEY = "app_lock_page"
    }
}
