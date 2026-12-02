package com.android.settings.biometrics.fingerprint;

import static android.app.admin.DevicePolicyManager.PASSWORD_COMPLEXITY_NONE;

import static com.android.internal.widget.LockPatternUtils.CREDENTIAL_TYPE_NONE;
import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT;

import android.app.admin.PasswordMetrics;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.UserHandle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;

import com.android.internal.widget.LockPatternUtils;
import com.android.internal.widget.LockscreenCredential;
import com.android.internal.widget.PasswordValidationError;
import com.android.settings.R;
import com.android.settings.SetupWizardUtils;
import com.android.settings.password.ChooseLockPassword.ChooseLockPasswordFragment.PasswordValidationErrorConverter;
import com.android.settings.password.ChooseLockPassword.ChooseLockPasswordFragment.ProfileType;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settingslib.core.lifecycle.HideNonSystemOverlayMixin;

import com.google.android.setupcompat.template.FooterBarMixin;
import com.google.android.setupcompat.template.FooterButton;
import com.google.android.setupdesign.GlifLayout;
import com.google.android.setupdesign.util.ThemeHelper;

import java.util.List;
import java.util.Objects;

/**
 * Sets the biometric second factor PIN of a user, which is entered twice. Saving it requires the
 * primary credential of the user, which the caller has confirmed.
 */
public class BiometricSecondFactorPinSetupActivity extends FragmentActivity {

    private int mUserId;
    private LockscreenCredential mUserPassword;
    private EditText mPinEntry;
    private EditText mPinConfirmation;
    private CheckBox mAutoConfirm;
    private View mAutoConfirmSecurityMessage;
    /** Whether the auto-confirm option has to be scrolled to once it has been laid out. */
    private boolean mRevealAutoConfirm;
    private FooterButton mSaveButton;

    static Intent createIntent(@NonNull Context context, int userId,
            @NonNull LockscreenCredential userPassword) {
        return new Intent(context, BiometricSecondFactorPinSetupActivity.class)
                .putExtra(Intent.EXTRA_USER_ID, userId)
                .putExtra(ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD,
                        Objects.requireNonNull(userPassword));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(SetupWizardUtils.getTheme(this, getIntent()));
        ThemeHelper.trySetDynamicColor(this);
        super.onCreate(savedInstanceState);
        // Like the other Settings pages, including the one that sets the primary PIN, don't let
        // apps draw over the PIN entry.
        getLifecycle().addObserver(new HideNonSystemOverlayMixin(this));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.biometric_second_factor_pin_setup);

        mUserId = getIntent().getIntExtra(Intent.EXTRA_USER_ID, UserHandle.myUserId());
        mUserPassword = Objects.requireNonNull(getIntent().getParcelableExtra(
                ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD, LockscreenCredential.class));

        final GlifLayout layout = requireViewById(R.id.glif_layout);
        layout.setHeaderText(R.string.biometric_second_factor_pin_setup_title);
        layout.setDescriptionText(R.string.biometric_second_factor_pin_description);
        final FooterBarMixin footerBar = layout.getMixin(FooterBarMixin.class);
        footerBar.setSecondaryButton(new FooterButton.Builder(this)
                .setText(R.string.cancel)
                .setListener(v -> finish())
                .setButtonType(FooterButton.ButtonType.CANCEL)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Secondary)
                .build());
        footerBar.setPrimaryButton(new FooterButton.Builder(this)
                .setText(R.string.save)
                .setListener(v -> save())
                .setButtonType(FooterButton.ButtonType.DONE)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Primary)
                .build());
        mSaveButton = footerBar.getPrimaryButton();

        mPinEntry = requireViewById(R.id.pin_entry);
        mPinConfirmation = requireViewById(R.id.pin_confirmation);
        mPinConfirmation.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            save();
            return true;
        });

        mAutoConfirm = requireViewById(R.id.auto_confirm);
        mAutoConfirmSecurityMessage = requireViewById(R.id.auto_confirm_security_message);
        mAutoConfirm.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop,
                oldRight, oldBottom) -> {
            if (mRevealAutoConfirm) {
                mRevealAutoConfirm = false;
                v.post(() -> v.requestRectangleOnScreen(
                        new Rect(0, 0, v.getWidth(), v.getHeight())));
            }
        });
        mPinEntry.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                updateAutoConfirmOption();
            }
        });
        updateAutoConfirmOption();
    }

    /**
     * Offers to auto-confirm the PIN that's being entered if that's possible for it. The option
     * is never shown when LockPatternUtils#BIOMETRIC_SECOND_FACTOR_PIN_AUTO_CONFIRM_UI_ENABLED is
     * off.
     */
    private void updateAutoConfirmOption() {
        final boolean possible = LockPatternUtils.isBiometricSecondFactorPinAutoConfirmPossible(
                mPinEntry.length());
        if (possible && mAutoConfirm.getVisibility() != View.VISIBLE) {
            // It appears below the PIN while that's being entered, where the keyboard or the end
            // of the screen may hide it.
            mRevealAutoConfirm = true;
        }
        mAutoConfirm.setVisibility(possible ? View.VISIBLE : View.GONE);
        mAutoConfirmSecurityMessage.setVisibility(possible ? View.VISIBLE : View.GONE);
        if (!possible) {
            mAutoConfirm.setChecked(false);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Like FingerprintSettings, finish in the background, which makes the pages that hold the
        // primary credential finish too.
        if (!isChangingConfigurations() && !isFinishing()) {
            setResult(RESULT_TIMEOUT);
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            mUserPassword.zeroize();
        }
    }

    private void save() {
        final LockscreenCredential pin = LockscreenCredential.createPin(mPinEntry.getText());
        final List<PasswordValidationError> errors = PasswordMetrics.validateCredential(
                new PasswordMetrics(CREDENTIAL_TYPE_NONE), PASSWORD_COMPLEXITY_NONE, pin);
        if (!errors.isEmpty()) {
            pin.zeroize();
            showError(mPinEntry, String.join("\n", new PasswordValidationErrorConverter(this,
                    false /* isAlphaMode */, ProfileType.None, errors)
                    .convertErrorCodeToMessages()));
            return;
        }
        try (LockscreenCredential confirmation =
                LockscreenCredential.createPin(mPinConfirmation.getText())) {
            if (!pin.equals(confirmation)) {
                pin.zeroize();
                showError(mPinConfirmation, getText(R.string.lockpassword_confirm_pins_dont_match));
                return;
            }
        }

        mPinEntry.setEnabled(false);
        mPinConfirmation.setEnabled(false);
        mAutoConfirm.setEnabled(false);
        mSaveButton.setEnabled(false);

        boolean success = BiometricSecondFactorPinSettings.setPin(this, pin,
                mUserPassword.duplicate(), mAutoConfirm.isChecked(), mUserId);
        setResult(success ? RESULT_OK : RESULT_CANCELED);
        finish();
    }

    private static void showError(EditText editText, CharSequence error) {
        editText.setError(error);
        editText.requestFocus();
    }
}
