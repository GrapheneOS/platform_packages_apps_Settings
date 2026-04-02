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

import android.app.admin.PolicyIdentifier;
import android.platform.test.annotations.EnableFlags
import android.platform.test.annotations.DisableFlags
import android.provider.Settings
import android.timezone.flags.Flags
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.google.common.truth.Truth.assertThat
import android.app.admin.flags.Flags as AdminFlags
import android.os.UserHandle
import android.os.UserManager
import com.google.testing.junit.testparameterinjector.TestParameters
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.Spy
import com.android.settingslib.RestrictedPreference
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestParameterInjector::class)
@EnableFlags(Flags.FLAG_ENABLE_HOME_TIME_ZONE_API)
internal class HomeTimeZonePreferenceControllerTest : PreferenceControllerTest() {

    private lateinit var mController: HomeTimeZonePreferenceController
    private lateinit var mPreference: RestrictedPreference

    @Before
    fun setUp() {
        mPreference = spy(RestrictedPreference(mContext))
        mController = HomeTimeZonePreferenceController(mContext, "test_key")
    }

    @Test
    fun getAvailabilityStatus_shouldBeAvailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    fun getSummary_homeTimeZoneNotSet_shouldReturnDefaultSummary() {
        Settings.Global.putString(mContext.contentResolver, Settings.Global.HOME_TIME_ZONE_ID, null)
        assertThat(mController.getSummary())
            .isEqualTo(mContext.getString(R.string.home_time_zone_summary))
    }

    @Test
    fun getSummary_homeTimeZoneSet_shouldReturnFormattedTimeZone() {
        val timeZoneId = "America/Los_Angeles"
        Settings.Global.putString(
            mContext.contentResolver,
            Settings.Global.HOME_TIME_ZONE_ID,
            timeZoneId,
        )

        // The expected summary is locale-dependent, so we just check that it's not the default.
        assertThat(mController.getSummary())
            .isNotEqualTo(mContext.getString(R.string.home_time_zone_summary))
    }

    @Test
    @TestParameters(
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_DISABLED}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_ENABLED}}"
    )
    @EnableFlags(AdminFlags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    fun updateState_autoTimeZonePolicyForcedValues_shouldDisableSetting(
            autoTimeZonePolicyValue: Int) {
        doReturn(autoTimeZonePolicyValue).whenever(mDpm).getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)
        setupEnforcingAdminForAutoTimeZonePolicy()

        mController.updateState(mPreference)

        assertThat(mPreference.isDisabledByAdmin).isTrue()
    }

    @Test
    @TestParameters(
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_DISABLED}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_ENABLED}}"
    )
    @DisableFlags(AdminFlags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    fun updateState_autoTimeZonePolicyForcedValues_shouldNotDisableSetting_flagDisabled(
            autoTimeZonePolicyValue: Int) {
        doReturn(autoTimeZonePolicyValue).whenever(mDpm).getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)
        setupEnforcingAdminForAutoTimeZonePolicy()

        mController.updateState(mPreference)

        assertThat(mPreference.isDisabledByAdmin).isFalse()
    }

    @Test
    @TestParameters(
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED}}"
    )
    @EnableFlags(AdminFlags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    fun updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionChecked(
            autoTimeZonePolicyValue: Int) {
        doReturn(mPreferenceHelper).whenever(mPreference).getRestrictedPreferenceHelper()
        doReturn(autoTimeZonePolicyValue).whenever(mDpm).getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)
        setupEnforcingAdminForAutoTimeZonePolicy()

        mController.updateState(mPreference)

        verify(mPreferenceHelper).setDisabledByEnforcingAdmin(null)
        verify(mPreferenceHelper).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId())
    }

    @Test
    @TestParameters(
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED}}",
        "{autoTimeZonePolicyValue: ${PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED}}"
    )
    @DisableFlags(AdminFlags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    fun updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionSkipped_flagDisabled(
            autoTimeZonePolicyValue: Int) {
        doReturn(mPreferenceHelper).whenever(mPreference).getRestrictedPreferenceHelper()
        doReturn(autoTimeZonePolicyValue).whenever(mDpm).getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)
        setupEnforcingAdminForAutoTimeZonePolicy()

        mController.updateState(mPreference)

        verify(mPreferenceHelper, never()).setDisabledByEnforcingAdmin(null)
        verify(mPreferenceHelper, never()).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId())
    }
}
