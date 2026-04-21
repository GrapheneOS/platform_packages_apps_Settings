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

package com.android.settings.deviceinfo;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.when;

import android.content.Context;
import android.os.UserManager;

import com.android.settings.R;
import com.android.settings.testutils.shadow.SettingsShadowResources;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {SettingsShadowResources.class})
public class SavedAccessPointsWifiMacAddressPreferenceControllerTest {

    @Mock
    private UserManager mUserManager;

    private Context mContext;
    private SavedAccessPointsWifiMacAddressPreferenceController mController;
    private static final String PREF_KEY = "saved_accesspoints_wifi_mac_address";

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mContext = org.mockito.Mockito.spy(mContext);
        when(mContext.getSystemService(UserManager.class)).thenReturn(mUserManager);

        mController = new SavedAccessPointsWifiMacAddressPreferenceController(mContext, PREF_KEY);
    }

    @Test
    public void getAvailabilityStatus_showWifiMacAddressTrue_isAdminUser_returnAvailable() {
        SettingsShadowResources.overrideResource(R.bool.config_show_wifi_mac_address, true);
        when(mUserManager.isGuestUser()).thenReturn(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_showWifiMacAddressTrue_isGuestUser_returnConditionallyUnavailable() {
        SettingsShadowResources.overrideResource(R.bool.config_show_wifi_mac_address, true);
        when(mUserManager.isGuestUser()).thenReturn(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_showWifiMacAddressFalse_isAdminUser_returnConditionallyUnavailable() {
        SettingsShadowResources.overrideResource(R.bool.config_show_wifi_mac_address, false);
        when(mUserManager.isGuestUser()).thenReturn(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }
}
