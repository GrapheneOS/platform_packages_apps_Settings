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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.telephony.SubscriptionManager;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStore;
import androidx.lifecycle.viewmodel.CreationExtras;

import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.security.simprotection.model.ChangeSimPinViewModel;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class ChangeSimPinPreferenceControllerTest extends BaseSimProtectionControllerTest {
    private static final int SLOT_INDEX = 1;
    private static final int SUBSCRIPTION_ID = 3;

    @Rule
    public final CheckFlagsRule checkFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    @Mock private DashboardFragment mFragment;

    private ChangeSimPinPreferenceController mController;

    @Before
    public void setUp() {
        super.setUp();

        when(mFragment.getViewModelStore()).thenReturn(new ViewModelStore());
        when(mFragment.getDefaultViewModelProviderFactory())
                .thenReturn(
                        new ViewModelProvider.Factory() {
                            @NonNull
                            @Override
                            @SuppressWarnings("unchecked")
                            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                                return (T)
                                        new ChangeSimPinViewModel(
                                                RuntimeEnvironment.getApplication());
                            }
                        });
        when(mFragment.getDefaultViewModelCreationExtras())
                .thenReturn(CreationExtras.Empty.INSTANCE);

        mController =
                new ChangeSimPinPreferenceController(
                        mContext, "change_sim_pin_key", mAutoManagedSimPinHelper);
    }

    private void configureSlot() {
        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(eq(SLOT_INDEX)))
                .thenReturn(SUBSCRIPTION_ID);
        mController.init(SLOT_INDEX, mFragment);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_simPinTurnedOn() {
        configureSlot();
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_simPinTurnedOff() {
        configureSlot();
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_simPinTurnedOnAndPlatformManaged() {
        configureSlot();
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isAnySimProtectionEnabled(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_slotNotConfigured() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(FLAG_AUTO_SIM_PIN_MANAGEMENT)
    public void getAvailabilityStatus_invalidSubscriptionId() {
        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(eq(SLOT_INDEX)))
                .thenReturn(SubscriptionManager.INVALID_SUBSCRIPTION_ID);
        mController.init(SLOT_INDEX, mFragment);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }
}
