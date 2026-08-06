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

package com.android.settings.datetime

import android.app.admin.PolicyEnforcementInfo
import android.app.settings.SettingsEnums
import android.app.supervision.flags.Flags
import android.app.time.TimeManager
import android.app.time.TimeZoneConfiguration
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.FragmentActivity
import com.android.settings.testutils.DevicePolicyUtils.DPC_ADMIN
import com.android.settings.testutils.DevicePolicyUtils.SUPERVISION_SYSTEM_ADMIN
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils.shadow.ShadowUserManager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTimeManager

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows = [
        ShadowDevicePolicyManager::class,
        ShadowTimeManager::class,
        ShadowUserManager::class,
    ]
)
class TimeNotificationsSettingsTest {

    @get:Rule
    val setFlagsRule = SetFlagsRule()

    private lateinit var mFragment: TimeNotificationsSettings
    private lateinit var mActivity: FragmentActivity

    @Before
    fun setUp() {
        mActivity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        val timeManager = mActivity.getSystemService(TimeManager::class.java)!!
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setGeoDetectionEnabled(true)
                .setNotificationsEnabled(true)
                .setTimeZoneOffsetChangeNotificationsEnabled(true)
                .build()
        )

        val shadowUserManager = ShadowUserManager.getShadow()
        shadowUserManager.setUserRestriction(
            UserHandle.of(UserHandle.myUserId()),
            UserManager.DISALLOW_CONFIG_DATE_TIME,
            true,
        )

        mFragment = TimeNotificationsSettings()
        mActivity.supportFragmentManager
            .beginTransaction()
            .add(mFragment, "test_tag")
            .commitNow()
    }

    @Test
    fun getMetricsCategory_shouldReturnDateTimeNotifications() {
        assertThat(mFragment.getMetricsCategory()).isEqualTo(SettingsEnums.DATE_TIME_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun isUiRestrictedByOnlyAdmin_supervisionOnly_flagEnabled_returnsFalse() {
        ShadowDevicePolicyManager.getShadow()
            .setPolicyEnforcementInfoForUserRestriction(
                UserManager.DISALLOW_CONFIG_DATE_TIME,
                PolicyEnforcementInfo(listOf(SUPERVISION_SYSTEM_ADMIN)),
            )

        assertThat(mFragment.isUiRestrictedByOnlyAdmin()).isFalse()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun isUiRestrictedByOnlyAdmin_supervisionOnly_flagDisabled_returnsTrue() {
        ShadowDevicePolicyManager.getShadow()
            .setPolicyEnforcementInfoForUserRestriction(
                UserManager.DISALLOW_CONFIG_DATE_TIME,
                PolicyEnforcementInfo(listOf(SUPERVISION_SYSTEM_ADMIN)),
            )

        assertThat(mFragment.isUiRestrictedByOnlyAdmin()).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun isUiRestrictedByOnlyAdmin_restrictionEnforcedByDpc_flagEnabled_returnsTrue() {
        ShadowDevicePolicyManager.getShadow()
            .setPolicyEnforcementInfoForUserRestriction(
                UserManager.DISALLOW_CONFIG_DATE_TIME,
                PolicyEnforcementInfo(listOf(DPC_ADMIN)),
            )

        assertThat(mFragment.isUiRestrictedByOnlyAdmin()).isTrue()
    }
}
