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

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;
import static com.android.settings.core.BasePreferenceController.DISABLED_DEPENDENT_SETTING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.fragment.app.Fragment;

import com.android.settings.security.simprotection.model.ShowAutoManagedSimPinViewModel;

import com.google.common.util.concurrent.Futures;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ShowAutoManagedSimPinControllerTest {
    @Mock private TelephonyManager mTelephonyManager;
    @Mock private SubscriptionManager mSubscriptionManager;
    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    @Mock private ShowAutoManagedSimPinViewModel mViewModel;
    private Context mContext;
    private final int mSubscriptionId = 1234;

    private ShowAutoManagedSimPinController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application.getApplicationContext());

        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);
        when(mContext.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE))
                .thenReturn(mSubscriptionManager);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder();
        builder.setId(mSubscriptionId);
        builder.setSimSlotIndex(0);
        builder.setEmbedded(false);
        SubscriptionInfo info = builder.build();

        List<SubscriptionInfo> infoList = new ArrayList<>();
        infoList.add(info);

        when(mSubscriptionManager.createForAllUserProfiles()).thenReturn(mSubscriptionManager);
        when(mSubscriptionManager.setDisplayName(any(), anyInt(), anyInt())).thenReturn(0);
        when(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(infoList);
        when(mSubscriptionManager.getAvailableSubscriptionInfoList()).thenReturn(infoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(anyInt()))
                .thenReturn(info);

        when(mTelephonyManager.createForSubscriptionId(anyInt())).thenReturn(mTelephonyManager);
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(true);

        mController = new ShowAutoManagedSimPinController(mContext, "key");
        mController.init(0, null);

        ReflectionHelpers.setField(mController, "mViewModel", mViewModel);
    }

    @Test
    public void getAvailabilityStatus_pinManuallyManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    public void getAvailabilityStatus_pinPlatformManaged() {
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_mainToggleOff_returnsConditionallyUnavailable() {
        when(mTelephonyManager.isIccLockEnabled()).thenReturn(false);
        when(mTelephonyManager.getSimAutoPinManagementEnrollmentStatus())
                .thenReturn(TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void showPinDialog_validSubId_triggersAuthenticationPromptAndSetsCorrectSubId() {
        ReflectionHelpers.setField(
                mController, "mAutoManagedSimPinHelper", mAutoManagedSimPinHelper);
        when(mAutoManagedSimPinHelper.getPinAttemptsRemaining(anyInt()))
                .thenReturn(Futures.immediateFuture(3));
        int newSubId = 5678;
        ArgumentCaptor<BiometricPrompt.AuthenticationCallback> callbackCaptor =
                ArgumentCaptor.forClass(BiometricPrompt.AuthenticationCallback.class);

        mController.showPinDialog(newSubId);

        verify(mViewModel).startFlow();
        ReflectionHelpers.callInstanceMethod(mController, "showAuthenticationDialog");

        verify(mAutoManagedSimPinHelper)
                .showAuthenticationPromptForCallback(callbackCaptor.capture());
        // Trigger authentication success and verify that the Controller loops back to the ViewModel
        callbackCaptor.getValue().onAuthenticationSucceeded(null);
        verify(mViewModel).handleAuthenticationSuccess(newSubId);
    }

    @Test
    public void showPinDialog_invalidSubId_doesNotTriggerAuthenticationPrompt() {
        ReflectionHelpers.setField(
                mController, "mAutoManagedSimPinHelper", mAutoManagedSimPinHelper);
        int invalidSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;

        mController.showPinDialog(invalidSubId);

        verify(mViewModel).startFlow();
        ReflectionHelpers.callInstanceMethod(mController, "showAuthenticationDialog");

        // Verify that the helper is not called for invalid subscription IDs
        verify(mAutoManagedSimPinHelper, never()).showAuthenticationPromptForCallback(any());
    }

    @Test
    public void getCarrierName_showPinDialogRequested_hasSimNameExtra_returnsSimName() {
        Fragment fragment = new Fragment();
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putCharSequence(TelephonyManager.EXTRA_SIM_NAME, "Custom SIM Name");
        fragment.setArguments(args);

        mController.init(0, fragment);

        String carrierName = ReflectionHelpers.callInstanceMethod(mController, "getCarrierName");
        assertThat(carrierName).isEqualTo("Custom SIM Name");
    }

    @Test
    public void getCarrierName_showRequested_noSimNameExtra_fallsBackToCarrier() {
        ReflectionHelpers.setField(
                mController, "mAutoManagedSimPinHelper", mAutoManagedSimPinHelper);
        Fragment fragment = new Fragment();
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        // Do not add EXTRA_SIM_NAME
        fragment.setArguments(args);

        SubscriptionInfo info = mock(SubscriptionInfo.class);
        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt())).thenReturn(info);
        when(mAutoManagedSimPinHelper.getSubscriptionName(any(), anyInt()))
                .thenReturn("Default Carrier Name");

        mController.init(0, fragment);

        String carrierName = ReflectionHelpers.callInstanceMethod(mController, "getCarrierName");
        assertThat(carrierName).isEqualTo("Default Carrier Name");
    }

    @Test
    public void getCarrierName_showNotRequested_fallsBackToCarrier() {
        ReflectionHelpers.setField(
                mController, "mAutoManagedSimPinHelper", mAutoManagedSimPinHelper);
        Fragment fragment = new Fragment();
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, false);
        args.putCharSequence(TelephonyManager.EXTRA_SIM_NAME, "Custom SIM Name");
        fragment.setArguments(args);

        SubscriptionInfo info = mock(SubscriptionInfo.class);
        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt())).thenReturn(info);
        when(mAutoManagedSimPinHelper.getSubscriptionName(any(), anyInt()))
                .thenReturn("Default Carrier Name");

        mController.init(0, fragment);

        String carrierName = ReflectionHelpers.callInstanceMethod(mController, "getCarrierName");
        assertThat(carrierName).isEqualTo("Default Carrier Name");
    }
}
