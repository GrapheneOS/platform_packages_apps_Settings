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

import static android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.base.Preconditions.checkState;
import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.os.Looper;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;
import android.telephony.PinResult;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.security.simprotection.model.SimPinToggleViewModel;
import com.android.settings.security.simprotection.model.SimPinViewModelEvent;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settings.widget.SettingsMainSwitchPreference;
import com.android.settingslib.PrimarySwitchPreference;
import com.android.settingslib.utils.StringUtil;

import com.google.common.util.concurrent.Futures;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.androidx.fragment.FragmentController;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowAlertDialogCompat.class})
public class SimPinProtectionToggleControllerTest extends BaseSimProtectionControllerTest {
    private static final String PREFERENCE_KEY = "sim_pin_auto_management_toggle";
    private static final String MANUAL_PIN_ONLY_KEY = "sim_pin_manual_management_only_toggle";
    private static final int SLOT_INDEX = 1;
    private static final int SUBSCRIPTION_ID = 3;

    @Rule
    public final CheckFlagsRule checkFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    @Mock private PreferenceScreen mScreen;
    private SwitchPreferenceCompat mSimPinTogglePreference;
    private PrimarySwitchPreference mPrimarySwitchPreference;

    private SimPinProtectionToggleController mController;
    private SimPinProtectionToggleController mControllerForAutoPinManagement;
    private DashboardFragment mParent;

    private SimPinToggleViewModel mViewModel;
    private SimPinToggleViewModel mViewModelForAutoPinManagement;

    @Before
    public void setUp() {
        super.setUp();
        ShadowAlertDialogCompat.reset();

        mParent = new SimPinTestFragment();
        FragmentController.setupFragment(
                mParent, FragmentActivity.class, /* containerViewId= */ 0, /* bundle= */ null);

        mController =
                new SimPinProtectionToggleController(
                        mContext, MANUAL_PIN_ONLY_KEY, mAutoManagedSimPinHelper);
        mControllerForAutoPinManagement =
                new SimPinProtectionToggleController(
                        mContext, PREFERENCE_KEY, mAutoManagedSimPinHelper);
        mSimPinTogglePreference = new SwitchPreferenceCompat(mContext);
        mPrimarySwitchPreference = new PrimarySwitchPreference(mContext);
        when(mScreen.findPreference(MANUAL_PIN_ONLY_KEY)).thenReturn(mSimPinTogglePreference);
        when(mScreen.findPreference(PREFERENCE_KEY)).thenReturn(mPrimarySwitchPreference);

        Application app = (Application) mContext.getApplicationContext();
        mViewModel = new SimPinToggleViewModel(app, mAutoManagedSimPinHelper, mTelephonyManager);
        mViewModelForAutoPinManagement =
                new SimPinToggleViewModel(app, mAutoManagedSimPinHelper, mTelephonyManager);

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(eq(SLOT_INDEX)))
                .thenReturn(SUBSCRIPTION_ID);
        when(mAutoManagedSimPinHelper.getPinAttemptsRemaining(anyInt()))
                .thenReturn(Futures.immediateFuture(3));

        mController.init(SLOT_INDEX, mParent);
        mController.setViewModelForTesting(mViewModel);
        mController.setupObservers(mParent.getViewLifecycleOwner());

        mControllerForAutoPinManagement.init(SLOT_INDEX, mParent);
        mControllerForAutoPinManagement.setViewModelForTesting(mViewModelForAutoPinManagement);
        mControllerForAutoPinManagement.setupObservers(mParent.getViewLifecycleOwner());
    }

    @Test
    public void isChecked_iccLockEnabled_manual() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_iccLockEnabled_platformManaged() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_iccLockDisabled() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void getAvailabilityStatus_invalidSubscription() {
        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(
                        SubscriptionManager.INVALID_SIM_SLOT_INDEX))
                .thenReturn(SubscriptionManager.INVALID_SUBSCRIPTION_ID);
        mController.init(SubscriptionManager.INVALID_SIM_SLOT_INDEX, mParent);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void getAvailabilityStatus_eSim() {
        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder(mSubscriptionInfo);
        builder.setEmbedded(true);

        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt())).thenReturn(builder.build());
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
        assertThat(mControllerForAutoPinManagement.getAvailabilityStatus())
                .isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void getAvailabilityStatus_pSim() {
        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt()))
                .thenReturn(mSubscriptionInfo);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
        assertThat(mControllerForAutoPinManagement.getAvailabilityStatus())
                .isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void getAvailabilityStatus_eSim_autoManagedPinEnabled() {
        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder(mSubscriptionInfo);
        builder.setEmbedded(true);

        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt())).thenReturn(builder.build());
        when(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(anyInt())).thenReturn(false);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
        assertThat(mControllerForAutoPinManagement.getAvailabilityStatus())
                .isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void getAvailabilityStatus_pSim_autoManagedPinEnabled() {
        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt()))
                .thenReturn(mSubscriptionInfo);
        when(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(anyInt())).thenReturn(true);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
        assertThat(mControllerForAutoPinManagement.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getSummary_platformManagedPin() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        assertThat(mController.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_protected_by_platform));
    }

    @Test
    public void getSummary_innerToggleKey_returnsNull() {
        SimPinProtectionToggleController controller =
                new SimPinProtectionToggleController(
                        mContext, "sim_pin_auto_management_toggle_inner", mAutoManagedSimPinHelper);

        assertThat(controller.getSummary()).isNull();
    }

    @Test
    public void getSummary_manuallyManagedPin() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        assertThat(mController.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_manually_managed));
    }

    @Test
    public void getSummary_noPin() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);

        assertThat(mController.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_choose_protection_mode_title));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_manualEnrollment_correctPin() {
        configureControllerForUiTest();

        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(true), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 0)));

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();

        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        mController.updateState(mSimPinTogglePreference);

        assertThat(mSimPinTogglePreference.isChecked()).isTrue();
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_manually_managed));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_manualEnrollment_failure_setsFailureString() {
        configureControllerForUiTest();

        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(true), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(PinResult.PIN_RESULT_TYPE_FAILURE, 0)));

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();

        assertThat(mSimPinTogglePreference.isChecked()).isFalse();
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(mContext.getResources().getString(R.string.sim_pin_enable_failed));

        mController.updateState(mSimPinTogglePreference);
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_choose_protection_mode_title));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_manualEnrollment_incorrectPin() {
        configureControllerForUiTest();

        configureHelperToReturnIncorrectPin(2);

        assertDialogShowsAndHasMessage(
                R.string.provide_current_sim_pin_title, "Wrong PIN. 2 attempts left.");
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_manualEnrollment_incorrectPin_singleAttemptLeft() {
        configureControllerForUiTest();

        configureHelperToReturnIncorrectPin(1);

        assertDialogShowsAndHasMessage(
                R.string.provide_current_sim_pin_title, "Wrong PIN. 1 attempt left.");
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_unenrollFromManualEnrollment_correctPin() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        configureControllerForUiTest(mController, mViewModel, true, false);

        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(false), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(PinResult.PIN_RESULT_TYPE_SUCCESS, 0)));

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();

        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);
        mController.updateState(mSimPinTogglePreference);

        assertThat(mSimPinTogglePreference.isChecked()).isFalse();
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_choose_protection_mode_title));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_unenrollFromManualEnrollment_failure_setsFailureString() {
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        configureControllerForUiTest(mController, mViewModel, true, false);

        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(false), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(PinResult.PIN_RESULT_TYPE_FAILURE, 0)));
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();

        assertThat(mSimPinTogglePreference.isChecked()).isTrue();
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(mContext.getResources().getString(R.string.sim_pin_disable_failed));

        mController.updateState(mSimPinTogglePreference);
        assertThat(mSimPinTogglePreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_manually_managed));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onPinEntered_unenrollFromManualEnrollment_incorrectPin() {
        configureControllerForUiTest(mController, mViewModel, true, false);

        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(false), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(PinResult.PIN_RESULT_TYPE_INCORRECT, 2)));

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();

        assertDialogShowsAndHasMessage(
                R.string.turn_off_manual_sim_pin_title, "Wrong PIN. 2 attempts left.");
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void onPinEntered_autoEnrollment_called() {
        configureControllerForUiTest(
                mControllerForAutoPinManagement,
                mViewModelForAutoPinManagement,
                /* turningOff= */ false,
                /* isAuto= */ true);

        mViewModelForAutoPinManagement.handlePinEntered("1234");

        verify(mTelephonyManager).enrollSimInAutoPinManagement(eq("1234"), any(), any());
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void onPinEntered_autoEnrollment_failure_setsFailureString() {
        configureControllerForUiTest(
                mControllerForAutoPinManagement,
                mViewModelForAutoPinManagement,
                /* turningOff= */ false,
                /* isAuto= */ true);

        ((MutableLiveData<SimPinViewModelEvent<SimPinToggleViewModel.ToggleFlowResult>>)
                        mViewModelForAutoPinManagement.getFlowResult())
                .setValue(
                        new SimPinViewModelEvent<>(
                                new SimPinToggleViewModel.ToggleFlowResult(
                                        SimPinToggleViewModel.ToggleFlow.TURNING_ON_AUTOMATIC,
                                        SimPinToggleViewModel.ResultCode.ERROR)));

        shadowOf(Looper.getMainLooper()).idle();

        assertThat(mPrimarySwitchPreference.getCheckedState()).isFalse();
        assertThat(mPrimarySwitchPreference.getSummary().toString())
                .isEqualTo(mContext.getString(R.string.sim_enrollment_failed));

        mControllerForAutoPinManagement.updateState(mPrimarySwitchPreference);
        assertThat(mPrimarySwitchPreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_choose_protection_mode_title));
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void onBiometricSuccess_autoUnenrollment_failure_setsFailureString() {
        configureControllerForUiTest(
                mControllerForAutoPinManagement,
                mViewModelForAutoPinManagement,
                /* turningOff= */ true,
                /* isAuto= */ true);

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        ((MutableLiveData<SimPinViewModelEvent<SimPinToggleViewModel.ToggleFlowResult>>)
                        mViewModelForAutoPinManagement.getFlowResult())
                .setValue(
                        new SimPinViewModelEvent<>(
                                new SimPinToggleViewModel.ToggleFlowResult(
                                        SimPinToggleViewModel.ToggleFlow.TURNING_OFF_AUTOMATIC,
                                        SimPinToggleViewModel.ResultCode.ERROR)));

        shadowOf(Looper.getMainLooper()).idle();

        assertThat(mPrimarySwitchPreference.getCheckedState()).isTrue();
        assertThat(mPrimarySwitchPreference.getSummary().toString())
                .isEqualTo(mContext.getString(R.string.sim_pin_disable_failed));

        mControllerForAutoPinManagement.updateState(mPrimarySwitchPreference);
        assertThat(mPrimarySwitchPreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_protected_by_platform));
    }

    private void configureHelperToReturnIncorrectPin(int numAttemptsRemaining) {
        when(mAutoManagedSimPinHelper.setIccLockState(eq("1234"), eq(true), anyInt()))
                .thenReturn(
                        Futures.immediateFuture(
                                new PinResult(
                                        PinResult.PIN_RESULT_TYPE_INCORRECT,
                                        numAttemptsRemaining)));

        mViewModel.handlePinEntered("1234");
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void assertDialogShowsAndHasMessage(int titleResId, String message) {
        AlertDialog alertDialog = getLatestAlertDialog();
        assertThat(alertDialog.isShowing()).isTrue();
        ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(alertDialog);
        assertThat(shadowDialog.getMessage().toString()).isEqualTo(message);
        assertThat(shadowDialog.getTitle().toString())
                .isEqualTo(mContext.getResources().getString(titleResId));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void setChecked_enableOnInsecureDevice_nullSubscriptionInfo() {
        mController.displayPreference(mScreen);

        when(mSubscriptionManager.getActiveSubscriptionInfo(eq(SUBSCRIPTION_ID))).thenReturn(null);
        when(mKeyguardManager.isDeviceSecure()).thenReturn(false);

        mController.setChecked(true);
        shadowOf(Looper.getMainLooper()).idle();

        AlertDialog alertDialog = getLatestAlertDialog();
        assertThat(alertDialog.isShowing()).isTrue();
        ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(alertDialog);
        assertThat(shadowDialog.getMessage().toString())
                .isEqualTo(
                        StringUtil.getIcuPluralsString(
                                mContext, 3, R.string.sim_pin_attempts_left));
        assertThat(shadowDialog.getTitle().toString())
                .isEqualTo(
                        mContext.getResources().getString(R.string.provide_current_sim_pin_title));
    }

    @Test
    @DisableFlags(FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void setChecked_enableOnInsecureDevice_eSIM() {
        mController.displayPreference(mScreen);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder(mSubscriptionInfo);
        builder.setEmbedded(true);
        when(mSubscriptionManager.getActiveSubscriptionInfo(eq(SUBSCRIPTION_ID)))
                .thenReturn(builder.build());
        when(mKeyguardManager.isDeviceSecure()).thenReturn(false);

        mController.setChecked(true);
        shadowOf(Looper.getMainLooper()).idle();

        AlertDialog alertDialog = getLatestAlertDialog();
        assertThat(alertDialog.isShowing()).isTrue();
        ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(alertDialog);
        assertThat(shadowDialog.getMessage().toString())
                .isEqualTo(
                        StringUtil.getIcuPluralsString(
                                mContext, 3, R.string.sim_pin_attempts_left));
        assertThat(shadowDialog.getTitle().toString())
                .isEqualTo(
                        mContext.getResources().getString(R.string.provide_current_sim_pin_title));
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void setChecked_enableOnSecureDevice_pSIM_carrierAllowed() {
        mController.displayPreference(mScreen);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder(mSubscriptionInfo);
        builder.setEmbedded(false);
        when(mSubscriptionManager.getActiveSubscriptionInfo(eq(SUBSCRIPTION_ID)))
                .thenReturn(builder.build());
        when(mKeyguardManager.isDeviceSecure()).thenReturn(true);
        when(mAutoManagedSimPinHelper.isAutoPinManagementAvailable(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);

        mController.setChecked(true);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAutoManagedSimPinHelper).getCarrierPresetSimPin(eq(SUBSCRIPTION_ID), any(), any());
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void setChecked_disable_autoManagedPin() {
        mControllerForAutoPinManagement.displayPreference(mScreen);

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);

        mControllerForAutoPinManagement.setChecked(false);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(any());
    }

    @Test
    public void setChecked_disable_manuallyManagedPin() {
        mController.displayPreference(mScreen);

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mController.setChecked(false);
        shadowOf(Looper.getMainLooper()).idle();

        AlertDialog alertDialog = getLatestAlertDialog();
        assertThat(alertDialog.isShowing()).isTrue();
        ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(alertDialog);
        assertThat(shadowDialog.getMessage().toString())
                .isEqualTo(
                        StringUtil.getIcuPluralsString(
                                mContext, 3, R.string.sim_pin_attempts_left));
        assertThat(shadowDialog.getTitle().toString())
                .isEqualTo(
                        mContext.getResources().getString(R.string.turn_off_manual_sim_pin_title));
    }

    @Test
    public void updateState_shouldRefreshSummary() {
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        mControllerForAutoPinManagement.updateState(mPrimarySwitchPreference);

        assertThat(mPrimarySwitchPreference.getSummary().toString())
                .isEqualTo(
                        mContext.getResources()
                                .getString(R.string.sim_protection_mode_manually_managed));
    }

    @Test
    public void updateState_innerToggleKey_setsSummaryNull() {
        SimPinProtectionToggleController controller =
                new SimPinProtectionToggleController(
                        mContext, "sim_pin_auto_management_toggle_inner", mAutoManagedSimPinHelper);
        controller.init(SLOT_INDEX, mParent);
        controller.setViewModelForTesting(mViewModelForAutoPinManagement);
        controller.setupObservers(mParent.getViewLifecycleOwner());

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        PrimarySwitchPreference pref = new PrimarySwitchPreference(mContext);
        controller.updateState(pref);

        assertThat(pref.getSummary()).isNull();
    }

    @Test
    public void updateState_innerToggleKey_settingsMainSwitchPreference_setsSummaryNull() {
        SimPinProtectionToggleController controller =
                new SimPinProtectionToggleController(
                        mContext, "sim_pin_auto_management_toggle_inner", mAutoManagedSimPinHelper);
        controller.init(SLOT_INDEX, mParent);
        controller.setViewModelForTesting(mViewModelForAutoPinManagement);
        controller.setupObservers(mParent.getViewLifecycleOwner());

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(false);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);

        SettingsMainSwitchPreference pref = new SettingsMainSwitchPreference(mContext);
        controller.updateState(pref);

        assertThat(pref.getSummary()).isNull();
    }

    @Test
    public void updateState_whenInvisible_callsDisplayPreference() {
        SimPinTestFragment mockFragment = mock(SimPinTestFragment.class);
        when(mockFragment.getPreferenceScreen()).thenReturn(mScreen);
        mControllerForAutoPinManagement.init(SLOT_INDEX, mockFragment);
        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(true);
        PrimarySwitchPreference pref = mPrimarySwitchPreference;
        pref.setVisible(false);
        checkState(pref.getTitle() == null);

        mControllerForAutoPinManagement.updateState(pref);

        // Verify that displayPreference(mScreen) was executed
        assertThat(pref.getTitle()).isNotNull();
    }

    @Test
    public void displayPreference_settingsMainSwitchPreference_setsTitleAndSummary() {
        SettingsMainSwitchPreference pref = new SettingsMainSwitchPreference(mContext);
        when(mScreen.findPreference("sim_pin_auto_management_toggle_inner")).thenReturn(pref);

        SimPinProtectionToggleController controller =
                new SimPinProtectionToggleController(
                        mContext, "sim_pin_auto_management_toggle_inner", mAutoManagedSimPinHelper);
        controller.init(SLOT_INDEX, mParent);
        controller.displayPreference(mScreen);

        assertThat(pref.getTitle().toString())
                .isEqualTo(mContext.getString(R.string.sim_auto_pin_management_toggle));
        assertThat(pref.getSummary()).isNull();
    }

    @Test
    @EnableFlags({FLAG_ENABLE_AUTO_SIM_PIN_UI})
    public void onCheckedChanged_differentState_triggersSetChecked() {
        mControllerForAutoPinManagement.displayPreference(mScreen);

        when(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(eq(SUBSCRIPTION_ID)))
                .thenReturn(true);
        when(mAutoManagedSimPinHelper.isIccLockEnabled(eq(SUBSCRIPTION_ID))).thenReturn(false);

        mControllerForAutoPinManagement.onCheckedChanged(
                /* buttonView= */ null, /* isChecked= */ false);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAutoManagedSimPinHelper).showAuthenticationPromptForCallback(any());
    }

    private void configureControllerForUiTest() {
        configureControllerForUiTest(mController, mViewModel, false, false);
    }

    private void configureControllerForUiTest(
            SimPinProtectionToggleController controller,
            SimPinToggleViewModel viewModel,
            boolean turningOff,
            boolean isAuto) {
        controller.displayPreference(mScreen);
        if (turningOff) {
            viewModel.startToggleOffFlow(SUBSCRIPTION_ID, isAuto);
        } else {
            viewModel.startToggleOnFlow(SUBSCRIPTION_ID, isAuto);
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    private AlertDialog getLatestAlertDialog() {
        ShadowLooper.idleMainLooper();
        AlertDialog shadowAlertDialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(shadowAlertDialog).isNotNull();
        return shadowAlertDialog;
    }
}
