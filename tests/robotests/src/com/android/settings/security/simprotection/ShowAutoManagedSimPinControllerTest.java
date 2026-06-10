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

package com.android.settings.security.simprotection;

import static android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;
import static com.android.settings.core.BasePreferenceController.DISABLED_DEPENDENT_SETTING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.platform.test.annotations.EnableFlags;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ShowAutoManagedSimPinControllerTest {
    @Mock private TelephonyManager mTelephonyManager;
    @Mock private SubscriptionManager mSubscriptionManager;
    private Context mContext;
    private final int mSubscriptionId = 1234;

    private ShowAutoManagedSimPinController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application.getApplicationContext());

        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder();
        builder.setId(mSubscriptionId);
        builder.setSimSlotIndex(0);
        builder.setEmbedded(false);
        SubscriptionInfo info = builder.build();

        List<SubscriptionInfo> infoList = new ArrayList<>();
        infoList.add(info);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(infoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList()).thenReturn(infoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(anyInt()))
                .thenReturn(info);

        when(mTelephonyManager.createForSubscriptionId(anyInt())).thenReturn(mTelephonyManager);
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(true);

        mController = new ShowAutoManagedSimPinController(mContext, "key");
        mController.init(0, null);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_pinManuallyManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_pinPlatformManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_mainToggleOff_returnsConditionallyUnavailable() {
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(false);
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }
}
