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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.res.Resources;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.telephony.euicc.EuiccManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;


import com.android.settings.network.SatelliteRepository;

import com.google.common.util.concurrent.ListenableFuture;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

@RunWith(AndroidJUnit4.class)
public class SimSlotChangeReceiverTest {

    @Mock private EuiccManager mEuiccManager;
    @Mock private Resources mResources;
    @Mock private TelephonyManager mTelephonyManager;
    @Mock private SubscriptionManager mSubscriptionManager;

    private Context mContext;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = createMockContext(
                mTelephonyManager, mEuiccManager, mSubscriptionManager, mResources);

        when(mResources.getBoolean(anyInt())).thenReturn(true);
        when(mEuiccManager.isEnabled()).thenReturn(true);
        when(mEuiccManager.getOtaStatus()).thenReturn(EuiccManager.EUICC_OTA_SUCCEEDED);
        SatelliteRepository.Companion.setIsSessionStartedForTesting(false);
    }


    private Context createMockContext(
            TelephonyManager telephonyManager,
            EuiccManager euiccManager,
            SubscriptionManager subscriptionManager,
            Resources resources) {
        Context mockBase = mock(Context.class);
        when(mockBase.getResources()).thenReturn(resources);

        when(mockBase.getSystemServiceName(TelephonyManager.class))
                .thenReturn(Context.TELEPHONY_SERVICE);
        when(mockBase.getSystemService(Context.TELEPHONY_SERVICE)).thenReturn(telephonyManager);
        when(mockBase.getSystemService(TelephonyManager.class)).thenReturn(telephonyManager);

        when(mockBase.getSystemServiceName(SubscriptionManager.class))
                .thenReturn(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
        when(mockBase.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE))
                .thenReturn(subscriptionManager);
        when(mockBase.getSystemService(SubscriptionManager.class)).thenReturn(subscriptionManager);

        when(mockBase.getSystemServiceName(EuiccManager.class))
                .thenReturn(Context.EUICC_SERVICE);
        when(mockBase.getSystemService(Context.EUICC_SERVICE)).thenReturn(euiccManager);
        when(mockBase.getSystemService(EuiccManager.class)).thenReturn(euiccManager);

        ContextWrapper wrapper = new ContextWrapper(mockBase);
        when(mockBase.getApplicationContext()).thenReturn(wrapper);
        return wrapper;
    }

    @Test
    public void onReceive_invalidAction_ignoresEvent() {
        Intent intent = new Intent("invalid.action");
        SimSlotChangeReceiver receiver = new SimSlotChangeReceiver();
        receiver.onReceive(mContext, intent);
    }

    @Test
    public void onReceive_validAction_schedulesJob() {
        Intent intent = new Intent(TelephonyManager.ACTION_SIM_SLOT_STATUS_CHANGED);
        SimSlotChangeReceiver receiver = new SimSlotChangeReceiver();

        android.app.job.JobScheduler mockJobScheduler = mock(android.app.job.JobScheduler.class);
        Context mockBase = ((ContextWrapper) mContext).getBaseContext();
        when(mockBase.getSystemServiceName(android.app.job.JobScheduler.class))
                .thenReturn(Context.JOB_SCHEDULER_SERVICE);
        when(mockBase.getSystemService(Context.JOB_SCHEDULER_SERVICE)).thenReturn(mockJobScheduler);
        when(mockBase.getSystemService(android.app.job.JobScheduler.class))
                .thenReturn(mockJobScheduler);

        receiver.onReceive(mContext, intent);

        verify(mockJobScheduler).schedule(any());
    }

    @Test
    public void runOnBackgroundThread_radioPowerUnavailable_dropsEvent() throws Exception {
        when(mTelephonyManager.getRadioPowerState())
                .thenReturn(TelephonyManager.RADIO_POWER_UNAVAILABLE);

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);

        // If it drops the event, it should never query uicc slots info
        verify(mTelephonyManager, never()).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_radioPowerOff_proceedsToSlotCheck() throws Exception {
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_OFF);
        when(mTelephonyManager.getUiccSlotsInfo()).thenReturn(null);

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);

        verify(mTelephonyManager).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_radioPowerOn_proceedsToSlotCheck() throws Exception {
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_ON);
        when(mTelephonyManager.getUiccSlotsInfo()).thenReturn(null);

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);

        verify(mTelephonyManager).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_nullTelephonyManager_dropsEvent() throws Exception {
        Context nullTelContext = createMockContext(
                null, mEuiccManager, mSubscriptionManager, mResources);

        // This should execute cleanly and return early without throwing NullPointerException
        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(nullTelContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    public void runOnBackgroundThread_satelliteSessionStarted_dropsEvent() throws Exception {
        SatelliteRepository.Companion.setIsSessionStartedForTesting(true);
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_ON);
        setupValidSlotInfos();

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);

        verify(mTelephonyManager, times(1)).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_satelliteSessionFalse_proceedsToHandler() throws Exception {
        SatelliteRepository.Companion.setIsSessionStartedForTesting(false);
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_ON);
        setupValidSlotInfos();

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);

        verify(mTelephonyManager, times(2)).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_configOff_dropsEvent() throws Exception {
        when(mResources.getBoolean(anyInt())).thenReturn(false);
        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        verify(mTelephonyManager, never()).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_euiccDisabled_dropsEvent() throws Exception {
        when(mEuiccManager.isEnabled()).thenReturn(false);
        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        verify(mTelephonyManager, never()).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_euiccOtaInProgress_dropsEvent() throws Exception {
        when(mEuiccManager.getOtaStatus()).thenReturn(EuiccManager.EUICC_OTA_IN_PROGRESS);
        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        verify(mTelephonyManager, never()).getUiccSlotsInfo();
    }

    @Test
    public void runOnBackgroundThread_slotInfoError_dropsEvent() throws Exception {
        when(mTelephonyManager.getRadioPowerState()).thenReturn(TelephonyManager.RADIO_POWER_ON);
        android.telephony.UiccSlotInfo slotInfo = mock(android.telephony.UiccSlotInfo.class);
        when(slotInfo.getCardStateInfo())
                .thenReturn(android.telephony.UiccSlotInfo.CARD_STATE_INFO_ERROR);
        when(mTelephonyManager.getUiccSlotsInfo())
                .thenReturn(new android.telephony.UiccSlotInfo[]{slotInfo});

        ListenableFuture<Void> future = SimSlotChangeReceiver.runOnBackgroundThread(mContext);
        future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        verify(mTelephonyManager, times(1)).getUiccSlotsInfo();
    }

    private void setupValidSlotInfos() {
        android.telephony.UiccSlotInfo slotInfo = new android.telephony.UiccSlotInfo(
                true /* isActive */,
                false /* isEuicc */,
                "some_card_id" /* cardId */,
                android.telephony.UiccSlotInfo.CARD_STATE_INFO_PRESENT /* cardStateInfo */,
                0 /* logicalSlotIdx */,
                true /* isExtendedApduSupported */);
        android.telephony.UiccSlotInfo[] slotInfos =
                new android.telephony.UiccSlotInfo[] { slotInfo };
        when(mTelephonyManager.getUiccSlotsInfo()).thenReturn(slotInfos);

        android.telephony.UiccPortInfo portInfo = new android.telephony.UiccPortInfo(
                "some_iccid" /* iccId */,
                0 /* portIndex */,
                0 /* logicalSlotIndex */,
                true /* isActive */);
        java.util.List<android.telephony.UiccPortInfo> portList =
                new java.util.ArrayList<>();
        portList.add(portInfo);

        android.telephony.UiccCardInfo cardInfo = new android.telephony.UiccCardInfo(
                false /* isEuicc */,
                0 /* cardId */,
                null /* eid */,
                0 /* physicalSlotIndex */,
                true /* isRemovable */,
                false /* isMultipleEnabledProfilesSupported */,
                portList);
        java.util.List<android.telephony.UiccCardInfo> cardInfos =
                new java.util.ArrayList<>();
        cardInfos.add(cardInfo);
        when(mTelephonyManager.getUiccCardsInfo()).thenReturn(cardInfos);
    }
}
