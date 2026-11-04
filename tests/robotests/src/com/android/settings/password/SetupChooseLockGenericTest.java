/*
 * Copyright (C) 2019 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.settings.password;

import static android.Manifest.permission.REQUEST_PASSWORD_COMPLEXITY;
import static android.app.admin.DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH;
import static android.app.admin.DevicePolicyManager.PASSWORD_QUALITY_NUMERIC;

import static com.android.settings.password.ChooseLockGeneric.ChooseLockGenericFragment.CHOOSE_LOCK_REQUEST;
import static com.android.settings.password.ChooseLockGeneric.ChooseLockGenericFragment.EXTRA_CHOOSE_LOCK_GENERIC_EXTRAS;
import static com.android.settings.password.ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD;
import static com.android.settings.password.ChooseLockSettingsHelper.EXTRA_KEY_REQUESTED_MIN_COMPLEXITY;
import static com.android.settings.password.ChooseLockSettingsHelper.EXTRA_KEY_RETURN_CREDENTIALS;

import static com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_SETUP_FLOW;
import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.robolectric.RuntimeEnvironment.application;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.face.FaceManager;
import android.hardware.fingerprint.FingerprintManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.android.internal.widget.LockscreenCredential;
import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.password.LockSettingsOnboardingProto.OnboardingAction;
import com.android.settings.password.SetupChooseLockGeneric.SetupChooseLockGenericFragment;
import com.android.settings.password.metrics.LockSettingsLogger;
import com.android.settings.password.metrics.LockSettingsOnboardingEvent;
import com.android.settings.password.metrics.LockSettingsOnboardingHelper;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settings.testutils.shadow.ShadowPasswordUtils;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settingslib.widget.SettingsThemeHelper;

import com.google.android.setupdesign.GlifPreferenceLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowUserManager.class,
        ShadowUtils.class,
        ShadowLockPatternUtils.class,
        SetupChooseLockGenericTest.ShadowSettingsThemeHelper.class,
})
public class SetupChooseLockGenericTest {

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Mock
    private FakeFeatureFactory mFakeFeatureFactory;
    @Mock
    private FingerprintManager mFingerprintManager;
    @Mock
    private FaceManager mFaceManager;

    @Before
    public void setUp() {
        ShadowUtils.setFingerprintManager(mFingerprintManager);
        ShadowUtils.setFaceManager(mFaceManager);
        ShadowSettingsThemeHelper.setExpressiveTheme(false);
        mFakeFeatureFactory = FakeFeatureFactory.setupForTest();

        Settings.Global.putInt(application.getContentResolver(), Settings.Global.DEVICE_PROVISIONED,
                0);

        when(mFaceManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFakeFeatureFactory.mLockSettingsFeatureProvider.getLockSettingsLogger())
                .thenReturn(mock(LockSettingsLogger.class));
    }

    @After
    public void tearDown() {
        ShadowPasswordUtils.reset();
    }

    @Test
    public void setupChooseLockGenericPasswordComplexityExtraWithoutPermission() {
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        SetupChooseLockGeneric activity =
                Robolectric.buildActivity(SetupChooseLockGeneric.class, intent).create().get();

        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    public void setupChooseLockGenericPasswordComplexityExtraWithoutPermissionExpressive() {
        ShadowSettingsThemeHelper.setExpressiveTheme(true);
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        SetupChooseLockGeneric activity =
                Robolectric.buildActivity(SetupChooseLockGeneric.class, intent).create().get();

        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void setupChooseLockGenericPasswordComplexityExtraWithPermission() {
        ShadowPasswordUtils.addGrantedPermission(REQUEST_PASSWORD_COMPLEXITY);

        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        SetupChooseLockGeneric activity =
                Robolectric.buildActivity(SetupChooseLockGeneric.class, intent).create().get();

        assertThat(activity.isFinishing()).isFalse();
    }

    @Test
    public void setupChooseLockGenericUsingDescriptionTextOfGlifLayout() {
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(true, true,
                false);
        GlifPreferenceLayout view = getViewOfSetupChooseLockGenericFragment(fragment);
        assertThat(TextUtils.isEmpty(view.getDescriptionText())).isFalse();
        assertThat(view.getDescriptionText().toString()).isEqualTo(fragment.loadDescriptionText());
    }

    @Test
    public void setupChooseLockGenericUsingDescriptionTextOfGlifLayoutForBiometric() {
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(true, true,
                true);
        GlifPreferenceLayout view = getViewOfSetupChooseLockGenericFragment(fragment);
        assertThat(TextUtils.isEmpty(view.getDescriptionText())).isFalse();
        assertThat(view.getDescriptionText().toString()).isEqualTo(fragment.loadDescriptionText());
    }

    @Test
    public void updatePreferenceTextShowScreenLockAndShowFaceAndShowFingerprint() {
        when(mFakeFeatureFactory.mFaceFeatureProvider.isSetupWizardSupported(any())).thenReturn(
                true);
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(true, true,
                true);

        final String supportFingerprint = capitalize(fragment.getResources().getString(
                R.string.security_settings_fingerprint));
        final String supportFace = capitalize(fragment.getResources().getString(
                R.string.keywords_face_settings));

        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PIN)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PIN)).contains(
                supportFace);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PATTERN)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PATTERN)).contains(
                supportFace);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PASSWORD)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PASSWORD)).contains(
                supportFace);
    }

    @Test
    public void updatePreferenceTextShowScreenLockAndShowFingerprint() {
        when(mFakeFeatureFactory.mFaceFeatureProvider.isSetupWizardSupported(any())).thenReturn(
                false);
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(false, false,
                true);

        final String supportFingerprint = capitalize(fragment.getResources().getString(
                R.string.security_settings_fingerprint));
        final String supportFace = capitalize(fragment.getResources().getString(
                R.string.keywords_face_settings));

        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PIN)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PIN)).doesNotContain(
                supportFace);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PATTERN)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PATTERN)).doesNotContain(
                supportFace);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PASSWORD)).contains(
                supportFingerprint);
        assertThat(fragment.getBiometricsPreferenceTitle(ScreenLockType.PASSWORD)).doesNotContain(
                supportFace);
    }

    @Test
    public void setupChooseLockGenericAddGlifLayoutForExpressive() {
        ShadowSettingsThemeHelper.setExpressiveTheme(true);
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        SetupChooseLockGeneric activity =
                Robolectric.buildActivity(SetupChooseLockGeneric.class, intent).create().get();

        final FrameLayout glifLayout = (FrameLayout) activity.findViewById(R.id.main_content);
        assertThat(glifLayout).isNotNull();
    }

    @Test
    public void setupChooseLockGenericAddGlifLayoutForNonExpressive() {
        ShadowSettingsThemeHelper.setExpressiveTheme(false);
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        SetupChooseLockGeneric activity =
                Robolectric.buildActivity(SetupChooseLockGeneric.class, intent).create().get();

        final FrameLayout glifLayout = (FrameLayout) activity.findViewById(R.id.main_content);
        assertThat(glifLayout).isNotNull();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void returnCredentialsExtra_launchedByAnotherApp_notPassedOn() {
        ShadowPasswordUtils.setCallingAppPackageName("com.example.app");
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_KEY_RETURN_CREDENTIALS, true);

        Intent passwordIntent = getStartedChooseLockPasswordIntent(intent);

        assertThat(passwordIntent.getBooleanExtra(EXTRA_KEY_RETURN_CREDENTIALS, false)).isFalse();
        // these extras are used for relaunching SetupChooseLockGeneric from Settings
        assertThat(passwordIntent.getBundleExtra(EXTRA_CHOOSE_LOCK_GENERIC_EXTRAS)
                .containsKey(EXTRA_KEY_RETURN_CREDENTIALS)).isFalse();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void returnCredentialsExtra_launchedBySettingsForAnotherApp_notPassedOn() {
        ShadowPasswordUtils.setCallingAppPackageName(application.getPackageName());
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_KEY_RETURN_CREDENTIALS, true);
        intent.putExtra(SettingsActivity.EXTRA_INITIAL_CALLING_PACKAGE, "com.example.app");

        Intent passwordIntent = getStartedChooseLockPasswordIntent(intent);

        assertThat(passwordIntent.getBooleanExtra(EXTRA_KEY_RETURN_CREDENTIALS, false)).isFalse();
        assertThat(passwordIntent.getBundleExtra(EXTRA_CHOOSE_LOCK_GENERIC_EXTRAS)
                .containsKey(EXTRA_KEY_RETURN_CREDENTIALS)).isFalse();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void returnCredentialsExtra_launchedBySettings_passedOn() {
        ShadowPasswordUtils.setCallingAppPackageName(application.getPackageName());
        Intent intent = new Intent(application, SetupChooseLockGeneric.class);
        intent.putExtra(EXTRA_KEY_RETURN_CREDENTIALS, true);

        Intent passwordIntent = getStartedChooseLockPasswordIntent(intent);

        assertThat(passwordIntent.getBooleanExtra(EXTRA_KEY_RETURN_CREDENTIALS, false)).isTrue();
        assertThat(passwordIntent.getBundleExtra(EXTRA_CHOOSE_LOCK_GENERIC_EXTRAS)
                .getBoolean(EXTRA_KEY_RETURN_CREDENTIALS)).isTrue();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void chooseLockResult_launchedByAnotherApp_credentialRemoved() {
        ShadowPasswordUtils.setCallingAppPackageName("com.example.app");
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_KEY_RETURN_CREDENTIALS, true);
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(intent);

        // the result of a ChooseLockPassword that was asked to return the credential
        fragment.onActivityResult(CHOOSE_LOCK_REQUEST, Activity.RESULT_FIRST_USER,
                new Intent().putExtra(EXTRA_KEY_PASSWORD, LockscreenCredential.createPin("1234")));

        Intent result = shadowOf(fragment.getActivity()).getResultIntent();
        assertThat(result.hasExtra(EXTRA_KEY_PASSWORD)).isFalse();
    }

    @Test
    @Config(shadows = {ShadowPasswordUtils.class})
    public void chooseLockResult_launchedBySettings_credentialReturned() {
        ShadowPasswordUtils.setCallingAppPackageName(application.getPackageName());
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_KEY_RETURN_CREDENTIALS, true);
        SetupChooseLockGenericFragment fragment = getFragmentOfSetupChooseLockGeneric(intent);

        fragment.onActivityResult(CHOOSE_LOCK_REQUEST, Activity.RESULT_FIRST_USER,
                new Intent().putExtra(EXTRA_KEY_PASSWORD, LockscreenCredential.createPin("1234")));

        Intent result = shadowOf(fragment.getActivity()).getResultIntent();
        assertThat(result.hasExtra(EXTRA_KEY_PASSWORD)).isTrue();
    }

    private Intent getStartedChooseLockPasswordIntent(Intent setupChooseLockGenericIntent) {
        SetupChooseLockGenericFragment fragment =
                getFragmentOfSetupChooseLockGeneric(setupChooseLockGenericIntent);

        fragment.updateUnlockMethodAndFinish(PASSWORD_QUALITY_NUMERIC, false /* disabled */,
                true /* chooseLockSkipped */);

        Intent intent = shadowOf(fragment.getActivity()).getNextStartedActivityForResult().intent;
        assertThat(intent.getComponent().getClassName())
                .isEqualTo(SetupChooseLockPassword.class.getName());
        return intent;
    }

    private SetupChooseLockGenericFragment getFragmentOfSetupChooseLockGeneric(Intent intent) {
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        SetupChooseLockGeneric activity = ActivityController.of(
                new SetupChooseLockGeneric(), intent).setup().get();

        List<Fragment> fragments = activity.getSupportFragmentManager().getFragments();
        assertThat(fragments.size()).isEqualTo(1);
        return (SetupChooseLockGenericFragment) fragments.get(0);
    }

    private SetupChooseLockGenericFragment getFragmentOfSetupChooseLockGeneric(
            boolean forFingerprint, boolean forFace, boolean forBiometric) {
        ShadowPasswordUtils.addGrantedPermission(REQUEST_PASSWORD_COMPLEXITY);
        Intent intent = new Intent("com.android.settings.SETUP_LOCK_SCREEN");
        intent.putExtra(EXTRA_KEY_REQUESTED_MIN_COMPLEXITY, PASSWORD_COMPLEXITY_HIGH);
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true);
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_FINGERPRINT, forFingerprint);
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_FACE, forFace);
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_BIOMETRICS, forBiometric);

        SetupChooseLockGeneric activity = ActivityController.of(
                new SetupChooseLockGeneric(), intent).setup().get();

        List<Fragment> fragments = activity.getSupportFragmentManager().getFragments();
        assertThat(fragments).isNotNull();
        assertThat(fragments.size()).isEqualTo(1);
        assertThat(fragments.get(0)).isInstanceOf(SetupChooseLockGenericFragment.class);

        return (SetupChooseLockGenericFragment) fragments.get(0);
    }
    private GlifPreferenceLayout getViewOfSetupChooseLockGenericFragment(
            @NonNull SetupChooseLockGenericFragment fragment) {
        assertThat(fragment.getView()).isNotNull();
        assertThat(fragment.getView()).isInstanceOf(GlifPreferenceLayout.class);

        return (GlifPreferenceLayout) fragment.getView();
    }

    private static String capitalize(final String input) {
        return Character.toUpperCase(input.charAt(0)) + input.substring(1);
    }

    @Implements(SettingsThemeHelper.class)
    public static class ShadowSettingsThemeHelper {
        private static boolean sIsExpressiveTheme;

        /** Shadow implementation of isExpressiveTheme */
        @Implementation
        public static boolean isExpressiveTheme(@NonNull Context context) {
            return sIsExpressiveTheme;
        }

        static void setExpressiveTheme(boolean isExpressiveTheme) {
            sIsExpressiveTheme = isExpressiveTheme;
        }
    }

    @Test
    public void onPreferenceTreeClick_skipButton_shouldPopulateOnboardingEvent() {
        LockSettingsOnboardingEvent event = new LockSettingsOnboardingEvent();
        Intent intent = new Intent(application, SetupChooseLockGeneric.class);
        intent.putExtra(LockSettingsOnboardingHelper.EXTRA_KEY_ONBOARDING_EVENT, event);

        SetupChooseLockGeneric activity = Robolectric.buildActivity(
                SetupChooseLockGeneric.class, intent).setup().get();
        SetupChooseLockGenericFragment fragment = (SetupChooseLockGenericFragment)
                activity.getSupportFragmentManager().findFragmentById(R.id.main_content);

        fragment.onPreferenceTreeClick(fragment.findPreference("unlock_set_do_later"));
        fragment.getFragmentManager().executePendingTransactions();

        SetupSkipDialog dialog = (SetupSkipDialog) fragment.getFragmentManager()
                .findFragmentByTag("skip_dialog");
        assertThat(dialog).isNotNull();

        dialog.getOnButtonClickListener().onPositiveButtonClicked();

        assertThat(event.getScreenInfos()).hasSize(1);
        int[] actions = event.getScreenInfos().get(0).getActions();
        assertThat(actions).asList().containsAtLeast(
                OnboardingAction.ACTION_SKIP_VALUE,
                OnboardingAction.ACTION_SKIP_DIALOG_SKIP_VALUE);
    }
}
