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

import android.app.Application;
import android.app.KeyguardManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.OutcomeReceiver;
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

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowCarrierConfigManager;
import org.robolectric.shadows.ShadowKeyguardManager;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSubscriptionManager;
import org.robolectric.shadows.ShadowTelephonyManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ProtectSimPrimaryScreenFragmentTest.ShadowAutoManagedSimPinHelper.class,
            ProtectSimPrimaryScreenFragmentTest.CustomShadowTelephonyManager.class,
        })
public class ProtectSimPrimaryScreenFragmentTest {

    private static final String KEY_MAIN_TOGGLE = "sim_pin_auto_management_toggle_0";
    private static final String KEY_MANUAL_ONLY_TOGGLE = "sim_pin_manual_management_only_toggle_0";

    private static final String UNUSED_PIN = "0000";

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private ShadowSubscriptionManager mShadowSubscriptionManager;
    private ShadowKeyguardManager mShadowKeyguardManager;
    private ShadowCarrierConfigManager mShadowCarrierConfigManager;
    private CustomShadowTelephonyManager mShadowTelephonyManager;

    @Before
    public void setUp() {
        Application application = ApplicationProvider.getApplicationContext();

        KeyguardManager keyguardManager = application.getSystemService(KeyguardManager.class);
        mShadowKeyguardManager = Shadow.extract(keyguardManager);
        mShadowKeyguardManager.setIsDeviceSecure(true);

        SubscriptionManager subscriptionManager =
                application.getSystemService(SubscriptionManager.class);
        mShadowSubscriptionManager = Shadow.extract(subscriptionManager);

        CarrierConfigManager carrierConfigManager =
                application.getSystemService(CarrierConfigManager.class);
        mShadowCarrierConfigManager = Shadow.extract(carrierConfigManager);

        TelephonyManager telephonyManager = application.getSystemService(TelephonyManager.class);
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
    @EnableFlags(android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT)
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
    @EnableFlags(android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT)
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
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                    onView(withText(R.string.sim_pin_change)).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void initialState_noScreenLock_manualManagementEnabled_showsCorrectPreferences() {
        mShadowTelephonyManager.setIccLockEnabled(false, UNUSED_PIN);
        mShadowKeyguardManager.setIsDeviceSecure(false);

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
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
    @EnableFlags(android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT)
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
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void initialState_twoSimCards_showsBothCategories() {
        setupActiveSimCards(2, false);

        launchFragment(
                fragment -> {
                    onView(withText("SIM 1")).check(matches(isDisplayed()));
                    onView(withText("SIM 2")).check(matches(isDisplayed()));
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void toggleState_enableAutoPin_authenticatesAndEnrolls_success() {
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

                    // Simulate biometric success
                    ShadowAutoManagedSimPinHelper.sAuthCallback.onAuthenticationSucceeded(null);
                    ShadowLooper.idleMainLooper();

                    // Verify intermediate PIN entry opens
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    // Submit valid PIN
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText(UNUSED_PIN));
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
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
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1234"));
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ true);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1234"));
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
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
                    onView(withId(R.id.current_sim_pin))
                            .inRoot(isDialog())
                            .perform(replaceText("1111"));
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Dialog pops back up indicating error state / remaining attempts
                    onView(withText(R.string.provide_current_sim_pin_title))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Flow fails. SIM is blocked, so we shouldn't continue requesting the PIN.
                    onView(withText(R.string.provide_current_sim_pin_title)).check(doesNotExist());
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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
                    onView(withText(R.string.sim_enter_ok)).inRoot(isDialog()).perform(click());
                    ShadowLooper.idleMainLooper();

                    // Invalid format hint should be visible
                    onView(withText(R.string.sim_invalid_pin_hint))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
                });
    }

    @Test
    @EnableFlags({
        android.security.Flags.FLAG_AUTO_SIM_PIN_MANAGEMENT,
        android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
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

                    // User cancels entry
                    onView(withText(com.android.internal.R.string.cancel))
                            .inRoot(isDialog())
                            .perform(click());
                    ShadowLooper.idleMainLooper();

                    assertManualOnlyToggle(fragment, /* expectedState= */ false);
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

    @Implements(value = TelephonyManager.class)
    public static class CustomShadowTelephonyManager extends ShadowTelephonyManager {
        public static boolean sIccLockEnabled = false;
        public static int sEnrollmentStatus =
                TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        public static int sIccLockResultCode = PinResult.PIN_RESULT_TYPE_SUCCESS;
        public static int sIccLockAttemptsRemaining = 3;
        public static String sPlatformManagedPin;

        @RealObject TelephonyManager mRealTelephonyManager;

        @Implementation
        protected TelephonyManager createForSubscriptionId(int subId) {
            return mRealTelephonyManager;
        }

        @Implementation
        protected int getSimAutoPinManagementEnrollmentStatus() {
            return sEnrollmentStatus;
        }

        @Implementation
        protected void enrollSimInAutoPinManagement(
                String pin, Executor executor, OutcomeReceiver<String, ?> receiver) {
            sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
            setIccLockEnabled(true, pin);
            if (executor != null && receiver != null) {
                executor.execute(() -> receiver.onResult(sPlatformManagedPin));
            }
        }

        @Implementation
        protected void unenrollSimFromAutoPinManagement(
                Executor executor, OutcomeReceiver<Void, ?> receiver) {
            sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
            setIccLockEnabled(false, UNUSED_PIN);
            if (executor != null && receiver != null) {
                executor.execute(() -> receiver.onResult(null));
            }
        }

        @Implementation
        protected boolean isIccLockEnabled() {
            return sIccLockEnabled;
        }

        @Implementation
        protected PinResult setIccLockEnabled(boolean enable, String pin) {
            PinResult result = new PinResult(sIccLockResultCode, sIccLockAttemptsRemaining);
            if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
                sIccLockEnabled = enable;
            }
            return result;
        }

        public static void reset() {
            sIccLockEnabled = false;
            sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
            sIccLockResultCode = PinResult.PIN_RESULT_TYPE_SUCCESS;
            sIccLockAttemptsRemaining = 3;
            sPlatformManagedPin = null;
        }
    }

    @Implements(AutoManagedSimPinHelper.class)
    public static class ShadowAutoManagedSimPinHelper {
        public static BiometricPrompt.AuthenticationCallback sAuthCallback;
        public static int sActiveSimCount = 1;

        public static void reset() {
            sAuthCallback = null;
            sActiveSimCount = 1;
        }

        @Implementation
        public int getSubscriptionIdForSlot(int slotIndex) {
            if (slotIndex < sActiveSimCount) {
                return slotIndex + 1;
            }
            return SubscriptionManager.INVALID_SUBSCRIPTION_ID;
        }

        @Implementation
        public void showAuthenticationPromptForCallback(
                BiometricPrompt.AuthenticationCallback callback) {
            sAuthCallback = callback;
        }

        @Implementation
        public ListenableFuture<PinResult> setIccLockState(String pin, boolean enabled, int subId) {
            TelephonyManager tm =
                    ApplicationProvider.getApplicationContext()
                            .getSystemService(TelephonyManager.class);

            PinResult result = tm.setIccLockEnabled(enabled, pin);
            return Futures.immediateFuture(result);
        }
    }
}
