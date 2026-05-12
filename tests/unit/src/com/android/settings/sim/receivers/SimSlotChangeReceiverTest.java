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

package com.android.settings.sim.receivers;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.res.Resources;
import android.telephony.TelephonyManager;
import android.telephony.euicc.EuiccManager;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settings.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

@RunWith(AndroidJUnit4.class)
public class SimSlotChangeReceiverTest {

    @Mock private TelephonyManager mTelephonyManager;
    @Mock private EuiccManager mEuiccManager;
    @Mock private Resources mResources;

    private Context mContext;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(ApplicationProvider.getApplicationContext());

        doReturn(mResources).when(mContext).getResources();
        when(mResources.getBoolean(R.bool.config_handle_sim_slot_change)).thenReturn(true);

        mockService(Context.EUICC_SERVICE, EuiccManager.class, mEuiccManager);
        when(mEuiccManager.isEnabled()).thenReturn(true);
        when(mEuiccManager.getOtaStatus()).thenReturn(EuiccManager.EUICC_OTA_SUCCEEDED);

        mockService(Context.TELEPHONY_SERVICE, TelephonyManager.class, mTelephonyManager);
    }

    private <T> void mockService(String serviceName, Class<T> serviceClass, T service) {
        doReturn(serviceName).when(mContext).getSystemServiceName(serviceClass);
        doReturn(service).when(mContext).getSystemService(serviceName);
    }

    @Test
    public void runOnBackgroundThread_radioPowerUnavailable_dropsEvent() {
        when(mTelephonyManager.getRadioPowerState())
                .thenReturn(TelephonyManager.RADIO_POWER_UNAVAILABLE);

        SimSlotChangeReceiver.runOnBackgroundThread(mContext);

        // If it drops the event, it should never query uicc slots info
        verify(mTelephonyManager, never()).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_radioPowerOff_proceedsToSlotCheck() {
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_OFF);
        when(mTelephonyManager.getUiccSlotsInfo()).thenReturn(null);

        SimSlotChangeReceiver.runOnBackgroundThread(mContext);

        verify(mTelephonyManager).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_radioPowerOn_proceedsToSlotCheck() {
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_ON);
        when(mTelephonyManager.getUiccSlotsInfo()).thenReturn(null);

        SimSlotChangeReceiver.runOnBackgroundThread(mContext);

        verify(mTelephonyManager).getUiccSlotsInfo();
    }
}
