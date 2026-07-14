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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.hardware.biometrics.BiometricPrompt;
import android.platform.test.annotations.EnableFlags;
import android.telephony.SubscriptionInfo;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.androidx.fragment.FragmentController;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowAlertDialogCompat.class})
public class AutomaticSimProtectionModePreferenceControllerTest
        extends BaseSimProtectionControllerTest {
    private static final int SUBSCRIPTION_ID = 3;
    public static final String PREFERENCE_KEY = "sim_protection_mode_automatic_key";

    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    private AutomaticSimProtectionModePreferenceController mController;

    @Mock private PreferenceScreen mScreen;

    private SelectorWithWidgetPreference mPreference;

    @Before
    public void setUp() {
        super.setUp();
        ShadowAlertDialogCompat.reset();

        DashboardFragment parent = new SimPinTestFragment();
        mPreference = new SelectorWithWidgetPreference(mContext);
        when(mScreen.findPreference(PREFERENCE_KEY)).thenReturn(mPreference);
        FragmentController.setupFragment(
                parent, FragmentActivity.class, /* containerViewId= */ 0, /* bundle= */ null);

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(eq(0))).thenReturn(SUBSCRIPTION_ID);
        when(mAutoManagedSimPinHelper.isAutoPinAllowed(SUBSCRIPTION_ID)).thenReturn(true);
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        mController =
                new AutomaticSimProtectionModePreferenceController(
                        mContext, PREFERENCE_KEY, mAutoManagedSimPinHelper);
        mController.init(0, parent);
        mController.obtainViewModel();
        mController.setupObservers(parent);
        mController.displayPreference(mScreen);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_deviceIsSecure() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_mainToggleOff_returnsConditionallyUnavailable() {
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_carrierNotAllowed() {
        when(mAutoManagedSimPinHelper.isAutoPinAllowed(SUBSCRIPTION_ID)).thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_deviceIsNotSecure() {
        when(mKeyguardManager.isDeviceSecure()).thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_eSim() {
        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder(mSubscriptionInfo);
        builder.setEmbedded(true);

        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt())).thenReturn(builder.build());
        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isModeCurrentlyActive_platformManaged() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        assertThat(mController.isModeCurrentlyActive()).isTrue();
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void isModeCurrentlyActive_manuallyManaged() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        assertThat(mController.isModeCurrentlyActive()).isFalse();
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void onRadioButtonClicked_modeAlreadyActive_doesNothing() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        mController.onRadioButtonClicked(null);
        verify(mAutoManagedSimPinHelper, never()).showAuthenticationPromptForCallback(any());
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void onRadioButtonClicked_modeIsNotYetActive_showsBiometricPrompt() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        mController.onRadioButtonClicked(null);
        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(any());
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void onRadioButtonClicked_modeIsNotYetActive_authSucceds_showsPinEntry() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        mController.onRadioButtonClicked(null);
        ArgumentCaptor<BiometricPrompt.AuthenticationCallback> captor =
                ArgumentCaptor.forClass(BiometricPrompt.AuthenticationCallback.class);
        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(captor.capture());

        BiometricPrompt.AuthenticationCallback cb = captor.getValue();
        cb.onAuthenticationSucceeded(new BiometricPrompt.AuthenticationResult(null, 0));

        AlertDialog alertDialog = getLatestAlertDialog();
        assertThat(alertDialog.isShowing()).isTrue();
        ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(alertDialog);
        assertThat(shadowDialog.getMessage().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.enter_sim_pin_to_continue_message));
        assertThat(shadowDialog.getTitle().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.change_to_automatic_unlock_title));
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void onRadioButtonClicked_modeIsNotYetActive_authFails_doesNotShowPinEntry() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);

        mController.onRadioButtonClicked(null);
        ArgumentCaptor<BiometricPrompt.AuthenticationCallback> captor =
                ArgumentCaptor.forClass(BiometricPrompt.AuthenticationCallback.class);
        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(captor.capture());

        BiometricPrompt.AuthenticationCallback cb = captor.getValue();
        cb.onAuthenticationError(0, "error");

        ShadowLooper.idleMainLooper();
        assertThat(ShadowAlertDialogCompat.getLatestAlertDialog()).isNull();
        assertThat(mPreference.isChecked()).isFalse();
    }

    private AlertDialog getLatestAlertDialog() {
        ShadowLooper.idleMainLooper();
        AlertDialog shadowAlertDialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(shadowAlertDialog).isNotNull();
        return shadowAlertDialog;
    }
}
