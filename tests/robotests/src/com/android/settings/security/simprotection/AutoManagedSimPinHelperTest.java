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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PersistableBundle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;
import android.security.Flags;
import android.telephony.CarrierConfigManager;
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
    @Mock protected KeyguardManager mKeyguardManager;
    @Mock protected CarrierConfigManager mCarrierConfigManager;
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
        when(mContext.getSystemService(KeyguardManager.class)).thenReturn(mKeyguardManager);
        when(mContext.getSystemService(CarrierConfigManager.class))
                .thenReturn(mCarrierConfigManager);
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
    public void isPinAutoManagedForSubscription_invalidSubscription() {
        assertThat(
                        mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    public void isPinAutoManagedForSubscription_stateManuallyManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);
        assertThat(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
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

    @Test
    public void getSlotIndexForSubscriptionId_invalidSubId_returnsInvalidSlotIndex() {
        assertThat(
                        mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID))
                .isEqualTo(SubscriptionManager.INVALID_SIM_SLOT_INDEX);
    }

    @Test
    public void getSlotIndexForSubscriptionId_validSubId_returnsCorrectSlotIndex() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        // Note: getActiveSlots() sorts by isEmbedded (pSIMs first, then eSIMs).
        // mPSimSubscriptionInfo has id=SUBSCRIPTION_ID, simSlotIndex=PSIM_SLOT_INDEX(1),
        // isEmbedded=false.
        // mESimSubscriptionInfo has id=ESIM_SUBSCRIPTION_ID, simSlotIndex=ESIM_SLOT_INDEX(2),
        // isEmbedded=true.
        subscriptionInfoList.add(mPSimSubscriptionInfo);
        subscriptionInfoList.add(mESimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(PSIM_SLOT_INDEX))
                .thenReturn(mPSimSubscriptionInfo);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(ESIM_SLOT_INDEX))
                .thenReturn(mESimSubscriptionInfo);

        // Active slots array ordered: [PSIM_SLOT_INDEX(1), ESIM_SLOT_INDEX(2)].
        // mPSimSubscriptionInfo is at slot index 0 in the active slots array.
        // mESimSubscriptionInfo is at slot index 1 in the active slots array.
        assertThat(mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(SUBSCRIPTION_ID))
                .isEqualTo(0);
        assertThat(mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(ESIM_SUBSCRIPTION_ID))
                .isEqualTo(1);
    }

    @Test
    public void getSlotIndexForSubscriptionId_emptyActiveSlots_returnsInvalidSlotIndex() {
        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(new ArrayList<>());
        when(mSubscriptionManager.getAvailableSubscriptionInfoList()).thenReturn(new ArrayList<>());

        assertThat(mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(SUBSCRIPTION_ID))
                .isEqualTo(SubscriptionManager.INVALID_SIM_SLOT_INDEX);
    }

    @Test
    public void getSlotIndexForSubscriptionId_nullInfo_returnsInvalidSlotIndex() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mPSimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(PSIM_SLOT_INDEX))
                .thenReturn(null);

        assertThat(mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(SUBSCRIPTION_ID))
                .isEqualTo(SubscriptionManager.INVALID_SIM_SLOT_INDEX);
    }

    @Test
    public void getSlotIndexForSubscriptionId_unmatchedSubId_returnsInvalidSlotIndex() {
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(mPSimSubscriptionInfo);

        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(PSIM_SLOT_INDEX))
                .thenReturn(mPSimSubscriptionInfo);

        assertThat(mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(999))
                .isEqualTo(SubscriptionManager.INVALID_SIM_SLOT_INDEX);
    }

    @Test
    public void isAutoPinAllowed_nullBundle_returnsTrue() {
        when(mCarrierConfigManager.getConfigForSubId(SUBSCRIPTION_ID)).thenReturn(null);
        assertThat(mAutoManagedSimPinHelper.isAutoPinAllowed(SUBSCRIPTION_ID)).isTrue();
    }

    @Test
    public void isAutoPinAllowed_hideTrue_returnsFalse() {
        PersistableBundle bundle = new PersistableBundle();
        bundle.putBoolean(CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL, true);
        when(mCarrierConfigManager.getConfigForSubId(SUBSCRIPTION_ID)).thenReturn(bundle);

        assertThat(mAutoManagedSimPinHelper.isAutoPinAllowed(SUBSCRIPTION_ID)).isFalse();
    }

    @Test
    public void isAutoPinAllowed_hideFalse_returnsTrue() {
        PersistableBundle bundle = new PersistableBundle();
        bundle.putBoolean(CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL, false);
        when(mCarrierConfigManager.getConfigForSubId(SUBSCRIPTION_ID)).thenReturn(bundle);

        assertThat(mAutoManagedSimPinHelper.isAutoPinAllowed(SUBSCRIPTION_ID)).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void isAutoPinManagementAvailable_flagDisabled_returnsFalse() {
        setupAutoPinManagementAvailableEnvironment(
                /* secure= */ true, /* isPSim= */ true, /* carrierAllowed= */ true);

        assertThat(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void isAutoPinManagementAvailable_eSim_returnsFalse() {
        setupAutoPinManagementAvailableEnvironment(
                /* secure= */ true, /* isPSim= */ false, /* carrierAllowed= */ true);

        assertThat(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void isAutoPinManagementAvailable_insecureDevice_returnsFalse() {
        setupAutoPinManagementAvailableEnvironment(
                /* secure= */ false, /* isPSim= */ true, /* carrierAllowed= */ true);

        assertThat(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void isAutoPinManagementAvailable_carrierDisallowed_returnsFalse() {
        setupAutoPinManagementAvailableEnvironment(
                /* secure= */ true, /* isPSim= */ true, /* carrierAllowed= */ false);

        assertThat(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(SUBSCRIPTION_ID))
                .isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void isAutoPinManagementAvailable_allConditionsMet_returnsTrue() {
        setupAutoPinManagementAvailableEnvironment(
                /* secure= */ true, /* isPSim= */ true, /* carrierAllowed= */ true);

        assertThat(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(SUBSCRIPTION_ID)).isTrue();
    }

    private void setupAutoPinManagementAvailableEnvironment(
            boolean secure, boolean isPSim, boolean carrierAllowed) {
        when(mKeyguardManager.isDeviceSecure()).thenReturn(secure);

        when(mSubscriptionManager.getActiveSubscriptionInfo(SUBSCRIPTION_ID))
                .thenReturn(isPSim ? mPSimSubscriptionInfo : mESimSubscriptionInfo);

        PersistableBundle bundle = new PersistableBundle();
        bundle.putBoolean(
                CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL, !carrierAllowed);
        when(mCarrierConfigManager.getConfigForSubId(SUBSCRIPTION_ID)).thenReturn(bundle);
    }
}
