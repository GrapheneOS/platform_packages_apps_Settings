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

import android.Manifest
import android.app.Application
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DpcAuthority
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.display.ScreenTimeoutApiScreen.Companion.PREFERENCE_KEY
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.MissingPermissionException
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowDevicePolicyManager::class])
class ScreenTimeoutApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)
    private val userManager: UserManager = context.getSystemService(UserManager::class.java)!!
    private val shadowUserManager = shadowOf(userManager)
    private val tester = ApiTester(ScreenTimeoutApiScreen())
    private val userId = UserHandle.myUserId()

    @Before
    fun setUp() {
        FakeFeatureFactory.setupForTest()
        shadowUserManager.setUserRestriction(
            UserHandle.of(userId),
            UserManager.DISALLOW_CONFIG_SCREEN_TIMEOUT,
            false,
        )
        val dpmShadow = ShadowDevicePolicyManager.getShadow()
        dpmShadow.setPolicyEnforcementInfoForPolicy(
            DevicePolicyIdentifiers.MAX_TIME_TO_LOCK_POLICY,
            PolicyEnforcementInfo(emptyList()),
        )
        dpmShadow.setMaximumTimeToLock(UserHandle.myUserId(), Long.MAX_VALUE)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_returnsIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchIntent_whenDisallowConfigScreenTimeout_throwsEnterpriseRestrictionException() {
        shadowUserManager.setUserRestriction(
            UserHandle.of(userId),
            UserManager.DISALLOW_CONFIG_SCREEN_TIMEOUT,
            true,
        )
        assertFailsWith<EnterpriseRestrictionException> { tester.getLaunchIntent() }
    }

    @Test
    fun screenMetadata_matchesExpectedValues() {
        val screen = ScreenTimeoutApiScreen()
        assertThat(screen.key).isEqualTo(ScreenTimeoutApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.DISPLAY)
        assertThat(screen.fragment).isEqualTo(ScreenTimeoutSettings::class)
        assertThat(screen.purpose).isEqualTo(R.string.screen_timeout_purpose)
        assertThat(screen.alreadyPartiallyMigrated).isEqualTo(ScreenTimeoutScreen::class)
    }

    @Test
    fun getPreference_returnsCurrentTimeoutOption() {
        Settings.System.putLong(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60000L)
        assertThat(tester.get<Int>(PREFERENCE_KEY))
            .isEqualTo(ScreenTimeoutOption.MINUTE_1.asApiValue)
    }

    @Test
    fun getPreference_unknownTimeout_returnsFallbackOption() {
        Settings.System.putLong(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 99999L)
        assertThat(tester.get<Int>(PREFERENCE_KEY))
            .isEqualTo(ScreenTimeoutOption.SECONDS_30.asApiValue)
    }

    @Test
    fun setPreference_to5Minutes_updatesSetting() {
        shadowApplication.grantPermissions(Manifest.permission.WRITE_SETTINGS)
        tester.set<Int>(PREFERENCE_KEY, ScreenTimeoutOption.MINUTES_5.asApiValue)
        assertThat(
                Settings.System.getLong(
                    context.contentResolver,
                    Settings.System.SCREEN_OFF_TIMEOUT,
                    0L,
                )
            )
            .isEqualTo(ScreenTimeoutOption.MINUTES_5.asApiValue.toLong())
    }

    @Test
    fun setPreference_noPermission_throwsException() {
        shadowApplication.denyPermissions(Manifest.permission.WRITE_SETTINGS)
        assertFailsWith<MissingPermissionException> {
            tester.set<Int>(PREFERENCE_KEY, ScreenTimeoutOption.MINUTES_5.asApiValue)
        }
    }

    @Test
    fun optionPurposes_matchArrayEntries() {
        val entries = context.resources.getStringArray(R.array.screen_timeout_entries)
        ScreenTimeoutOption.entries.forEachIndexed { index, option ->
            assertThat(option.purpose).isEqualTo(entries[index])
        }
    }

    @Test
    fun getMaxScreenTimeout_noAdminOrConfig_returnsMaxValue() {
        assertThat(ScreenTimeoutApiScreen().getMaxScreenTimeout(context, userId))
            .isEqualTo(Long.MAX_VALUE)
    }

    @Test
    fun getMaxScreenTimeout_withAdminMax_returnsAdminValue() {
        val admin =
            EnforcingAdmin(
                context.packageName,
                DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(userId),
                ComponentName(context, ScreenTimeoutApiScreenTest::class.java),
            )
        val dpmShadow = ShadowDevicePolicyManager.getShadow()
        dpmShadow.setPolicyEnforcementInfoForPolicy(
            DevicePolicyIdentifiers.MAX_TIME_TO_LOCK_POLICY,
            PolicyEnforcementInfo(listOf(admin)),
        )
        dpmShadow.setMaximumTimeToLock(userId, 60000L)
        assertThat(ScreenTimeoutApiScreen().getMaxScreenTimeout(context, userId)).isEqualTo(60000L)
    }

    @Test
    fun setPreference_valueExceedsMax_throwsEnterpriseRestrictionException() {
        shadowApplication.grantPermissions(Manifest.permission.WRITE_SETTINGS)
        val admin =
            EnforcingAdmin(
                context.packageName,
                DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                ComponentName(context, ScreenTimeoutApiScreenTest::class.java),
            )
        val dpmShadow = ShadowDevicePolicyManager.getShadow()
        dpmShadow.setPolicyEnforcementInfoForPolicy(
            DevicePolicyIdentifiers.MAX_TIME_TO_LOCK_POLICY,
            PolicyEnforcementInfo(listOf(admin)),
        )
        dpmShadow.setMaximumTimeToLock(UserHandle.myUserId(), 60000L)

        assertFailsWith<EnterpriseRestrictionException> {
            tester.set<Int>(PREFERENCE_KEY, ScreenTimeoutOption.MINUTES_5.asApiValue)
        }
    }
}
