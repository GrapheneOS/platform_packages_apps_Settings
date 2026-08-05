/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.settings.password;

import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;

import static com.android.settings.password.ConfirmLockPassword.ConfirmLockPasswordFragment;
import static com.android.settings.password.TestUtils.GUESS_INVALID_RESULT;
import static com.android.settings.password.TestUtils.GUESS_VALID_RESULT;
import static com.android.settings.password.TestUtils.LOCKOUT_RESULT;
import static com.android.settings.password.TestUtils.NO_REMAINING_ATTEMPTS_RESULT;
import static com.android.settings.password.TestUtils.PACKAGE_NAME;
import static com.android.settings.password.TestUtils.SERVICE_NAME;
import static com.android.settings.password.TestUtils.TIMEOUT;
import static com.android.settings.password.TestUtils.VALID_REMAINING_ATTEMPTS;
import static com.android.settings.password.TestUtils.buildConfirmDeviceCredentialBaseActivity;
import static com.android.settings.password.TestUtils.createRemoteLockscreenValidationIntent;
import static com.android.settings.password.TestUtils.getConfirmDeviceCredentialBaseFragment;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.admin.ManagedSubscriptionsPolicy;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.service.remotelockscreenvalidation.IRemoteLockscreenValidationCallback;
import android.service.remotelockscreenvalidation.RemoteLockscreenValidationClient;
import android.text.InputType;
import android.util.FeatureFlagUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImeAwareEditText;

import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.R;
import com.android.settings.SetupRedactionInterstitial;
import com.android.settings.flags.Flags;
import com.android.settings.testutils.shadow.SettingsShadowResources;
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settings.widget.ImeAwareTextInputEditText;

import com.google.android.setupcompat.partnerconfig.PartnerConfigHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplicationPackageManager;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowLockPatternUtils.class,
        ShadowUtils.class,
        ShadowDevicePolicyManager.class,
        ShadowUserManager.class,
        ShadowApplicationPackageManager.class,
        SettingsShadowResources.class
})
public class ConfirmLockPasswordTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    CredentialCheckResultTracker mCredentialCheckResultTracker;
    @Mock
    RemoteLockscreenValidationClient mRemoteLockscreenValidationClient;
    @Captor
    ArgumentCaptor<IRemoteLockscreenValidationCallback> mCallbackCaptor;

    private Context mContext;
    private LockPatternUtils mLockPatternUtils;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mContext = ApplicationProvider.getApplicationContext();
        mLockPatternUtils = new LockPatternUtils(mContext);

        ShadowApplicationPackageManager shadowApplicationPackageManager =
                (ShadowApplicationPackageManager) Shadows.shadowOf(mContext.getPackageManager());
        shadowApplicationPackageManager.addPackageNoDefaults(
                TestUtils.createPackageInfoWithService(
                        PACKAGE_NAME,
                        SERVICE_NAME,
                        Manifest.permission.BIND_REMOTE_LOCKSCREEN_VALIDATION_SERVICE));

        final ShadowDevicePolicyManager shadowDpm = ShadowDevicePolicyManager.getShadow();
        shadowDpm.setManagedSubscriptionsPolicy(
                new ManagedSubscriptionsPolicy(
                        ManagedSubscriptionsPolicy.TYPE_ALL_PERSONAL_SUBSCRIPTIONS));

        // Set false by default so we can check if lock was set when remote validation succeeds.
        ShadowLockPatternUtils.setIsSecure(UserHandle.myUserId(), false);

        FeatureFlagUtils.setEnabled(mContext,
                FeatureFlagUtils.SETTINGS_REMOTE_DEVICE_CREDENTIAL_VALIDATION, true);
    }

    @After
    public void tearDown() {
        ShadowLockPatternUtils.reset();
        PartnerConfigHelper.applyGlifExpressiveBundle = null;
        SettingsShadowResources.reset();
    }

    @Test
    public void onCreate_remoteValidation_password_successfullyStart() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        assertThat(activity.isFinishing()).isFalse();
        assertThat(fragment.mRemoteValidation).isTrue();
        ImeAwareEditText editText = (ImeAwareEditText) activity.findViewById(R.id.password_entry);
        assertThat(editText.getInputType()).isEqualTo(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    }

    @Test
    public void onCreate_remoteValidation_pin_successfullyStart() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        assertThat(activity.isFinishing()).isFalse();
        assertThat(fragment.mRemoteValidation).isTrue();
        ImeAwareEditText editText = (ImeAwareEditText) activity.findViewById(R.id.password_entry);
        assertThat(editText.getInputType()).isEqualTo(
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }


    @Test
    public void onCreate_glifExpressiveStyle_remoteValidation_password_successfullyStart()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        assertThat(activity.isFinishing()).isFalse();
        assertThat(fragment.mRemoteValidation).isTrue();
        ImeAwareTextInputEditText editText = activity.findViewById(R.id.password_entry);
        assertThat(editText.getInputType()).isEqualTo(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    }

    @Test
    public void onCreate_glifExpressiveStyle_remoteValidation_pin_successfullyStart()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        assertThat(activity.isFinishing()).isFalse();
        assertThat(fragment.mRemoteValidation).isTrue();
        ImeAwareTextInputEditText editText = activity.findViewById(R.id.password_entry);
        assertThat(editText.getInputType()).isEqualTo(
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_remoteValidation_emptyEntry_showsForgotPinAndCancels()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        assertThat(fragment.mFooterBarMixin).isNotNull();
        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton).isNotNull();
        assertThat(secondaryButton.getText().toString())
                .isEqualTo(mContext.getString(R.string.lockpassword_forgot_pin));

        secondaryButton.onClick(null);
        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_remoteValidation_withEntry_showsClearAndClearsText()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        ImeAwareTextInputEditText editText = activity.findViewById(R.id.password_entry);
        editText.setText("1234");

        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton.getText().toString())
                .isEqualTo(mContext.getString(R.string.lockpassword_clear_label));

        secondaryButton.onClick(null);
        assertThat(editText.getText().toString()).isEmpty();
        assertThat(secondaryButton.getText().toString())
                .isEqualTo(mContext.getString(R.string.lockpassword_forgot_pin));
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_remoteValidation_withAlternateButton_showsAlternateText()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        Intent intent = createRemoteLockscreenValidationIntent(
                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS);
        intent.putExtra(KeyguardManager.EXTRA_ALTERNATE_BUTTON_LABEL, "Use Google Account");
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(ConfirmLockPassword.class, intent);
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton).isNotNull();
        assertThat(secondaryButton.getText().toString()).isEqualTo("Use Google Account");

        secondaryButton.onClick(null);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(Shadows.shadowOf(activity).getResultCode())
                .isEqualTo(KeyguardManager.RESULT_ALTERNATE);
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_normalFlow_withShowCancelButton_showsCancel()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        Intent intent = new Intent();
        intent.putExtra(ConfirmDeviceCredentialBaseFragment.SHOW_CANCEL_BUTTON, true);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(ConfirmLockPassword.class, intent);
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton).isNotNull();
        assertThat(secondaryButton.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(secondaryButton.getText().toString())
                .isEqualTo(mContext.getString(R.string.cancel));

        secondaryButton.onClick(null);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(Shadows.shadowOf(activity).getResultCode())
                .isEqualTo(android.app.Activity.RESULT_CANCELED);
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_normalFlow_withAlternateButton_showsAlternateText()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        Intent intent = new Intent();
        intent.putExtra(ConfirmDeviceCredentialBaseFragment.SHOW_CANCEL_BUTTON, true);
        intent.putExtra(KeyguardManager.EXTRA_ALTERNATE_BUTTON_LABEL, "Custom Option");
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_ALLOW_ANY_USER, true);
        intent.putExtra(Intent.EXTRA_USER_ID, LockPatternUtils.USER_FRP);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.InternalActivity.class, intent);
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton).isNotNull();
        assertThat(secondaryButton.getText().toString()).isEqualTo("Custom Option");

        secondaryButton.onClick(null);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(Shadows.shadowOf(activity).getResultCode())
                .isEqualTo(KeyguardManager.RESULT_ALTERNATE);
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_FOOTER_BUTTONS_ON_PASSWORD_CONFIRM)
    public void secondaryButton_normalFlow_withoutShowCancelButton_hidesButton()
            throws Exception {
        TestUtils.setGlifExpressiveInPartnerConfigHelper();
        SettingsShadowResources.overrideResource(
                R.bool.config_show_footer_buttons_on_password_confirmation_screen, true);
        Intent intent = new Intent();
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(ConfirmLockPassword.class, intent);
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);

        com.google.android.setupcompat.template.FooterButton secondaryButton =
                fragment.mFooterBarMixin.getSecondaryButton();
        assertThat(secondaryButton).isNotNull();
        assertThat(secondaryButton.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void passwordEntry_hasAccessibilityClickAction() {
        ConfirmLockPassword activity = Robolectric.buildActivity(
                ConfirmLockPassword.class, new Intent()).setup().get();

        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        View.AccessibilityDelegate delegate = passwordEntry.getAccessibilityDelegate();
        assertThat(delegate).isNotNull();

        AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain();
        delegate.onInitializeAccessibilityNodeInfo(passwordEntry, info);
        boolean hasClickAction = false;
        for (AccessibilityNodeInfo.AccessibilityAction action : info.getActionList()) {
            if (action.getId() == AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK.getId()) {
                hasClickAction = true;
                assertThat(action.getLabel().toString()).isEqualTo(
                        mContext.getString(R.string.lockpassword_confirm_label));
                break;
            }
        }
        assertThat(hasClickAction).isTrue();
    }

    @Test
    public void passwordEntry_performAccessibilityAction_clickWithEmptyEntry_doesNotValidate() {
        ConfirmLockPassword activity = Robolectric.buildActivity(
                ConfirmLockPassword.class, new Intent()).setup().get();
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);

        passwordEntry.setText("");

        boolean result = passwordEntry.getAccessibilityDelegate().performAccessibilityAction(
                passwordEntry,
                AccessibilityNodeInfo.ACTION_CLICK,
                new Bundle());
        assertThat(result).isTrue();

        Object pendingLockCheck = ReflectionHelpers.getField(fragment, "mPendingLockCheck");
        assertThat(pendingLockCheck).isNull();
    }

    @Test
    public void passwordEntry_performAccessibilityAction_clickWithEntry_startsValidation() {
        ConfirmLockPassword activity = Robolectric.buildActivity(
                ConfirmLockPassword.class, new Intent()).setup().get();
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);

        passwordEntry.setText("1234");

        boolean result = passwordEntry.getAccessibilityDelegate().performAccessibilityAction(
                passwordEntry,
                AccessibilityNodeInfo.ACTION_CLICK,
                new Bundle());
        assertThat(result).isTrue();

        Object pendingLockCheck = ReflectionHelpers.getField(fragment, "mPendingLockCheck");
        assertThat(pendingLockCheck).isNotNull();
    }

    @Test
    public void handleNext_normalFlow_doesNotAttemptRemoteLockscreenValidation() {
        ConfirmLockPassword activity = Robolectric.buildActivity(
                ConfirmLockPassword.class, new Intent()).setup().get();
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);

        verifyNoInteractions(mRemoteLockscreenValidationClient);
    }

    @Test
    @Ignore("b/295325503")
    public void handleNext_remoteValidation_correctGuess_checkboxChecked() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ReflectionHelpers.setField(fragment,
                "mCredentialCheckResultTracker", mCredentialCheckResultTracker);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);
        verify(mRemoteLockscreenValidationClient)
                .validateLockscreenGuess(any(), mCallbackCaptor.capture());
        mCallbackCaptor.getValue().onSuccess(GUESS_VALID_RESULT);

        verify(mCredentialCheckResultTracker).setResult(
                eq(true), any(), eq(Duration.ZERO), eq(fragment.mEffectiveUserId));
        assertThat(mLockPatternUtils.isSecure(fragment.mEffectiveUserId)).isTrue();
        assertThat(fragment.mRemoteLockscreenValidationFragment.getLockscreenCredential()).isNull();
    }

    @Test
    @Ignore("b/295325503")
    public void handleNext_remoteValidation_correctGuess_checkboxUnchecked() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ReflectionHelpers.setField(fragment,
                "mCredentialCheckResultTracker", mCredentialCheckResultTracker);
        fragment.mCheckBox.setChecked(false);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);
        verify(mRemoteLockscreenValidationClient)
                .validateLockscreenGuess(any(), mCallbackCaptor.capture());
        mCallbackCaptor.getValue().onSuccess(GUESS_VALID_RESULT);

        verify(mCredentialCheckResultTracker).setResult(
                eq(true), any(), eq(Duration.ZERO), eq(fragment.mEffectiveUserId));
        assertThat(mLockPatternUtils.isSecure(fragment.mEffectiveUserId)).isFalse();
        assertThat(fragment.mRemoteLockscreenValidationFragment.getLockscreenCredential()).isNull();
    }

    @Test
    @Ignore("b/295325503")
    public void handleNext_remoteValidation_guessInvalid() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ReflectionHelpers.setField(fragment,
                "mCredentialCheckResultTracker", mCredentialCheckResultTracker);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);
        verify(mRemoteLockscreenValidationClient)
                .validateLockscreenGuess(any(), mCallbackCaptor.capture());
        mCallbackCaptor.getValue().onSuccess(GUESS_INVALID_RESULT);

        verify(mCredentialCheckResultTracker).setResult(
                eq(false), any(), eq(Duration.ZERO), eq(fragment.mEffectiveUserId));
        assertThat(mLockPatternUtils.isSecure(fragment.mEffectiveUserId)).isFalse();
    }

    @Test
    @Ignore("b/295325503")
    public void handleNext_remoteValidation_lockout() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ReflectionHelpers.setField(fragment,
                "mCredentialCheckResultTracker", mCredentialCheckResultTracker);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);
        verify(mRemoteLockscreenValidationClient)
                .validateLockscreenGuess(any(), mCallbackCaptor.capture());
        mCallbackCaptor.getValue().onSuccess(LOCKOUT_RESULT);

        verify(mCredentialCheckResultTracker).setResult(
                eq(false), any(), eq(TIMEOUT), eq(fragment.mEffectiveUserId));
        assertThat(mLockPatternUtils.isSecure(fragment.mEffectiveUserId)).isFalse();
    }

    @Test
    @Ignore("b/295325503")
    public void handleNext_remoteValidation_noRemainingAttempts_finishActivity() throws Exception {
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        ReflectionHelpers.setField(fragment,
                "mCredentialCheckResultTracker", mCredentialCheckResultTracker);
        ImeAwareEditText passwordEntry = activity.findViewById(R.id.password_entry);
        fragment.mRemoteLockscreenValidationClient = mRemoteLockscreenValidationClient;

        triggerHandleNext(fragment, passwordEntry);
        verify(mRemoteLockscreenValidationClient)
                .validateLockscreenGuess(any(), mCallbackCaptor.capture());
        mCallbackCaptor.getValue().onSuccess(NO_REMAINING_ATTEMPTS_RESULT);

        assertThat(activity.isFinishing()).isTrue();
        verify(mCredentialCheckResultTracker, never())
                .setResult(anyBoolean(), any(), any(), anyInt());
        assertThat(mLockPatternUtils.isSecure(fragment.mEffectiveUserId)).isFalse();
    }

    @Test
    public void onChosenLockSaveFinished_setsRedactionInterstitial() throws Exception {
        // This test verifies that the RedactionInterstitial is available. This is the screen
        // responsible for allowing the user to show sensitive lockscreen content. This
        // also allows the Settings tile for RedactionInterstitial to appear in the "anything else"
        // page during SUW.
        final ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        final ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        final Intent intent = new Intent();
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, 1L);

        fragment.onChosenLockSaveFinished(true, intent);

        final ComponentName componentName =
                new ComponentName(mContext, SetupRedactionInterstitial.class);
        final int isEnabled = mContext.getPackageManager()
                .getComponentEnabledSetting(componentName);

        assertThat(isEnabled).isEqualTo(COMPONENT_ENABLED_STATE_ENABLED);
    }

    @Test
    public void checkPasswordTransfer_hideCheckboxEnabled_checkboxIsGone() throws Exception {
        SettingsShadowResources.overrideResource(
                R.bool.config_disable_remote_lockscreen_transfer_checkbox, true);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        assertThat(fragment.mCheckBox.getVisibility()).isEqualTo(View.GONE);
        assertThat(fragment.mCheckBox.isChecked()).isFalse();
    }

    @Test
    public void checkPasswordTransfer_hideCheckboxDisabled_checkboxIsVisible() throws Exception {
        SettingsShadowResources.overrideResource(
                R.bool.config_disable_remote_lockscreen_transfer_checkbox, false);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PASSWORD, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        assertThat(fragment.mCheckBox.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(fragment.mCheckBox.isChecked()).isTrue();
    }

    @Test
    public void checkPinTransfer_hideCheckboxEnabled_checkboxIsGone() throws Exception {
        SettingsShadowResources.overrideResource(
                R.bool.config_disable_remote_lockscreen_transfer_checkbox, true);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        assertThat(fragment.mCheckBox.getVisibility()).isEqualTo(View.GONE);
        assertThat(fragment.mCheckBox.isChecked()).isFalse();
    }

    @Test
    public void checkPinTransfer_hideCheckboxDisabled_checkboxIsVisible() throws Exception {
        SettingsShadowResources.overrideResource(
                R.bool.config_disable_remote_lockscreen_transfer_checkbox, false);
        ConfirmDeviceCredentialBaseActivity activity =
                buildConfirmDeviceCredentialBaseActivity(
                        ConfirmLockPassword.class,
                        createRemoteLockscreenValidationIntent(
                                KeyguardManager.PIN, VALID_REMAINING_ATTEMPTS));
        ConfirmLockPasswordFragment fragment =
                (ConfirmLockPasswordFragment) getConfirmDeviceCredentialBaseFragment(activity);
        assertThat(fragment.mCheckBox.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(fragment.mCheckBox.isChecked()).isTrue();
    }

    private void triggerHandleNext(
            ConfirmLockPasswordFragment fragment, ImeAwareEditText passwordEntry) {
        passwordEntry.setText("Password");
        ReflectionHelpers.callInstanceMethod(fragment, "handleNext");
    }

}
