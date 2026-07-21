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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Application;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.OutcomeReceiver;
import android.platform.test.annotations.EnableFlags;
import android.telephony.PinResult;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceScreen;

import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.security.simprotection.model.SimProtectionModeViewModel;
import com.android.settingslib.widget.SelectorWithWidgetPreference;
import com.google.common.util.concurrent.Futures;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.androidx.fragment.FragmentController;

@RunWith(RobolectricTestRunner.class)
public class ManualSimProtectionModePreferenceControllerTest
        extends BaseSimProtectionControllerTest {
    private static final int SUBSCRIPTION_ID = 3;
    public static final String PREFERENCE_KEY = "sim_protection_mode_manual_key";

    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    @Mock private PreferenceScreen mScreen;

    private ManualSimProtectionModePreferenceController mController;
    private SelectorWithWidgetPreference mPreference;
    private SimPinTestFragment mParent;

    @Before
    public void setUp() {
        super.setUp();

        mParent = new SimPinTestFragment();
        mPreference = new SelectorWithWidgetPreference(mContext);
        when(mScreen.findPreference(PREFERENCE_KEY)).thenReturn(mPreference);

        Application app = (Application) mContext.getApplicationContext();
        SimProtectionModeViewModel viewModel = new SimProtectionModeViewModel(
                app, mAutoManagedSimPinHelper, mTelephonyManager);

        mParent.setViewModelProviderFactory(new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) viewModel;
            }
        });

        FragmentController.setupFragment(
                mParent, FragmentActivity.class, /* containerViewId= */ 0, /* bundle= */ null);

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(eq(0))).thenReturn(SUBSCRIPTION_ID);
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        mController =
                new ManualSimProtectionModePreferenceController(
                        mContext, PREFERENCE_KEY, mAutoManagedSimPinHelper);
        mController.init(0, mParent);
        mController.obtainViewModel();
        mController.setupObservers(mParent);
        mController.displayPreference(mScreen);
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void getAvailabilityStatus_deviceIsSecure() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void getAvailabilityStatus_mainToggleOff_returnsConditionallyUnavailable() {
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void getAvailabilityStatus_deviceIsNotSecure() {
        when(mKeyguardManager.isDeviceSecure()).thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void isModeCurrentlyActive_platformManaged() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        assertThat(mController.isModeCurrentlyActive()).isFalse();
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void isModeCurrentlyActive_manuallyManaged() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        assertThat(mController.isModeCurrentlyActive()).isTrue();
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void isModeCurrentlyActive_manuallyManagedAndIccLockOff() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        assertThat(mController.isModeCurrentlyActive()).isFalse();
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void onRadioButtonClicked_modeIsNotYetActive_showsBiometricPrompt() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mController.onRadioButtonClicked(null);

        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(any());
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void onRadioButtonClicked_autoToManual_confirmMatches_unenrolls() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mController.onRadioButtonClicked(null);

        // Capture biometric callback and trigger success
        ArgumentCaptor<BiometricPrompt.AuthenticationCallback> bioCaptor =
                ArgumentCaptor.forClass(BiometricPrompt.AuthenticationCallback.class);
        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(bioCaptor.capture());
        bioCaptor.getValue().onAuthenticationSucceeded(null);

        // Enter new PIN
        Bundle newPinBundle = new Bundle();
        newPinBundle.putString(EnterSimPinDialogFragment.BUNDLE_KEY_PIN, "1234");
        mParent.getChildFragmentManager().setFragmentResult(
                mController.mRequestKey, newPinBundle);

        // Confirm new PIN (match)
        Bundle confirmPinBundle = new Bundle();
        confirmPinBundle.putString(EnterSimPinDialogFragment.BUNDLE_KEY_PIN, "1234");
        mParent.getChildFragmentManager().setFragmentResult(
                mController.mRequestKey, confirmPinBundle);

        // Verify unenrollment from auto SIM PIN management with the new PIN is called
        ArgumentCaptor<OutcomeReceiver<Void, TelephonyManager.SimAutoPinManagementException>>
                unenrollCaptor = ArgumentCaptor.forClass(OutcomeReceiver.class);
        verify(mTelephonyManager).unenrollSimFromAutoPinManagement(
                eq("1234"), any(), unenrollCaptor.capture());

        // Capture unenroll success and mock setIccLockState callback value
        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(true), eq(SUBSCRIPTION_ID)))
                .thenReturn(Futures.immediateFuture(
                        new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 3)));

        // Call the success onResult
        unenrollCaptor.getValue().onResult(null);

        // Verify ICC lock state set to true (enabled)
        verify(mAutoManagedSimPinHelper).setIccLockState(eq("1234"), eq(true), eq(SUBSCRIPTION_ID));
    }

    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    @Test
    public void onRadioButtonClicked_autoToManual_confirmMismatch_triggersMismatchDialog() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mController.onRadioButtonClicked(null);

        // Capture biometric callback and trigger success
        ArgumentCaptor<BiometricPrompt.AuthenticationCallback> bioCaptor =
                ArgumentCaptor.forClass(BiometricPrompt.AuthenticationCallback.class);
        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(bioCaptor.capture());
        bioCaptor.getValue().onAuthenticationSucceeded(null);

        // Enter new PIN
        Bundle newPinBundle = new Bundle();
        newPinBundle.putString(EnterSimPinDialogFragment.BUNDLE_KEY_PIN, "1234");
        mParent.getChildFragmentManager().setFragmentResult(
                mController.mRequestKey, newPinBundle);

        // Confirm new PIN (mismatch)
        Bundle confirmPinBundle = new Bundle();
        confirmPinBundle.putString(EnterSimPinDialogFragment.BUNDLE_KEY_PIN, "5678");
        mParent.getChildFragmentManager().setFragmentResult(
                mController.mRequestKey, confirmPinBundle);

        // Verify that unenrollSimFromAutoPinManagement is NOT called
        verify(mTelephonyManager, never()).unenrollSimFromAutoPinManagement(
                any(), any(), any());
    }
}
