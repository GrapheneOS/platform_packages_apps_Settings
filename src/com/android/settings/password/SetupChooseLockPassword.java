/*
 * Copyright (C) 2014 The Android Open Source Project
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

import static com.android.internal.widget.LockPatternUtils.CREDENTIAL_TYPE_PASSWORD;
import static com.android.internal.widget.LockPatternUtils.CREDENTIAL_TYPE_PIN;
import static com.android.settings.password.SetupSkipDialog.RESULT_SKIP;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.Button;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.android.settings.R;
import com.android.settings.SetupRedactionInterstitial;
import com.android.settings.password.ChooseLockTypeDialogFragment.OnLockTypeSelectedListener;
import com.android.settings.password.LockSettingsOnboardingProto.OnboardingAction;
import com.android.settingslib.widget.theme.R.style;

import com.google.android.material.button.MaterialButton;
import com.google.android.setupcompat.util.WizardManagerHelper;
import com.google.android.setupdesign.util.ThemeHelper;

import java.util.List;

/**
 * Setup Wizard's version of ChooseLockPassword screen. It inherits the logic and basic structure
 * from ChooseLockPassword class, and should remain similar to that behaviorally. This class should
 * only overload base methods for minor theme and behavior differences specific to Setup Wizard.
 * Other changes should be done to ChooseLockPassword class instead and let this class inherit
 * those changes.
 */
public class SetupChooseLockPassword extends ChooseLockPassword {

    private static final String TAG = "SetupChooseLockPassword";

    public static Intent modifyIntentForSetup(
            Context context,
            Intent chooseLockPasswordIntent) {
        chooseLockPasswordIntent.setClass(context, SetupChooseLockPassword.class);
        chooseLockPasswordIntent.putExtra(EXTRA_PREFS_SHOW_BUTTON_BAR, false);
        chooseLockPasswordIntent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_USE_EXPRESSIVE_STYLE,
                ThemeHelper.shouldApplyGlifExpressiveStyle(context));
        return chooseLockPasswordIntent;
    }

    @Override
    protected boolean isValidFragment(String fragmentName) {
        return SetupChooseLockPasswordFragment.class.getName().equals(fragmentName);
    }

    @Override
    /* package */ Class<? extends Fragment> getFragmentClass() {
        return SetupChooseLockPasswordFragment.class;
    }

    @Override
    protected void onCreate(Bundle savedInstance) {
        super.onCreate(savedInstance);
        findViewById(R.id.content_parent).setFitsSystemWindows(false);
    }

    public static class SetupChooseLockPasswordFragment extends ChooseLockPasswordFragment
            implements OnLockTypeSelectedListener {

        private static final String TAG_SKIP_SCREEN_LOCK_DIALOG = "skip_screen_lock_dialog";

        @Nullable
        private Button mOptionsButton;
        private boolean mLeftButtonIsSkip;

        @Override
        public void onViewCreated(View view, Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            final Activity activity = getActivity();
            ChooseLockGenericController chooseLockGenericController =
                    new ChooseLockGenericController.Builder(activity, mUserId)
                    .setHideInsecureScreenLockTypes(true)
                    .build();
            List<ScreenLockType> options = chooseLockGenericController
                    .getVisibleAndEnabledScreenLockTypes();
            boolean showOptionsButton = activity.getIntent().getBooleanExtra(
                    ChooseLockGeneric.ChooseLockGenericFragment.EXTRA_SHOW_OPTIONS_BUTTON, false);
            if (options.isEmpty()) {
                Log.w(TAG, "Visible screen lock types is empty!");
            }

            boolean shouldShowButton = showOptionsButton;
            if (PasswordUtils.shouldSkipLockSelectionDialog(activity)) {
                shouldShowButton &= (options.size() >= 2);
            } else {
                shouldShowButton &= (!options.isEmpty());
            }

            if (shouldShowButton) {
                final boolean isExpressiveStyle = ThemeHelper.shouldApplyGlifExpressiveStyle(
                        getContext());
                if (isExpressiveStyle) {
                    mOptionsButton = new MaterialButton(new ContextThemeWrapper(getActivity(),
                            style.SettingslibTextButtonStyle_Expressive));
                } else {
                    mOptionsButton = new Button(new ContextThemeWrapper(getActivity(),
                            com.google.android.setupdesign.R.style.SudGlifButton_Tertiary));
                }
                mOptionsButton.setId(R.id.screen_lock_options);
                PasswordUtils.setupScreenLockOptionsButton(getActivity(), view, mOptionsButton,
                        isExpressiveStyle);
                mOptionsButton.setVisibility(View.VISIBLE);

                ScreenLockType currentLockType = mIsAlphaMode
                        ? ScreenLockType.PASSWORD
                        : ScreenLockType.PIN;
                boolean useBinarySwitch = PasswordUtils.shouldSkipLockSelectionDialog(activity)
                        && options.size() == 2;
                ScreenLockType otherLockType = useBinarySwitch
                        ? PasswordUtils.getOtherScreenLockType(options, currentLockType)
                        : null;

                if (otherLockType != null) {
                    mOptionsButton.setText(PasswordUtils.getBinarySwitchButtonLabel(otherLockType));
                    mOptionsButton.setOnClickListener((btn) -> {
                        onLockTypeSelected(otherLockType);
                    });
                } else {
                    mOptionsButton.setOnClickListener((btn) -> {
                        addOnboardingAction(
                                    OnboardingAction.ACTION_SCREEN_LOCK_OPTION_DIALOG_SHOWN_VALUE);
                        ChooseLockTypeDialogFragment.newInstance(mUserId)
                                .show(getChildFragmentManager(), TAG_SKIP_SCREEN_LOCK_DIALOG);
                    });
                }
            }
        }

        @Override
        protected void onSkipOrClearButtonClick(View view) {
            if (mLeftButtonIsSkip) {
                if (shouldHideSkipButton()) {
                    throw new IllegalStateException("skip button pressed despite being hidden");
                }
                addOnboardingAction(OnboardingAction.ACTION_SKIP_VALUE);
                final Intent intent = getActivity().getIntent();
                final boolean frpSupported = intent
                        .getBooleanExtra(SetupSkipDialog.EXTRA_FRP_SUPPORTED, false);
                final boolean forFingerprint = intent
                        .getBooleanExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_FINGERPRINT, false);
                final boolean forFace = intent
                        .getBooleanExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_FACE, false);
                final boolean forBiometrics = intent
                        .getBooleanExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_BIOMETRICS, false);
                final boolean isExpressiveStyle = intent
                        .getBooleanExtra(ChooseLockSettingsHelper.EXTRA_KEY_USE_EXPRESSIVE_STYLE,
                                false);
                final SetupSkipDialog dialog = SetupSkipDialog.newInstance(
                        mIsAlphaMode ? CREDENTIAL_TYPE_PASSWORD : CREDENTIAL_TYPE_PIN,
                        frpSupported,
                        forFingerprint,
                        forFace,
                        forBiometrics,
                        WizardManagerHelper.isAnySetupWizard(intent),
                        isExpressiveStyle);

                dialog.setOnButtonClickListener(new SetupSkipDialog.OnButtonClickListener() {
                    @Override
                    public void onPositiveButtonClicked() {
                        addOnboardingAction(OnboardingAction.ACTION_SKIP_DIALOG_SKIP_VALUE);
                        requireActivity().setResult(
                                RESULT_SKIP,
                                mOnboardingHelper != null
                                        ? mOnboardingHelper.intentWithOnBoardingEvent()
                                        : null);
                        requireActivity().finish();
                    }

                    @Override
                    public void onNegativeButtonClicked() {
                        addOnboardingAction(OnboardingAction.ACTION_SKIP_DIALOG_CANCEL_VALUE);
                    }
                });

                ConfirmDeviceCredentialUtils.hideImeImmediately(
                        getActivity().getWindow().getDecorView());

                dialog.show(getFragmentManager());
                return;
            }
            super.onSkipOrClearButtonClick(view);
        }

        @Override
        protected Intent getRedactionInterstitialIntent(Context context) {
            // Setup wizard's redaction interstitial is deferred to optional step. Enable that
            // optional step if the lock screen was set up.
            SetupRedactionInterstitial.setEnabled(context, true);
            return null;
        }

        @Override
        public void onLockTypeSelected(ScreenLockType lock) {
            if (ScreenLockType.PATTERN == lock) {
                addOnboardingAction(OnboardingAction.ACTION_CHOOSE_LOCK_PATTERN_VALUE);
            } else if (ScreenLockType.PIN == lock) {
                addOnboardingAction(OnboardingAction.ACTION_CHOOSE_LOCK_PIN_VALUE);
            } else if (ScreenLockType.PASSWORD == lock) {
                addOnboardingAction(OnboardingAction.ACTION_CHOOSE_LOCK_PASSWORD_VALUE);
            }

            ScreenLockType currentLockType = mIsAlphaMode ?
                    ScreenLockType.PASSWORD : ScreenLockType.PIN;
            if (lock == currentLockType) {
                return;
            }

            if (mOnboardingHelper != null) {
                mOnboardingHelper.addScreenInfoToEvent();
            }
            startChooseLockActivity(lock, getActivity(), mOnboardingHelper);
        }

        @Override
        public void onDialogCanceled() {
            addOnboardingAction(
                    OnboardingAction.ACTION_SCREEN_LOCK_OPTION_DIALOG_CANCEL_VALUE);
        }

        @Override
        protected int getStageType() {
            // Return TYPE_NONE to make generic lock screen launch in Setup wizard flow before
            // fingerprint and face setup.
            return Stage.TYPE_NONE;
        }

        @Override
        protected void updateUi() {
            super.updateUi();

            // Show the skip button during SUW but not during Settings > Biometric Enrollment
            if (mUiStage == Stage.Introduction) {
                mSkipOrClearButton.setText(getActivity(), R.string.skip_label);
                mLeftButtonIsSkip = true;
            } else {
                mSkipOrClearButton.setText(getActivity(), R.string.lockpassword_clear_label);
                mLeftButtonIsSkip = false;
            }

            // Hide the secondary button if LSKF enforcement is applied and it's in skip state
            if (shouldHideSkipButton()) {
                mSkipOrClearButton.setVisibility(mLeftButtonIsSkip ? View.GONE : View.VISIBLE);
            }

            if (mOptionsButton != null) {
                mOptionsButton.setVisibility(
                        mUiStage == Stage.Introduction ? View.VISIBLE : View.GONE);
            }

            // Visibility of auto pin confirm opt-in/out option should always be invisible.
            if (mAutoPinConfirmOption != null) {
                mAutoPinConfirmOption.setVisibility(View.GONE);
                mAutoConfirmSecurityMessage.setVisibility(View.GONE);
            }
        }

        private boolean shouldHideSkipButton() {
            return getResources().getBoolean(R.bool.config_hide_skip_security_options_in_suw);
        }
    }
}
