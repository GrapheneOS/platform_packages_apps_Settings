package com.android.settings.biometrics.fingerprint;

import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT;

import android.app.Activity;
import android.app.Dialog;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.Intent;
import android.ext.settings.PinScramblingSettings;
import android.os.Bundle;
import android.os.UserHandle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;

import com.android.internal.widget.LockPatternUtils;
import com.android.internal.widget.LockscreenCredential;
import com.android.settings.R;
import com.android.settings.core.SubSettingLauncher;
import com.android.settings.core.instrumentation.InstrumentedDialogFragment;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.ext.AbstractTogglePrefController;
import com.android.settings.ext.BoolSettingPrefController;
import com.android.settings.overlay.FeatureFactory;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settingslib.core.AbstractPreferenceController;

import java.util.List;

/**
 * Settings of the biometric second factor PIN of a user: setting, changing and deleting it, and
 * its PIN layout options. Changing the PIN requires the primary credential, which is passed by
 * FingerprintSettings if it has it, or confirmed here otherwise.
 */
public class BiometricSecondFactorPinSettings extends DashboardFragment {
    private static final String TAG = "BiometricSecondFactorPinSettings";

    private static final String KEY_SET_PIN = "set_pin";
    private static final String KEY_DELETE_PIN = "delete_pin";
    private static final String KEY_PIN_OPTIONS = "pin_options";
    private static final String KEY_SCRAMBLE_PIN_LAYOUT = "scramble_pin_layout";
    private static final String KEY_ENHANCED_PIN_PRIVACY = "enhanced_pin_privacy";

    private static final int CONFIRM_REQUEST = 1;
    private static final int SET_PIN_REQUEST = 2;

    private LockPatternUtils mLockPatternUtils;
    private int mUserId;
    private CredentialState mCredentialState;

    /** Keep the confirmed credential across rotation without putting it in saved state. */
    public static class CredentialState extends ViewModel {
        @Nullable private LockscreenCredential password;
        private boolean launchedActivity;

        @Override
        protected void onCleared() {
            if (password != null) {
                password.zeroize();
            }
        }
    }

    /**
     * Launches this page for a result from {@code caller}.
     *
     * @param userPassword the primary credential of the user if it was just confirmed
     */
    static void launch(@NonNull Fragment caller, int requestCode, int userId,
            @Nullable LockscreenCredential userPassword) {
        final Bundle args = new Bundle();
        args.putInt(Intent.EXTRA_USER_ID, userId);
        args.putParcelable(ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD, userPassword);
        new SubSettingLauncher(caller.requireContext())
                .setDestination(BiometricSecondFactorPinSettings.class.getName())
                .setSourceMetricsCategory(SettingsEnums.FINGERPRINT)
                .setTitleRes(R.string.biometric_second_factor_pin_title)
                .setArguments(args)
                .setResultListener(caller, requestCode)
                .launch();
    }

    /**
     * Sets or deletes ({@code pin} is None) the biometric second factor PIN of a user and shows an
     * error if that fails. Takes ownership of the credentials.
     *
     * @param autoConfirm whether the PIN is auto-confirmed, see
     *     LockPatternUtils#isBiometricSecondFactorPinAutoConfirmPossible
     * @return whether the PIN was changed
     */
    static boolean setPin(@NonNull Context context, @NonNull LockscreenCredential pin,
            @NonNull LockscreenCredential userPassword, boolean autoConfirm, int userId) {
        final Context appContext = context.getApplicationContext();
        final LockPatternUtils lockPatternUtils = FeatureFactory.getFeatureFactory()
                .getSecurityFeatureProvider().getLockPatternUtils(appContext);

        boolean result = false;
        try (pin; userPassword) {
            result = lockPatternUtils.setBiometricSecondFactorPin(pin, userPassword, autoConfirm,
                    userId);
        } catch (RuntimeException e) {
            Log.e(TAG, "failed to change the biometric second factor PIN", e);
        }
        if (!result) {
            Toast.makeText(appContext, R.string.biometric_second_factor_pin_change_failed,
                    Toast.LENGTH_LONG).show();
        }
        return result;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        // Used by createPreferenceControllers().
        mUserId = requireArguments().getInt(Intent.EXTRA_USER_ID);
        mLockPatternUtils = FeatureFactory.getFeatureFactory().getSecurityFeatureProvider()
                .getLockPatternUtils(context);
        super.onAttach(context);
    }

    @Override
    protected List<AbstractPreferenceController> createPreferenceControllers(Context context) {
        return List.of(
                new BoolSettingPrefController(context, KEY_SCRAMBLE_PIN_LAYOUT,
                        PinScramblingSettings.SECONDARY_PIN,
                        UserHandle.of(mUserId)),
                new AbstractTogglePrefController(context, KEY_ENHANCED_PIN_PRIVACY) {
                    @Override
                    public int getAvailabilityStatus() {
                        return AVAILABLE;
                    }

                    @Override
                    public boolean isChecked() {
                        return mLockPatternUtils.isBiometricSecondFactorPinEnhancedPrivacyEnabled(
                                mUserId);
                    }

                    @Override
                    public boolean setChecked(boolean isChecked) {
                        mLockPatternUtils.setBiometricSecondFactorPinEnhancedPrivacyEnabled(
                                isChecked, mUserId);
                        return true;
                    }
                });
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        // A change made after the list is created, e.g. by onResume(), is animated.
        updatePreferences();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mCredentialState = new ViewModelProvider(this).get(CredentialState.class);
        final Bundle args = requireArguments();
        if (savedInstanceState == null) {
            mCredentialState.password = args.getParcelable(
                    ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD, LockscreenCredential.class);
        }
        args.remove(ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD);
        if (mCredentialState.password == null && !mCredentialState.launchedActivity) {
            if (savedInstanceState != null) {
                // Process death lost the authentication session, including any pending child.
                setResult(RESULT_TIMEOUT);
                finish();
                return;
            }
            mCredentialState.launchedActivity = new ChooseLockSettingsHelper.Builder(
                    requireActivity(), this)
                    .setRequestCode(CONFIRM_REQUEST)
                    .setUserId(mUserId)
                    .setReturnCredentials(true)
                    .setForegroundOnly(true)
                    .show();
            if (!mCredentialState.launchedActivity) {
                finish();
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updatePreferences();
    }

    private void updatePreferences() {
        final boolean enabled = mLockPatternUtils.isBiometricSecondFactorEnabled(mUserId);
        findPreference(KEY_SET_PIN).setTitle(enabled
                ? R.string.biometric_second_factor_pin_change_title
                : R.string.biometric_second_factor_pin_set_title);
        findPreference(KEY_DELETE_PIN).setVisible(enabled);
        findPreference(KEY_PIN_OPTIONS).setVisible(enabled);
    }

    @Override
    public void onStop() {
        super.onStop();
        // Like FingerprintSettings, finish in the background, which drops the primary credential
        // and makes FingerprintSettings finish too.
        Activity activity = requireActivity();
        if (!mCredentialState.launchedActivity && !activity.isChangingConfigurations()
                && !activity.isFinishing()) {
            setResult(RESULT_TIMEOUT);
            finish();
        }
    }

    @Override
    public boolean onPreferenceTreeClick(Preference preference) {
        final String key = preference.getKey();
        final boolean isPinAction = KEY_SET_PIN.equals(key) || KEY_DELETE_PIN.equals(key);
        // This page can be shown briefly before the primary credential is confirmed.
        if (isPinAction && mCredentialState.password == null) {
            return true;
        }
        if (KEY_SET_PIN.equals(key)) {
            mCredentialState.launchedActivity = true;
            startActivityForResult(BiometricSecondFactorPinSetupActivity.createIntent(
                    requireContext(), mUserId, mCredentialState.password), SET_PIN_REQUEST);
            return true;
        }
        if (KEY_DELETE_PIN.equals(key)) {
            new DeletePinDialogFragment().show(getChildFragmentManager(),
                    DeletePinDialogFragment.TAG);
            return true;
        }
        return super.onPreferenceTreeClick(preference);
    }

    private void deletePin() {
        setPin(requireContext(), LockscreenCredential.createNone(),
                mCredentialState.password.duplicate(), false /* autoConfirm */, mUserId);
        updatePreferences();
    }

    /** Confirms deleting the PIN. */
    public static class DeletePinDialogFragment extends InstrumentedDialogFragment {
        static final String TAG = "DeletePinDialog";

        @NonNull
        @Override
        public Dialog onCreateDialog(Bundle savedInstanceState) {
            return new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.biometric_second_factor_pin_delete_dialog_title)
                    .setMessage(R.string.biometric_second_factor_pin_delete_dialog_message)
                    .setPositiveButton(R.string.delete, (dialog, which) ->
                            ((BiometricSecondFactorPinSettings) requireParentFragment())
                                    .deletePin())
                    .setNegativeButton(R.string.cancel, null)
                    .create();
        }

        @Override
        public int getMetricsCategory() {
            return METRICS_CATEGORY_UNKNOWN;
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        mCredentialState.launchedActivity = false;
        if (requestCode == CONFIRM_REQUEST) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                mCredentialState.password = data.getParcelableExtra(
                        ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD, LockscreenCredential.class);
            }
            if (mCredentialState.password == null) {
                if (data != null && data.getBooleanExtra(
                        ChooseLockSettingsHelper.EXTRA_KEY_FOREGROUND_ONLY_STOPPED, false)) {
                    // The confirmation went to the background, so finish FingerprintSettings too,
                    // like for a timeout. Otherwise the user cancelled it, which returns there.
                    setResult(RESULT_TIMEOUT);
                }
                finish();
            }
        } else if (requestCode == SET_PIN_REQUEST && resultCode == RESULT_TIMEOUT) {
            setResult(RESULT_TIMEOUT);
            finish();
        }
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.biometric_second_factor_pin_settings;
    }

    @Override
    public int getMetricsCategory() {
        return METRICS_CATEGORY_UNKNOWN;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }
}
