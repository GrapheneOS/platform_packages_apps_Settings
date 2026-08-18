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

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.isNotEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withSubstring;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import static com.google.common.truth.Truth.assertThat;

import android.app.Application;
import android.app.KeyguardManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.telephony.CarrierConfigManager;
import android.telephony.PinResult;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.testing.FragmentScenario;
import androidx.preference.Preference;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.widget.SettingsMainSwitchPreference;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowCarrierConfigManager;
import org.robolectric.shadows.ShadowKeyguardManager;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSubscriptionManager;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowAutoManagedSimPinHelper.class,
            CustomShadowTelephonyManager.class,
            ShadowThreadUtils.class,
        },
        // Configure a taller viewport to prevent preference virtualization/scroll issues in
        // RecyclerView.
        // This ensures all preference views are instantiated and laid out for Espresso assertions.
        qualifiers = "w411dp-h1024dp")
public class ControlAutoSimPinManagementFragmentTest {

    private static final String KEY_MAIN_TOGGLE = "sim_pin_auto_management_toggle_inner";
    private static final String KEY_AUTO_RADIO = "sim_protection_mode_automatic_key";
    private static final String KEY_MANUAL_RADIO = "sim_protection_mode_manual_key";
    private static final String KEY_CHANGE_PIN = "change_manually_managed_sim_pin";
    private static final String KEY_VIEW_PIN = "show_platform_managed_sim_pin_key";

    private static final String UNUSED_PIN = "0000";

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private ShadowSubscriptionManager mShadowSubscriptionManager;
    private ShadowKeyguardManager mShadowKeyguardManager;
    private ShadowCarrierConfigManager mShadowCarrierConfigManager;
    private CustomShadowTelephonyManager mShadowTelephonyManager;
    private Application mApplication;

    @Before
    public void setUp() {
        mApplication = ApplicationProvider.getApplicationContext();

        KeyguardManager keyguardManager = mApplication.getSystemService(KeyguardManager.class);
        mShadowKeyguardManager = Shadow.extract(keyguardManager);
        mShadowKeyguardManager.setIsDeviceSecure(true);

        SubscriptionManager subscriptionManager =
                mApplication.getSystemService(SubscriptionManager.class);
        mShadowSubscriptionManager = Shadow.extract(subscriptionManager);

        CarrierConfigManager carrierConfigManager =
                mApplication.getSystemService(CarrierConfigManager.class);
        mShadowCarrierConfigManager = Shadow.extract(carrierConfigManager);

        TelephonyManager telephonyManager = mApplication.getSystemService(TelephonyManager.class);
        mShadowTelephonyManager = Shadow.extract(telephonyManager);

        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

        PersistableBundle bundle = new PersistableBundle();
        bundle.putBoolean(CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL, false);
        setCarrierConfigForSubIds(bundle);

        FakeFeatureFactory.setupForTest();
    }

    @After
    public void tearDown() {
        ShadowAutoManagedSimPinHelper.reset();
        CustomShadowTelephonyManager.reset();
    }

    // ==========================================
    // Suite 1: Initial States & UI Rendering
    // ==========================================

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_simProtectionOff_showsCorrectPreferences() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggleChecked(fragment, false);

                    // When main toggle is off, other preferences should be hidden
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_pin_protection_mode_manual)).check(doesNotExist());
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_automaticModeOn_showsCorrectPreferences() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggleChecked(fragment, true);

                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isEnabled()));

                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isEnabled()));

                    // View PIN is visible and enabled
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isEnabled()));

                    // Change PIN is visible but disabled
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isNotEnabled()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_manualModeOn_showsCorrectPreferences() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggleChecked(fragment, true);

                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, false);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isEnabled()));

                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isEnabled()));

                    // View PIN is visible but disabled
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isNotEnabled()));

                    // Change PIN is visible and enabled
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isEnabled()));
                });
    }

    // ==========================================
    // Suite 2: "View SIM PIN" Behavior
    // ==========================================

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void viewSimPin_biometricSuccess_showsPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    // Trigger click
                    clickPreference(fragment, KEY_VIEW_PIN);

                    // Simulate biometric success
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Verify dialog is shown with PIN
                    onView(withId(R.id.dialog_title))
                            .inRoot(isDialog())
                            .check(matches(withText("SIM 1 SIM PIN")));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void viewSimPin_dismissPinDialog_doesNotFinishActivity() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_VIEW_PIN);

                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isFalse();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void viewSimPin_biometricFail_doesNotShowPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_VIEW_PIN);

                    // Simulate biometric fail
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationError(
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, "Cancelled");
                    ShadowLooper.idleMainLooper();

                    // Verify dialog is NOT shown
                    Fragment dialog =
                            fragment.getChildFragmentManager().findFragmentByTag("PinShow");
                    assertThat(dialog).isNull();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void viewSimPin_telephonyError_showsFailureDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sGetPinException =
                new TelephonyManager.SimAutoPinManagementException(
                        TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED,
                        TelephonyManager.SIM_PIN_ENROLLMENT_RESULT_FAILED_INVALID_SIM);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_VIEW_PIN);

                    // Simulate biometric success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Verify dialog shows failure message
                    onView(withId(R.id.dialog_title))
                            .inRoot(isDialog())
                            .check(matches(withText("SIM 1 SIM PIN")));
                    onView(withText(R.string.sim_platform_managed_pin_failure))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    // ==========================================
    // Suite 3: "Change SIM PIN" Flow
    // ==========================================

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_successFlow() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    // 1. Enter current PIN
                    onView(withText(R.string.sim_pin_change))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // 2. Enter new PIN
                    onView(withText(R.string.provide_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // 3. Confirm new PIN
                    onView(withText(R.string.confirm_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify success toast
                    assertThat(ShadowToast.getTextOfLatestToast())
                            .isEqualTo(
                                    mApplication.getString(R.string.sim_change_succeeded));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_invalidCurrentPinFormat_showsHint() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    // Enter invalid format (too short)
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("12"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Should display invalid PIN hint and remain on current PIN step
                    onView(withSubstring(
                                    mApplication.getString(R.string.invalid_sim_pin_length_hint)))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_change))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_incorrectCurrentPin_showsAttemptsRemaining() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        // Mock wrong PIN error on change
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    // Enter current -> new -> confirm
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Reverts back to Enter Current PIN, displaying incorrect PIN warning with
                    // attempts remaining
                    onView(withText(R.string.sim_pin_change))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_incorrectCurrentPinNoAttempts_dismissesDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        // Mock wrong PIN error on change, 0 attempts remaining
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 0;

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog should dismiss immediately because SIM is blocked
                    Fragment dialog =
                            fragment.getChildFragmentManager().findFragmentByTag("PinDialog");
                    assertThat(dialog).isNull();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_newPinMismatch_showsMismatchError() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Mismatched confirmation
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("3333"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Remains on Confirm step showing mismatch hint
                    onView(withText(R.string.confirm_new_sim_pin_after_mismatch))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.confirm_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void changeSimPin_cancelDialog_doesNotChangeState() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickPreference(fragment, KEY_CHANGE_PIN);

                    // Cancel dialog
                    onView(withText(com.android.internal.R.string.cancel))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog dismissed, state remains manual mode
                    onView(withId(R.id.current_sim_pin)).check(doesNotExist());
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                });
    }

    // ==========================================
    // Suite 4: Switching Modes (Transitions)
    // ==========================================

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchAutomaticToManual_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickManualRadio(fragment);

                    // Prompt biometric -> Success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Verify prompt for new PIN is shown
                    onView(withText(R.string.provide_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Enter new PIN
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify prompt to confirm new PIN is shown
                    onView(withText(R.string.confirm_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Confirm new PIN (match)
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to manual
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, false);
                    // Assert preferences and radio buttons remain visible
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isNotEnabled()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isEnabled()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchAutomaticToManual_biometricFail_doesNotChangeState() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickManualRadio(fragment);

                    // Prompt biometric -> Fail
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationError(
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED, "Canceled");
                    ShadowLooper.idleMainLooper();

                    // State remains Automatic
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);

                    // Verify no PIN dialog is shown on biometric failure
                    Fragment dialog =
                            fragment.getChildFragmentManager().findFragmentByTag("PinDialog");
                    assertThat(dialog).isNull();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchManualToAutomatic_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    // Prompt current PIN to disable manual lock
                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify enrollment succeeded and displays the generated PIN dialog
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to automatic
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);
                    // Assert preferences and radio buttons remain visible
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_display_platform_managed_pin_title))
                            .check(matches(isEnabled()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                    onView(withText(R.string.sim_pin_change)).check(matches(isNotEnabled()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchManualToAutomatic_withDefaultPin_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    // Dialog for generated PIN should be shown immediately
                    // because default PIN flow enrolled successfully
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to automatic
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchManualToAutomatic_withDefaultPin_failsEnrollment_showsPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        // Mock default PIN failure
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    // Because the default PIN failed to work, we fall back to showing a PIN dialog.
                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("Wrong PIN")).inRoot(isDialog()).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchManualToAutomatic_supplyIccLockPinFails_showsPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        // Mock supplyIccLockPin failure (e.g. modem exception)
        CustomShadowTelephonyManager.sSupplyIccLockPinException =
                new RuntimeException("Modem error");

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    // Because supplyIccLockPin failed, fall back to showing PIN dialog
                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void switchAutomaticToManual_confirmMismatch_showsMismatchError() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickManualRadio(fragment);

                    // Prompt biometric -> Success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Enter new PIN
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Confirm new PIN (mismatch)
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("5678")); // mismatch
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify mismatch error message/dialog is shown
                    onView(withText(R.string.confirm_new_sim_pin_after_mismatch))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // State remains Automatic since PIN was not confirmed
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);

                    // Enter correct PIN to confirm
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // State should now change to Manual since PIN was successfully confirmed
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void switchAutomaticToManual_invalidPinFormat_showsHintAndSucceeds() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    clickManualRadio(fragment);

                    // Prompt biometric -> Success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Enter invalid new PIN (too short, e.g. "12")
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("12"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify invalid format hint is shown
                    onView(withText(R.string.invalid_sim_pin_length_hint))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Enter valid PIN ("1111")
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify prompt to confirm new PIN is shown
                    onView(withText(R.string.confirm_new_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Confirm new PIN (match)
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_confirm))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to manual
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI,
        android.security.Flags.FLAG_SIM_PIN_AUTO_MANAGEMENT_ADDITIONS
    })
    public void switchManualToAutomatic_wrongPin_showsIncorrectPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    // Prompt current PIN to disable manual lock.
                    // Initially mock wrong PIN (attempts remaining = 2).
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_INCORRECT;
                    CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222")); // wrong PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify incorrect PIN warning with attempts remaining is shown
                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Now enter correct PIN
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_SUCCESS;
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111")); // correct PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify generated PIN dialog is shown
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to automatic
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void switchManualToAutomatic_attemptsRemainingErrorMinusOne_showsFallbackPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = -1;

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    // Shows fallback dialog message
                    onView(withSubstring(
                                    mApplication.getString(
                                                    R.string.enter_sim_pin_to_continue_message)))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void switchManualToAutomatic_modemThrowsException_showsFallbackPinDialog() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sSupplyIccLockPinException =
                new RuntimeException("Modem failed");

        launchFragment(
                fragment -> {
                    clickAutomaticRadio(fragment);

                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    // Shows fallback dialog message
                    onView(withSubstring(
                                    mApplication.getString(
                                                    R.string.enter_sim_pin_to_continue_message)))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    // ==========================================
    // Suite 5: Switching Main Toggle State (On / Off)
    // ==========================================

    // --- A. Switching Main Toggle OFF ---

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOffFromAutomatic_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, false);

                    // Prompt biometric -> Success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Verify main toggle is unchecked, and other elements are hidden
                    assertMainToggleChecked(fragment, false);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_pin_protection_mode_manual)).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOffFromAutomatic_biometricFail_doesNotChangeState() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, false);

                    // Prompt biometric -> Fail
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationError(
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED, "Canceled");
                    ShadowLooper.idleMainLooper();

                    // Toggle remains checked
                    assertMainToggleChecked(fragment, true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOffFromManual_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, false);

                    // Prompt current PIN to disable manual lock
                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Toggle turns off, sub-preferences hidden
                    assertMainToggleChecked(fragment, false);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(doesNotExist());
                });
    }

    // --- B. Switching Main Toggle ON (Off -> On) ---

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOn_toAutomaticMode_success() {
        // SIM protection is off
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, true);

                    // Prompt PIN entry
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify generated PIN dialog
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert Main Toggle is checked and switches to automatic mode by default
                    assertMainToggleChecked(fragment, true);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOn_toManualMode_success() {
        // SIM protection is off, but we force manual only (e.g. carrier restrict or eSIM)
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, true);

                    // Prompt PIN entry directly (no biometrics needed for manual-only)
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert Main Toggle is checked and switches to manual mode
                    assertMainToggleChecked(fragment, true);
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI,
        android.security.Flags.FLAG_SIM_PIN_AUTO_MANAGEMENT_ADDITIONS
    })
    public void toggleOn_toAutomaticMode_wrongPin_showsIncorrectPinDialog() {
        // SIM protection is off
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, true);

                    // Prompt PIN entry.
                    // Initially mock wrong PIN during enrollment (attempts remaining = 2).
                    CustomShadowTelephonyManager.sEnrollException =
                            new TelephonyManager.SimAutoPinManagementException(
                                    TelephonyManager.SIM_PIN_ENROLLMENT_RESULT_FAILED_WRONG_PIN, 2);

                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222")); // wrong PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify incorrect PIN warning with attempts remaining is shown
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Now enter correct PIN (clear enrollment exception)
                    CustomShadowTelephonyManager.sEnrollException = null;
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111")); // correct PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify generated PIN dialog
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert Main Toggle is checked and switches to automatic mode by default
                    assertMainToggleChecked(fragment, true);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOn_toManualMode_wrongPin_showsIncorrectPinDialog() {
        // SIM protection is off, but we force manual only (e.g. carrier restrict or eSIM)
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, true);

                    // Prompt PIN entry.
                    // Initially mock wrong PIN (attempts remaining = 2).
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_INCORRECT;
                    CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222")); // wrong PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify incorrect PIN warning with attempts remaining is shown
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Now enter correct PIN
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_SUCCESS;
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111")); // correct PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert Main Toggle is checked and switches to manual mode
                    assertMainToggleChecked(fragment, true);
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleOffFromManual_wrongPin_showsIncorrectPinDialog() {
        // SIM protection is on, Manual Mode
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    setMainToggle(fragment, false);

                    // Prompt PIN entry to disable.
                    // Initially mock wrong PIN (attempts remaining = 2).
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_INCORRECT;
                    CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("2222")); // wrong PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify incorrect PIN warning with attempts remaining is shown
                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Now enter correct PIN
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_SUCCESS;
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111")); // correct PIN
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify main toggle is unchecked, and other elements are hidden
                    assertMainToggleChecked(fragment, false);
                    onView(withText(R.string.sim_pin_protection_mode_automatic))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_pin_protection_mode_manual)).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void simStateChange_monitoredSlot_finishesActivity() {
        Bundle args = new Bundle();
        args.putInt("slot_index", 1);
        setupActiveSimCards(/* count= */ 2, /* isEmbedded= */ false);

        launchFragment(
                args,
                fragment -> {
                    // Change active SIMs to 1 (removes slot 1, changing its subId to INVALID)
                    setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isTrue();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void simStateChange_otherSlot_doesNotFinishActivity() {
        Bundle args = new Bundle();
        args.putInt("slot_index", 0);
        setupActiveSimCards(/* count= */ 2, /* isEmbedded= */ false);

        launchFragment(
                args,
                fragment -> {
                    // Change active SIMs to 1 (removes slot 1, slot 0 remains subId 1)
                    setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isFalse();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void onCreate_showPinDialogExtraTrue_invalidSubId_doesNotFinishActivity() {
        setupActiveSimCards(/* count= */ 0, /* isEmbedded= */ false);

        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(android.provider.Settings.EXTRA_SUB_ID, 1);

        launchFragment(
                args,
                fragment -> {
                    assertThat(fragment.getActivity().isFinishing()).isFalse();
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void enableAutomatic_fromDisabledState_success() {
        // Initial state: SIM protection is off, and both modes are inactive
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    // Trigger automatic radio click directly on the controller
                    clickAutomaticRadio(fragment);

                    // Prompt PIN entry
                    onView(withText(R.string.change_to_automatic_unlock_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Verify generated PIN dialog is shown
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    // Dismiss dialog
                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert radio state changed to automatic
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void enableManual_fromDisabledState_success() {
        // Initial state: SIM protection is off, and both modes are inactive
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    // Trigger manual radio click directly on the controller
                    clickManualRadio(fragment);

                    // Prompt PIN entry (to enable manual protection with the existing PIN)
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));

                    // Mock success for enabling ICC lock
                    CustomShadowTelephonyManager.sIccLockResultCode =
                            PinResult.PIN_RESULT_TYPE_SUCCESS;

                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert Main Toggle is checked and switches to manual mode
                    assertMainToggleChecked(fragment, true);
                    onView(withText(R.string.sim_pin_protection_mode_manual))
                            .check(matches(isDisplayed()));
                    assertRadioButtonChecked(fragment, KEY_MANUAL_RADIO, true);
                    assertRadioButtonChecked(fragment, KEY_AUTO_RADIO, false);
                });
    }

    // ==========================================
    // Helper Methods
    // ==========================================

    private void launchFragment(Consumer<TestFragment> testBlock) {
        launchFragment(null, testBlock);
    }

    private void launchFragment(Bundle args, Consumer<TestFragment> testBlock) {
        FragmentScenario<TestFragment> scenario =
                FragmentScenario.launchInContainer(
                        TestFragment.class, args, R.style.Theme_Settings);

        scenario.onFragment(
                fragment -> {
                    ShadowLooper.idleMainLooper();
                    testBlock.accept(fragment);
                });
    }

    private void setupActiveSimCards(int count, boolean isEmbedded) {
        ShadowAutoManagedSimPinHelper.sActiveSimCount = count;
        List<SubscriptionInfo> subs = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            SubscriptionInfo info =
                    ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
                            .setSimSlotIndex(i)
                            .setId(i + 1)
                            .setIsEmbedded(isEmbedded)
                            .setDisplayName("SIM " + (i + 1))
                            .buildSubscriptionInfo();
            subs.add(info);
        }

        mShadowSubscriptionManager.setActiveSubscriptionInfoList(subs);
        mShadowSubscriptionManager.setAvailableSubscriptionInfoList(subs);
        mShadowSubscriptionManager.setAllSubscriptionInfoList(subs);
    }

    private void setCarrierConfigForSubIds(PersistableBundle bundle) {
        for (int i = 0; i <= 10; i++) {
            mShadowCarrierConfigManager.setConfigForSubId(i, bundle);
        }
    }

    private void forceManualOnlyFlow() {
        PersistableBundle bundle = new PersistableBundle();
        bundle.putBoolean(CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL, true);
        setCarrierConfigForSubIds(bundle);

        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
    }

    private void assertRadioButtonChecked(TestFragment fragment, String key, boolean checked) {
        SelectorWithWidgetPreference pref = fragment.findPreference(key);
        assertThat(pref).isNotNull();
        assertThat(pref.isChecked()).isEqualTo(checked);
    }

    private void assertMainToggleChecked(TestFragment fragment, boolean expected) {
        SettingsMainSwitchPreference mainToggle = fragment.findPreference(KEY_MAIN_TOGGLE);
        assertThat(mainToggle).isNotNull();
        assertThat(mainToggle.isChecked()).isEqualTo(expected);
    }

    private void setMainToggle(TestFragment fragment, boolean newState) {
        fragment.use(SimPinProtectionToggleController.class).setChecked(newState);
        ShadowLooper.idleMainLooper();
    }

    private void clickManualRadio(TestFragment fragment) {
        ManualSimProtectionModePreferenceController controller =
                fragment.use(ManualSimProtectionModePreferenceController.class);
        SelectorWithWidgetPreference pref = fragment.findPreference(KEY_MANUAL_RADIO);
        controller.onRadioButtonClicked(pref);
        ShadowLooper.idleMainLooper();
    }

    private void clickAutomaticRadio(TestFragment fragment) {
        AutomaticSimProtectionModePreferenceController controller =
                fragment.use(AutomaticSimProtectionModePreferenceController.class);
        SelectorWithWidgetPreference pref = fragment.findPreference(KEY_AUTO_RADIO);
        controller.onRadioButtonClicked(pref);
        ShadowLooper.idleMainLooper();
    }

    private void clickPreference(TestFragment fragment, String key) {
        Preference pref = fragment.findPreference(key);
        if (key.equals(KEY_VIEW_PIN)) {
            fragment.use(ShowAutoManagedSimPinController.class).onPreferenceClick(pref);
        } else if (key.equals(KEY_CHANGE_PIN)) {
            fragment.use(ChangeSimPinPreferenceController.class).onPreferenceClick(pref);
        }
        ShadowLooper.idleMainLooper();
    }

    // ==========================================
    // Suite: Notification Launch Flow
    // ==========================================

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void launchFromNotification_secondSim_initializesForSlotOneAndShowsBiometricPrompt() {
        setupActiveSimCards(/* count= */ 2, /* isEmbedded= */ false);

        // Initial state: platform managed
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(
                android.provider.Settings.EXTRA_SUB_ID,
                2); // subId corresponds to SIM 2 (slot index 1)

        launchFragment(
                args,
                fragment -> {
                    // Verify mSlotIndex was correctly resolved to 1 by checking the populated
                    // category title
                    onView(withText("SIM 2")).check(matches(isDisplayed()));

                    // Simulate biometric success that fires due to EXTRA_SHOW_PIN_DIALOG
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void launchFromNotification_dismissPinDialog_finishesActivity() {
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(android.provider.Settings.EXTRA_SUB_ID, 1);

        launchFragment(
                args,
                fragment -> {
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));

                    onView(withId(R.id.ok_button)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isTrue();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void launchFromNotification_invalidSubIdExtra_finishesActivity() {
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(
                android.provider.Settings.EXTRA_SUB_ID,
                SubscriptionManager.INVALID_SUBSCRIPTION_ID);

        launchFragment(
                args,
                fragment -> {
                    assertThat(fragment.getActivity().isFinishing()).isTrue();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void launchFromNotification_configurationChange_doesNotFinishActivity() {
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(android.provider.Settings.EXTRA_SUB_ID, 1);

        FragmentScenario<TestFragment> scenario =
                FragmentScenario.launchInContainer(
                        TestFragment.class, args, R.style.Theme_Settings);

        scenario.onFragment(
                fragment -> {
                    ShadowLooper.idleMainLooper();
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));
                });

        scenario.recreate();

        scenario.onFragment(
                fragment -> {
                    ShadowLooper.idleMainLooper();
                    assertThat(fragment.getActivity().isFinishing()).isFalse();
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void launchFromNotification_biometricCancel_finishesActivity() {
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false);

        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(android.provider.Settings.EXTRA_SUB_ID, 1);

        launchFragment(
                args,
                fragment -> {
                    assertThat(ShadowAutoManagedSimPinHelper.sAuthCallback).isNotNull();
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationError(
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, "Canceled");
                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isTrue();
                });
    }

    // ==========================================
    // Inner Test Classes
    // ==========================================

    public static class TestFragment extends ControlAutoSimPinManagementFragment {
        @Override
        public <T extends AbstractPreferenceController> T use(Class<T> clazz) {
            return super.use(clazz);
        }

        @Override
        public <T extends Preference> T findPreference(CharSequence key) {
            return super.findPreference(key);
        }
    }
}
