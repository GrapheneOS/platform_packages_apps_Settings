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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;
import android.telephony.PinResult;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import com.google.common.util.concurrent.ListenableFuture;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
public class AutoManagedSimPinHelperTest {
    @Rule
    public final CheckFlagsRule checkFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final int SUBSCRIPTION_ID = 3;
    private static final int ESIM_SUBSCRIPTION_ID = 5;

    private static final int PSIM_SLOT_INDEX = 1;
    private static final int ESIM_SLOT_INDEX = 2;

    @Mock protected TelephonyManager mTelephonyManager;
    @Mock protected SubscriptionManager mSubscriptionManager;
    protected Context mContext;

    AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    private SubscriptionInfo mPSimSubscriptionInfo;
    private SubscriptionInfo mESimSubscriptionInfo;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application.getApplicationContext());

        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);
        when(mTelephonyManager.createForSubscriptionId(eq(SUBSCRIPTION_ID)))
                .thenReturn(mTelephonyManager);

        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(mContext);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder();
        builder.setDisplayName("Test");
        builder.setCarrierName("fake carrier name");
        builder.setId(SUBSCRIPTION_ID);
        builder.setSimSlotIndex(PSIM_SLOT_INDEX);
        builder.setEmbedded(false);
        mPSimSubscriptionInfo = builder.build();

        builder.setSimSlotIndex(ESIM_SLOT_INDEX);
        builder.setEmbedded(true);
        builder.setId(ESIM_SUBSCRIPTION_ID);
        mESimSubscriptionInfo = builder.build();
    }

    @Test
    @DisableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isPinAutoManagedForSubscription_flagOff() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED);
        assertThat(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isPinAutoManagedForSubscription_invalidSubscription() {
        assertThat(
                        mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isPinAutoManagedForSubscription_stateManuallyManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);
        assertThat(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isPinAutoManagedForSubscription_stateAutoManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED);
        assertThat(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(SUBSCRIPTION_ID))
                .isTrue();
    }

    @Test
    public void isIccLockEnabled_true() {
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(true);
        assertThat(mAutoManagedSimPinHelper.isIccLockEnabled(SUBSCRIPTION_ID)).isTrue();
    }

    @Test
    public void isIccLockEnabled_false() {
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(false);
        assertThat(mAutoManagedSimPinHelper.isIccLockEnabled(SUBSCRIPTION_ID)).isFalse();
    }

    @Test
    public void isPinValid_pinTooShort() {
        assertThat(AutoManagedSimPinHelper.isPinValid("123")).isFalse();
    }

    @Test
    public void isPinValid_pinTooLong() {
        assertThat(AutoManagedSimPinHelper.isPinValid("123456789")).isFalse();
    }

    @Test
    public void isPinValid_pinValid() {
        assertThat(AutoManagedSimPinHelper.isPinValid("1234")).isTrue();
        assertThat(AutoManagedSimPinHelper.isPinValid("12345")).isTrue();
        assertThat(AutoManagedSimPinHelper.isPinValid("123456")).isTrue();
        assertThat(AutoManagedSimPinHelper.isPinValid("1234567")).isTrue();
        assertThat(AutoManagedSimPinHelper.isPinValid("12345678")).isTrue();
    }

    @Test
    public void getFirstPhysicalSimSlot_noSubscriptions() {
        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(null);
        assertThat(mAutoManagedSimPinHelper.getFirstPhysicalSimSlot())
                .isEqualTo(SubscriptionManager.DEFAULT_SIM_SLOT_INDEX);
    }

    @Test
    public void getFirstPhysicalSimSlot_allESims() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mESimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        assertThat(mAutoManagedSimPinHelper.getFirstPhysicalSimSlot())
                .isEqualTo(SubscriptionManager.DEFAULT_SIM_SLOT_INDEX);
    }

    @Test
    public void getFirstPhysicalSimSlot_validPSim() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mESimSubscriptionInfo);
        subscriptionInfoList.add(mPSimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        assertThat(mAutoManagedSimPinHelper.getFirstPhysicalSimSlot()).isEqualTo(PSIM_SLOT_INDEX);
    }

    @Test
    public void getSubscriptionIdForSlot_negativeIndex_returnsInvalid() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mPSimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);

        assertThat(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(-1))
                .isEqualTo(SubscriptionManager.INVALID_SUBSCRIPTION_ID);
    }

    @Test
    public void getActiveSlots() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mESimSubscriptionInfo);
        subscriptionInfoList.add(mPSimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);

        // Custom sorting logic explicitly prioritizes pSIM (1) before eSIM (2)
        assertThat(mAutoManagedSimPinHelper.getActiveSlots()).isEqualTo(new int[] {1, 2});
    }

    @Test
    public void getActiveSlots_twoPhysicalSims_sortsBySlotIndex() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();

        SubscriptionInfo pSimSlot1 =
                new SubscriptionInfo.Builder().setSimSlotIndex(1).setEmbedded(false).build();
        SubscriptionInfo pSimSlot0 =
                new SubscriptionInfo.Builder().setSimSlotIndex(0).setEmbedded(false).build();

        subscriptionInfoList.add(pSimSlot1);
        subscriptionInfoList.add(pSimSlot0);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);

        assertThat(mAutoManagedSimPinHelper.getActiveSlots()).isEqualTo(new int[] {0, 1});
    }

    @Test
    public void getActiveSlots_twoEmbeddedSims_sortsBySlotIndex() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();

        SubscriptionInfo eSimSlot2 =
                new SubscriptionInfo.Builder().setSimSlotIndex(2).setEmbedded(true).build();
        SubscriptionInfo eSimSlot1 =
                new SubscriptionInfo.Builder().setSimSlotIndex(1).setEmbedded(true).build();

        subscriptionInfoList.add(eSimSlot2);
        subscriptionInfoList.add(eSimSlot1);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);

        assertThat(mAutoManagedSimPinHelper.getActiveSlots()).isEqualTo(new int[] {1, 2});
    }

    @Test
    public void isNumberOfPinEntryAttemptsBelowMinimum_attemptsAboveMinimum_returnsFalse()
            throws Exception {
        PinResult pinResult = new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 3);
        when(mTelephonyManager.supplyIccLockPin("")).thenReturn(pinResult);

        ListenableFuture<Boolean> future =
                mAutoManagedSimPinHelper.isNumberOfPinEntryAttemptsBelowMinimum(SUBSCRIPTION_ID);

        assertThat(future.get()).isFalse();
    }

    @Test
    public void isNumberOfPinEntryAttemptsBelowMinimum_attemptsAtMinimum_returnsTrue()
            throws Exception {
        PinResult pinResult = new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 2);
        when(mTelephonyManager.supplyIccLockPin("")).thenReturn(pinResult);

        ListenableFuture<Boolean> future =
                mAutoManagedSimPinHelper.isNumberOfPinEntryAttemptsBelowMinimum(SUBSCRIPTION_ID);

        assertThat(future.get()).isTrue();
    }

    @Test
    public void isNumberOfPinEntryAttemptsBelowMinimum_attemptsBelowMinimum_returnsTrue()
            throws Exception {
        PinResult pinResult = new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 1);
        when(mTelephonyManager.supplyIccLockPin("")).thenReturn(pinResult);

        ListenableFuture<Boolean> future =
                mAutoManagedSimPinHelper.isNumberOfPinEntryAttemptsBelowMinimum(SUBSCRIPTION_ID);

        assertThat(future.get()).isTrue();
    }

    @Test
    public void isNumberOfPinEntryAttemptsBelowMinimum_telephonyManagerNull_returnsTrue()
            throws Exception {
        when(mTelephonyManager.createForSubscriptionId(SUBSCRIPTION_ID)).thenReturn(null);

        ListenableFuture<Boolean> future =
                mAutoManagedSimPinHelper.isNumberOfPinEntryAttemptsBelowMinimum(SUBSCRIPTION_ID);

        assertThat(future.get()).isTrue();
    }

    @Test
    public void getCarrierPresetSimPin_delegatesToSubscriptionManager() {
        Executor executor = Runnable::run;
        Consumer<String> callback = pin -> {};

        mAutoManagedSimPinHelper.getCarrierPresetSimPin(SUBSCRIPTION_ID, executor, callback);

        verify(mSubscriptionManager).getCarrierPresetSimPin(SUBSCRIPTION_ID, executor, callback);
    }
}
