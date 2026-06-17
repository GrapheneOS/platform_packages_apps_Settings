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

package com.android.settings.privatespace

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledForUserException
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class PrivateSpaceAuthenticationApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    private val tester = ApiTester(PrivateSpaceAuthenticationApiScreen())

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_isNotNull() {
        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
        assertThat(intent.component?.className)
            .isEqualTo(PrivateSpaceAuthenticationActivity::class.java.name)
        assertThat(intent.action)
            .isEqualTo("com.android.settings.action.OPEN_PRIVATE_SPACE_SETTINGS")
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_whenComponentDisabledAndEnterpriseRestriction_throwsEnterpriseRestrictionException() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shadowUserManager = shadowOf(context.getSystemService(UserManager::class.java))

        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, PrivateSpaceAuthenticationActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        shadowUserManager.setUserRestriction(
            android.os.Process.myUserHandle(),
            UserManager.DISALLOW_ADD_PRIVATE_PROFILE,
            true,
        )

        assertFailsWith<EnterpriseRestrictionException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_whenComponentDisabledAndNoEnterpriseRestriction_throwsDisabledForUserException() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shadowUserManager = shadowOf(context.getSystemService(UserManager::class.java))

        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, PrivateSpaceAuthenticationActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        shadowUserManager.setUserRestriction(
            android.os.Process.myUserHandle(),
            UserManager.DISALLOW_ADD_PRIVATE_PROFILE,
            false,
        )

        assertFailsWith<DisabledForUserException> { tester.getLaunchIntent() }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_whenComponentEnabled_returnsIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, PrivateSpaceAuthenticationActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
        assertThat(intent.component?.className)
            .isEqualTo(PrivateSpaceAuthenticationActivity::class.java.name)
    }
}
