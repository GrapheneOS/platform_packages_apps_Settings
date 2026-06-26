/*
 * Copyright (C) 2017 The Android Open Source Project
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

import static com.android.settings.password.ChooseLockSettingsHelper.EXTRA_KEY_USE_EXPRESSIVE_STYLE;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import static org.junit.Assert.assertThrows;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.R;
import com.android.settings.password.ChooseLockGeneric.ChooseLockGenericFragment;
import com.android.settings.password.ChooseLockPassword.ChooseLockPasswordFragment.Stage;
import com.android.settings.password.ChooseLockPassword.IntentBuilder;
import com.android.settings.password.LockSettingsOnboardingProto.OnboardingAction;
import com.android.settings.password.SetupChooseLockPassword.SetupChooseLockPasswordFragment;
import com.android.settings.password.metrics.LockSettingsOnboardingEvent;
import com.android.settings.password.metrics.LockSettingsOnboardingHelper;
import com.android.settings.testutils.shadow.SettingsShadowResources;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settings.widget.ScrollToParentEditText;
import com.android.settingslib.widget.theme.flags.Flags;

import com.google.android.setupcompat.PartnerCustomizationLayout;
import com.google.android.setupcompat.template.FooterBarMixin;

import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowInputMethodManager;
import org.robolectric.shadows.ShadowLooper;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
                SettingsShadowResources.class,
                ShadowLockPatternUtils.class,
                ShadowDevicePolicyManager.class,
                ShadowUtils.class,
                ShadowAlertDialogCompat.class
        })
public class SetupChooseLockPasswordTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mApplication;

    @Before
    public void setUp() {
        mApplication = ApplicationProvider.getApplicationContext();
        SettingsShadowResources.overrideResource(
                com.android.internal.R.string.config_headlineFontFamily, "");
    }

    @After
    public void tearDown() {
        SettingsShadowResources.reset();
    }

    @Test
    public void createActivity_shouldNotCrash() {
        // Basic test for activity created without crashing
        final Intent intent =
                SetupChooseLockPassword.modifyIntentForSetup(
                        mApplication,
                        new IntentBuilder(mApplication).build());

        ActivityController.of(new SetupChooseLockPassword(), intent).setup().get();
    }

    @Test
    @EnableFlags(Flags.FLAG_IS_EXPRESSIVE_DESIGN_ENABLED)
    public void createSetupActivity_independentFromSettingsLibExpressiveStyle() {
        // SetupChooseLockPassword use ThemeHelper.shouldApplyGlifExpressiveStyle(context));
        final Intent intent =
                SetupChooseLockPassword.modifyIntentForSetup(
                        mApplication,
                        new IntentBuilder(mApplication).build());

        assertWithMessage("EXTRA_KEY_USE_EXPRESSIVE_STYLE").that(
                intent.getBooleanExtra(EXTRA_KEY_USE_EXPRESSIVE_STYLE, false))
                .isFalse();
    }


    @Test
    public void createActivity_withShowOptionsButtonExtra_shouldShowButton() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);
        assertThat(optionsButton).isNotNull();
        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        assertThat(ShadowDialog.getLatestDialog()).isNotNull();
    }

    @Test
    public void createActivity_withShowOptionsButtonExtra_shouldShowButtonUnderSudHeader() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        final LinearLayout headerLayout = activity.findViewById(
                com.google.android.setupdesign.R.id.sud_layout_header);
        assertThat(headerLayout).isNotNull();

        final Button optionsButton = headerLayout.findViewById(R.id.screen_lock_options);
        assertThat(optionsButton).isNotNull();

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        assertThat(ShadowDialog.getLatestDialog()).isNotNull();
    }

    @Test
    @Config(shadows = ShadowChooseLockGenericController.class)
    @Ignore("b/295325503")
    public void createActivity_withShowOptionsButtonExtra_buttonNotVisibleIfNoVisibleLockTypes() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);
        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void allSecurityOptions_shouldBeShown_When_OptionsButtonIsClicked() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        activity.findViewById(R.id.screen_lock_options).performClick();
        ShadowLooper.idleMainLooper();

        AlertDialog latestAlertDialog = (AlertDialog) ShadowDialog.getLatestDialog();
        int count = latestAlertDialog.getListView().getCount();
        assertWithMessage("List items shown").that(count).isEqualTo(3);
    }

    @Test
    public void createActivity_clickDifferentOption_extrasShouldBePropagated() {
        Bundle bundle = new Bundle();
        bundle.putString("foo", "bar");

        Intent intent = new IntentBuilder(mApplication).build();
        intent.putExtra(ChooseLockGenericFragment.EXTRA_CHOOSE_LOCK_GENERIC_EXTRAS, bundle);
        intent = SetupChooseLockPassword.modifyIntentForSetup(mApplication, intent);
        intent.putExtra(ChooseLockGenericFragment.EXTRA_SHOW_OPTIONS_BUTTON, true);

        SetupChooseLockPassword activity =
                ActivityController.of(new SetupChooseLockPassword(), intent).setup().get();

        SetupChooseLockPasswordFragment fragment =
                (SetupChooseLockPasswordFragment) activity.getSupportFragmentManager()
                        .findFragmentById(R.id.main_content);
        fragment.onLockTypeSelected(ScreenLockType.PATTERN);

        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        final Intent nextStartedActivity = shadowActivity.getNextStartedActivity();
        assertThat(nextStartedActivity).isNotNull();
        assertThat(nextStartedActivity.getBooleanExtra(
                ChooseLockGenericFragment.EXTRA_SHOW_OPTIONS_BUTTON, false)).isTrue();
        assertWithMessage("Foo extra").that(nextStartedActivity.getStringExtra("foo"))
                .isEqualTo("bar");
    }

    @Test
    public void createActivity_skipButtonInIntroductionStage_shouldBeVisible() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        final InputMethodManager inputMethodManager = activity
                .getSystemService(InputMethodManager.class);
        final ShadowInputMethodManager shadowImm = Shadows.shadowOf(inputMethodManager);

        final PartnerCustomizationLayout layout = activity.findViewById(R.id.setup_wizard_layout);
        final Button skipOrClearButton =
                layout.getMixin(FooterBarMixin.class).getSecondaryButtonView();
        assertThat(skipOrClearButton).isNotNull();
        assertThat(skipOrClearButton.getVisibility()).isEqualTo(View.VISIBLE);

        skipOrClearButton.performClick();
        ShadowLooper.idleMainLooper();

        final AlertDialog chooserDialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(chooserDialog).isNotNull();
        assertThat(shadowImm.isSoftInputVisible()).isFalse();
    }

    @Test
    public void createActivity_skipButtonInIntroductionStage_shouldBeGoneFeature() {
        SettingsShadowResources.overrideResource(R.bool.config_hide_skip_security_options_in_suw,
                true);

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        final PartnerCustomizationLayout layout = activity.findViewById(R.id.setup_wizard_layout);
        final Button skipOrClearButton =
                layout.getMixin(FooterBarMixin.class).getSecondaryButtonView();

        assertThat(skipOrClearButton).isNotNull();
        assertThat(skipOrClearButton.getVisibility()).isEqualTo(View.GONE);

        assertThrows(IllegalStateException.class, () -> skipOrClearButton.performClick());
    }

    @Test
    public void createActivity_inputPasswordInConfirmStage_clearButtonShouldBeShown() {
        SetupChooseLockPassword activity = createSetupChooseLockPassword();

        SetupChooseLockPasswordFragment fragment =
            (SetupChooseLockPasswordFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.main_content);

        ScrollToParentEditText passwordEntry = activity.findViewById(R.id.password_entry);
        passwordEntry.setText("");
        fragment.updateStage(Stage.NeedToConfirm);

        final PartnerCustomizationLayout layout = activity.findViewById(R.id.setup_wizard_layout);
        final Button skipOrClearButton =
                layout.getMixin(FooterBarMixin.class).getSecondaryButtonView();
        assertThat(skipOrClearButton.isEnabled()).isTrue();
        assertThat(skipOrClearButton.getVisibility()).isEqualTo(View.GONE);

        passwordEntry.setText("1234");
        fragment.updateUi();
        assertThat(skipOrClearButton.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(skipOrClearButton.getText())
                .isEqualTo(mApplication.getString(R.string.lockpassword_clear_label));
    }

    private SetupChooseLockPassword createSetupChooseLockPassword() {
        final Intent intent =
                SetupChooseLockPassword.modifyIntentForSetup(
                        mApplication,
                        new IntentBuilder(mApplication).build());
        intent.putExtra(ChooseLockGenericFragment.EXTRA_SHOW_OPTIONS_BUTTON, true);
        return ActivityController.of(new SetupChooseLockPassword(), intent).setup().get();
    }

    @Implements(ChooseLockGenericController.class)
    public static class ShadowChooseLockGenericController {
        private static List<ScreenLockType> sVisibleAndEnabledTypes = Collections.emptyList();

        public static void setVisibleAndEnabledTypes(List<ScreenLockType> types) {
            sVisibleAndEnabledTypes = types;
        }

        @Implementation
        protected List<ScreenLockType> getVisibleAndEnabledScreenLockTypes() {
            return sVisibleAndEnabledTypes;
        }
    }

    @Test
    public void onSkipButtonClick_shouldPopulateOnboardingEvent() {
        LockSettingsOnboardingEvent event = new LockSettingsOnboardingEvent();
        Intent intent = new IntentBuilder(mApplication)
                .setUserId(UserHandle.myUserId())
                .build();
        intent.putExtra(LockSettingsOnboardingHelper.EXTRA_KEY_ONBOARDING_EVENT, event);

        SetupChooseLockPassword activity = Robolectric.buildActivity(
                SetupChooseLockPassword.class, intent).setup().get();
        SetupChooseLockPasswordFragment fragment = (SetupChooseLockPasswordFragment)
                activity.getSupportFragmentManager().findFragmentById(R.id.main_content);

        fragment.onSkipOrClearButtonClick(null);
        fragment.getFragmentManager().executePendingTransactions();

        SetupSkipDialog dialog = (SetupSkipDialog) fragment.getFragmentManager()
                .findFragmentByTag("skip_dialog");
        assertThat(dialog).isNotNull();

        dialog.getOnButtonClickListener().onPositiveButtonClicked();

        assertThat(event.getScreenInfos()).hasSize(1);
        int[] actions = event.getScreenInfos().get(0).getActions();
        assertThat(actions).asList().contains(OnboardingAction.ACTION_SKIP_DIALOG_SKIP_VALUE);
    }

    @Test
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onDesktopWithTwoOptionsPIN_shouldShowSetPasswordInstead() {
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, true);
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD));

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.VISIBLE);
        String expectedText = mApplication.getString(
                R.string.setup_lock_settings_options_button_set_password_instead);
        assertThat(optionsButton.getText().toString()).isEqualTo(expectedText);

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        Intent nextStartedActivity = shadowActivity.getNextStartedActivity();
        assertThat(nextStartedActivity).isNotNull();
        assertThat(nextStartedActivity.getComponent().getClassName())
                .isEqualTo(SetupChooseLockGeneric.class.getName());
        assertThat(nextStartedActivity.getIntExtra(LockPatternUtils.PASSWORD_TYPE_KEY, 0))
                .isEqualTo(DevicePolicyManager.PASSWORD_QUALITY_ALPHABETIC);
    }

    @Test
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onDesktopWithTwoOptionsPassword_shouldShowSetPinInstead() {
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, true);
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD));

        // Launch in Password mode (alpha)
        Intent intent = new IntentBuilder(mApplication).build();
        intent.putExtra(ChooseLockGenericFragment.EXTRA_SHOW_OPTIONS_BUTTON, true);
        intent.putExtra(LockPatternUtils.PASSWORD_TYPE_KEY,
                DevicePolicyManager.PASSWORD_QUALITY_ALPHABETIC);
        intent = SetupChooseLockPassword.modifyIntentForSetup(mApplication, intent);
        SetupChooseLockPassword activity =
                ActivityController.of(new SetupChooseLockPassword(), intent).setup().get();

        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.VISIBLE);
        String expectedText = mApplication.getString(
                R.string.setup_lock_settings_options_button_set_pin_instead);
        assertThat(optionsButton.getText().toString()).isEqualTo(expectedText);

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        Intent nextStartedActivity = shadowActivity.getNextStartedActivity();
        assertThat(nextStartedActivity).isNotNull();
        assertThat(nextStartedActivity.getComponent().getClassName())
                .isEqualTo(SetupChooseLockGeneric.class.getName());
        assertThat(nextStartedActivity.getIntExtra(LockPatternUtils.PASSWORD_TYPE_KEY, 0))
                .isEqualTo(DevicePolicyManager.PASSWORD_QUALITY_NUMERIC);
    }

    @Test
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onDesktopWithOneOption_shouldBeHidden() {
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, true);
        // Only PIN is available
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PIN));

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        // If only 1 option, button should not be shown (either null or GONE)
        if (optionsButton != null) {
            assertThat(optionsButton.getVisibility()).isEqualTo(View.GONE);
        }
    }

    @Test
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onDesktopWithThreeOptions_shouldShowDialog() {
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, true);
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PATTERN, ScreenLockType.PIN, ScreenLockType.PASSWORD));

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(optionsButton.getText().toString()).isEqualTo(
                mApplication.getString(R.string.setup_lock_settings_options_button_label));

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        // Should show dialog
        assertThat(ShadowDialog.getLatestDialog()).isNotNull();
    }

    @Test
    @DisableFlags(com.android.settings.flags.Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onNonDesktopWithTwoOptions_flagDisabled_shouldShowDialog() {
        // Ensure FEATURE_PC is false (non-desktop)
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, false);
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD));

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.VISIBLE);
        // Should still say "Screen lock options"
        assertThat(optionsButton.getText().toString()).isEqualTo(
                mApplication.getString(R.string.setup_lock_settings_options_button_label));

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        // Should show dialog
        assertThat(ShadowDialog.getLatestDialog()).isNotNull();
    }

    @Test
    @EnableFlags(com.android.settings.flags.Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    @Config(shadows = ShadowChooseLockGenericController.class)
    public void optionsButton_onNonDesktopWithTwoOptions_flagEnabled_shouldSetPassword() {
        // Ensure FEATURE_PC is false (non-desktop)
        Shadows.shadowOf(mApplication.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PC, false);
        ShadowChooseLockGenericController.setVisibleAndEnabledTypes(
                Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD));

        SetupChooseLockPassword activity = createSetupChooseLockPassword();
        Button optionsButton = activity.findViewById(R.id.screen_lock_options);

        assertThat(optionsButton).isNotNull();
        assertThat(optionsButton.getVisibility()).isEqualTo(View.VISIBLE);
        String expectedText = mApplication.getString(
                R.string.setup_lock_settings_options_button_set_password_instead);
        assertThat(optionsButton.getText().toString()).isEqualTo(expectedText);

        optionsButton.performClick();
        ShadowLooper.idleMainLooper();

        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        Intent nextStartedActivity = shadowActivity.getNextStartedActivity();
        assertThat(nextStartedActivity).isNotNull();
        assertThat(nextStartedActivity.getComponent().getClassName())
                .isEqualTo(SetupChooseLockGeneric.class.getName());
        assertThat(nextStartedActivity.getIntExtra(LockPatternUtils.PASSWORD_TYPE_KEY, 0))
                .isEqualTo(DevicePolicyManager.PASSWORD_QUALITY_ALPHABETIC);
    }
}
