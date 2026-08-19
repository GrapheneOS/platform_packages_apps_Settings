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
import static androidx.test.espresso.matcher.ViewMatchers.isNotEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withSubstring;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import static com.google.common.truth.Truth.assertThat;

import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.KeyguardManager;
import android.app.settings.SettingsEnums;
import android.content.Intent;
import android.os.PersistableBundle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.telephony.CarrierConfigManager;
import android.telephony.PinResult;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.fragment.app.testing.FragmentScenario;
import androidx.preference.Preference;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settingslib.core.AbstractPreferenceController;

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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowAutoManagedSimPinHelper.class,
            CustomShadowTelephonyManager.class,
        })
public class ProtectSimPrimaryScreenFragmentTest {

    private static final String KEY_MAIN_TOGGLE = "sim_pin_auto_management_toggle_0";
    private static final String KEY_MANUAL_ONLY_TOGGLE = "sim_pin_manual_management_only_toggle_0";

    private static final String UNUSED_PIN = "0000";

    private static final String SCREEN_LOCK_INTENT_EXTRA =
            "com.android.settings.password.ChooseLockGeneric$ChooseLockGenericFragment";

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

    // --- Tests: Initial State Rendering Batch ---

    @Test
    @DisableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_flagsOff_manualManagementEnabled_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                });
    }

    @Test
    @DisableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_flagsOff_manualManagementDisabled_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                    onView(withText(R.string.sim_pin_change)).check(matches(isNotEnabled()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_manualManagementEnabled_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggle(fragment, /* expectedState= */ true);
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_protection_mode_manually_managed))
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_noScreenLock_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        mShadowKeyguardManager.setIsDeviceSecure(false);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);

                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.sim_protection_screen_lock_missing_summary))
                            .check(matches(isDisplayed()));
                    onView(
                        withText(
                                R.string
                                        .security_settings_fingerprint_enroll_setup_screen_lock))
                            .check(matches(isDisplayed()));

                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_autoManagementEnabled_showsCorrectPreferences() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggle(fragment, /* expectedState= */ true);
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_protection_mode_protected_by_platform))
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_simProtectionDisabled_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertMainToggle(fragment, /* expectedState= */ false);
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(doesNotExist());
                    onView(withText(R.string.sim_choose_protection_mode_title))
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_noScreenLock_eSim_hidesBannerAndShowsManualToggle() {
        mShadowKeyguardManager.setIsDeviceSecure(false);
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ true); // eSIM

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);

                    // Verify banner is not displayed
                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void bannerButton_clicks_launchesScreenLockSetup() {
        mShadowKeyguardManager.setIsDeviceSecure(false);
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ false); // Physical SIM

        launchFragment(
                fragment -> {
                    // Verify banner is displayed
                    onView(withText(R.string.sim_protection_screen_lock_missing_title))
                            .check(matches(isDisplayed()));

                    // Click the "Set up screen lock" button on the banner
                    onView(
                        withText(
                                R.string
                                        .security_settings_fingerprint_enroll_setup_screen_lock))
                            .check(matches(isDisplayed()))
                            .perform(click());

                    // Verify the correct intent was launched via ScreenLockPreferenceDetailsUtils
                    Intent intent = shadowOf(mApplication).getNextStartedActivity();
                    assertThat(intent).isNotNull();
                    assertThat(intent.getStringExtra(":settings:show_fragment"))
                            .isEqualTo(SCREEN_LOCK_INTENT_EXTRA);
                    assertThat(intent.getIntExtra(":settings:source_metrics", -1))
                            .isEqualTo(SettingsEnums.AUTOMATIC_SIM_PIN_MANAGEMENT);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_eSim_showsEsimSpecificToggle() {
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ true);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    onView(withText(R.string.esim_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                });
    }

    @Test
    @DisableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_flagsOff_eSim_showsEsimSpecificToggle() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        setupActiveSimCards(/* count= */ 1, /* isEmbedded= */ true);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    onView(withText(R.string.esim_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                    onView(withText(R.string.sim_pin_change)).check(matches(isNotEnabled()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_twoSimCards_showsBothCategories() {
        setupActiveSimCards(2, false);

        launchFragment(
                fragment -> {
                    onView(withText("SIM 1")).check(matches(isDisplayed()));
                    onView(withText("SIM 2")).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void initialState_carrierRestrictsAutoManagement_showsManualToggleOnly() {
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    onView(withText(R.string.sim_auto_pin_management_toggle))
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                    onView(withText(R.string.sim_pin_change)).check(doesNotExist());
                });
    }

    // --- Tests: Dialog and Toggle Flow Batch ---

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableAutoPin_enrolls_success() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    assertMainToggle(fragment, /* expectedState= */ false);

                    setMainToggle(fragment, /* newState= */ true);

                    // Verify intermediate PIN entry opens
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Submit valid PIN
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText(UNUSED_PIN));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Assert
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));
                    assertMainToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableAutoPin_withDefaultPin_success() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        CustomShadowTelephonyManager.sPlatformManagedPin = "9999";

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    assertMainToggle(fragment, /* expectedState= */ false);

                    setMainToggle(fragment, /* newState= */ true);

                    // Assert generated pin dialog shows immediately (no PIN entry needed)
                    onView(withText(R.string.sim_display_platform_managed_pin))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("9999")).inRoot(isDialog()).check(matches(isDisplayed()));
                    assertMainToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI,
        android.security.Flags.FLAG_SIM_PIN_AUTO_MANAGEMENT_ADDITIONS
    })
    public void toggleState_enableAutoPin_withDefaultPin_failsEnrollment_showsPinDialog() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        // Mock wrong PIN error on enroll
        CustomShadowTelephonyManager.sEnrollException =
                new TelephonyManager.SimAutoPinManagementException(
                        TelephonyManager.SIM_PIN_ENROLLMENT_RESULT_FAILED_WRONG_PIN, 2);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    assertMainToggle(fragment, /* expectedState= */ false);

                    setMainToggle(fragment, /* newState= */ true);

                    // Falls back to PIN dialog
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("Wrong PIN")).inRoot(isDialog()).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void toggleState_enableAutoPin_supplyIccLockPinFails_fallsBackToPinDialog() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);

        ShadowAutoManagedSimPinHelper.sDefaultPin = "1234";
        ShadowAutoManagedSimPinHelper.sIsPinAttemptsBelowMin = false;

        // Mock supplyIccLockPin failure (e.g. modem exception)
        CustomShadowTelephonyManager.sSupplyIccLockPinException =
                new RuntimeException("Modem error");

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    assertMainToggle(fragment, /* expectedState= */ false);

                    setMainToggle(fragment, /* newState= */ true);

                    // Falls back to PIN dialog requesting current SIM PIN
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void toggleState_disableAutoPin_authenticatesAndUnenrolls_success() {
        CustomShadowTelephonyManager.sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ true,
                            /* expectManualOnlyToggle= */ false);
                    assertMainToggle(fragment, /* expectedState= */ true);

                    setMainToggle(fragment, /* newState= */ false);

                    // Simulate Biometric Success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    assertMainToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableManualPin_correctPin_success() {
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);

                    setManualOnlyToggle(fragment, /* newState= */ true);

                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1234"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_disableManualPin_correctPin_success() {
        forceManualOnlyFlow();
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);

                    setManualOnlyToggle(fragment, /* newState= */ false);

                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1234"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_disableManualPin_attemptsRemainingError_showsFallbackPinDialog() {
        forceManualOnlyFlow();
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = -1;

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);

                    setManualOnlyToggle(fragment, /* newState= */ false);

                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("attempts left")).inRoot(isDialog()).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_disableManualPin_modemThrowsException_showsFallbackPinDialog() {
        forceManualOnlyFlow();
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sSupplyIccLockPinException =
                new RuntimeException("Modem failed");

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);

                    setManualOnlyToggle(fragment, /* newState= */ false);

                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("attempts left")).inRoot(isDialog()).check(doesNotExist());
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_disableManualPin_wrongPin_showsIncorrectPinDialogHint() {
        forceManualOnlyFlow();
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);

                    setManualOnlyToggle(fragment, /* newState= */ false);

                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog pops back up indicating error state / remaining attempts
                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void toggleState_disableManualPin_invalidFormat_showsSpecificHintString() {
        forceManualOnlyFlow();
        mShadowTelephonyManager.setIccLockEnabled(true, UNUSED_PIN);

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);

                    setManualOnlyToggle(fragment, /* newState= */ false);

                    // Enters PIN that is too short
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("12"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog pops back up indicating error state and invalid format hint
                    onView(withSubstring(
                                    ApplicationProvider.getApplicationContext()
                                            .getString(
                                                    R.string.invalid_sim_pin_length_hint)))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText(R.string.turn_off_manual_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void toggleState_enableManualPin_wrongPin_showsIncorrectPinDialogHint() {
        forceManualOnlyFlow();
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 2;

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);

                    setManualOnlyToggle(fragment, /* newState= */ true);

                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog pops back up indicating error state / remaining attempts
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("2")).inRoot(isDialog()).check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableManualPin_zeroAttempts_failsAndNoDialog() {
        forceManualOnlyFlow();
        CustomShadowTelephonyManager.sIccLockResultCode = PinResult.PIN_RESULT_TYPE_INCORRECT;
        CustomShadowTelephonyManager.sIccLockAttemptsRemaining = 0;

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);

                    setManualOnlyToggle(fragment, /* newState= */ true);

                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Flow fails. SIM is blocked, so we shouldn't continue requesting the PIN.
                    onView(withText(R.string.provide_current_sim_pin_title)).check(doesNotExist());
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableManualPin_invalidFormat_showsSpecificHintString() {
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);

                    setManualOnlyToggle(fragment, /* newState= */ true);

                    // Enters PIN that is too short
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("12"));
                    onView(withText(R.string.sim_enter_continue))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    // Invalid format hint should be visible
                    onView(withSubstring(
                                    ApplicationProvider.getApplicationContext()
                                            .getString(R.string.invalid_sim_pin_length_hint)))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void toggleState_enableManualPin_cancelDialog_doesNotChangeState() {
        forceManualOnlyFlow();

        launchFragment(
                fragment -> {
                    assertToggleVisibility(
                            fragment,
                            /* expectMainToggle= */ false,
                            /* expectManualOnlyToggle= */ true);
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);

                    setManualOnlyToggle(fragment, /* newState= */ true);

                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withSubstring("3 attempts left"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // User cancels entry
                    onView(withText(com.android.internal.R.string.cancel))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void simStateChange_finishesActivity() {
        launchFragment(
                fragment -> {
                    // Simulate SIM removal (change active SIM count from 1 to 0)
                    setupActiveSimCards(/* count= */ 0, /* isEmbedded= */ false);

                    ShadowLooper.idleMainLooper();

                    assertThat(fragment.getActivity().isFinishing()).isTrue();
                });
    }

    private SimPinProtectionToggleController getController(TestFragment fragment, String key) {
        return fragment.useAll(SimPinProtectionToggleController.class).stream()
                .filter(c -> c.getPreferenceKey().equals(key))
                .findFirst()
                .get();
    }

    private void setMainToggle(TestFragment fragment, boolean newState) {
        getController(fragment, KEY_MAIN_TOGGLE).setChecked(newState);
        ShadowLooper.idleMainLooper();
    }

    private void setManualOnlyToggle(TestFragment fragment, boolean newState) {
        getController(fragment, KEY_MANUAL_ONLY_TOGGLE).setChecked(newState);
        ShadowLooper.idleMainLooper();
    }

    private void assertToggleVisibility(
            TestFragment fragment, boolean expectMainToggle, boolean expectManualOnlyToggle) {
        Preference mainToggle = fragment.findPreference(KEY_MAIN_TOGGLE);
        Preference manualOnlyToggle = fragment.findPreference(KEY_MANUAL_ONLY_TOGGLE);
        assertThat(mainToggle).isNotNull();
        assertThat(manualOnlyToggle).isNotNull();
        assertThat(mainToggle.isVisible()).isEqualTo(expectMainToggle);
        assertThat(manualOnlyToggle.isVisible()).isEqualTo(expectManualOnlyToggle);
    }

    private void assertMainToggle(TestFragment fragment, boolean expectedState) {
        boolean isChecked = getController(fragment, KEY_MAIN_TOGGLE).isChecked();
        assertThat(isChecked).isEqualTo(expectedState);
    }

    private void assertManualOnlyToggle(TestFragment fragment, boolean expectedState) {
        boolean isChecked = getController(fragment, KEY_MANUAL_ONLY_TOGGLE).isChecked();
        assertThat(isChecked).isEqualTo(expectedState);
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

    private void launchFragment(Consumer<TestFragment> testBlock) {
        FragmentScenario<TestFragment> scenario =
                FragmentScenario.launchInContainer(
                        TestFragment.class, null, R.style.Theme_Settings);

        scenario.onFragment(
                fragment -> {
                    ShadowLooper.idleMainLooper();
                    testBlock.accept(fragment);
                });
    }

    // --- Inner Test Classes ---

    // To broaden the visibility of these methods.
    public static class TestFragment extends ProtectSimPrimaryScreenFragment {
        @Override
        public <T extends AbstractPreferenceController> List<T> useAll(Class<T> clazz) {
            return super.useAll(clazz);
        }

        @Override
        public <T extends Preference> T findPreference(CharSequence key) {
            return super.findPreference(key);
        }
    }
}
