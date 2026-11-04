package com.android.settings.biometrics.fingerprint;

import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.os.UserHandle;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentFactory;
import androidx.fragment.app.testing.FragmentScenario;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.internal.widget.LockscreenCredential;
import com.android.settings.R;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settings.password.ConfirmLockPassword;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settings.testutils.shadow.ShadowUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowAlertDialogCompat.class,
        // for confirming the primary credential
        ShadowLockPatternUtils.class,
        ShadowUserManager.class,
        ShadowUtils.class,
})
public class BiometricSecondFactorPinSettingsTest {
    private static final int USER_ID = UserHandle.myUserId();
    private static final String KEY_SET_PIN = "set_pin";
    private static final String KEY_DELETE_PIN = "delete_pin";
    // BiometricSecondFactorPinSettings.CONFIRM_REQUEST
    private static final int CONFIRM_REQUEST = 1;

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Mock
    private LockPatternUtils mLockPatternUtils;

    private FragmentScenario<BiometricSecondFactorPinSettings> mScenario;
    private boolean mIsPinSet = true;

    @Before
    public void setUp() {
        final FakeFeatureFactory featureFactory = FakeFeatureFactory.setupForTest();
        when(featureFactory.securityFeatureProvider.getLockPatternUtils(any()))
                .thenReturn(mLockPatternUtils);
        when(mLockPatternUtils.isBiometricSecondFactorEnabled(USER_ID))
                .thenAnswer(invocation -> mIsPinSet);
    }

    @After
    public void tearDown() {
        if (mScenario != null) {
            mScenario.close();
        }
        ShadowLockPatternUtils.reset();
        // Not reset between tests otherwise, and some of them check that no dialog was shown.
        ShadowAlertDialogCompat.reset();
    }

    @Test
    public void launch_withUserPassword_doesNotConfirmIt() {
        launch(LockscreenCredential.createPin("1234"));

        mScenario.onFragment(fragment -> {
            assertThat(shadowOf(fragment.requireActivity()).getNextStartedActivity()).isNull();
            assertThat(fragment.requireActivity().isFinishing()).isFalse();
        });
    }

    @Test
    public void launch_withoutUserPassword_confirmsIt() {
        launchWithoutUserPassword();

        mScenario.onFragment(fragment -> {
            final Intent intent = shadowOf(fragment.requireActivity()).getNextStartedActivity();
            assertThat(intent.getComponent().getClassName())
                    .isEqualTo(ConfirmLockPassword.InternalActivity.class.getName());
            assertThat(intent.getBooleanExtra(
                    ChooseLockSettingsHelper.EXTRA_KEY_RETURN_CREDENTIALS, false)).isTrue();
            assertThat(intent.getBooleanExtra(
                    ChooseLockSettingsHelper.EXTRA_KEY_FOREGROUND_ONLY, false)).isTrue();
            assertThat(intent.getIntExtra(Intent.EXTRA_USER_ID, -1)).isEqualTo(USER_ID);
            assertThat(fragment.requireActivity().isFinishing()).isFalse();
        });
    }

    @Test
    public void launch_withoutUserPassword_noScreenLock_finishes() {
        // ShadowLockPatternUtils has no screen lock by default
        launch(null);

        mScenario.onFragment(fragment ->
                assertThat(fragment.requireActivity().isFinishing()).isTrue());
    }

    @Test
    public void pinActions_beforeUserPasswordIsConfirmed_areIgnored() {
        launchWithoutUserPassword();

        mScenario.onFragment(fragment -> {
            // drop the confirmation
            shadowOf(fragment.requireActivity()).getNextStartedActivity();
            fragment.onPreferenceTreeClick(fragment.findPreference(KEY_SET_PIN));
            fragment.onPreferenceTreeClick(fragment.findPreference(KEY_DELETE_PIN));
        });
        shadowOf(Looper.getMainLooper()).idle();

        mScenario.onFragment(fragment ->
                assertThat(shadowOf(fragment.requireActivity()).getNextStartedActivity()).isNull());
        assertThat(ShadowAlertDialogCompat.getLatestAlertDialog()).isNull();
    }

    @Test
    public void confirmed_usesConfirmedUserPassword() {
        final LockscreenCredential[] userPassword = new LockscreenCredential[1];
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenAnswer(invocation -> {
                    // the credentials are zeroized after the call
                    userPassword[0] =
                            ((LockscreenCredential) invocation.getArgument(1)).duplicate();
                    return true;
                });
        launchWithoutUserPassword();
        mScenario.onFragment(fragment -> {
            fragment.onActivityResult(CONFIRM_REQUEST, Activity.RESULT_OK, new Intent().putExtra(
                    ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD,
                    LockscreenCredential.createPin("1234")));

            assertThat(fragment.requireActivity().isFinishing()).isFalse();
        });

        confirmDeletePin();

        assertThat(userPassword[0]).isEqualTo(LockscreenCredential.createPin("1234"));
    }

    @Test
    public void confirmCancelledByUser_returnsToFingerprintSettings() {
        launchWithoutUserPassword();

        mScenario.onFragment(fragment -> {
            fragment.onActivityResult(CONFIRM_REQUEST, Activity.RESULT_CANCELED, null);

            assertThat(fragment.requireActivity().isFinishing()).isTrue();
            assertThat(shadowOf(fragment.requireActivity()).getResultCode())
                    .isEqualTo(Activity.RESULT_CANCELED);
        });
    }

    @Test
    public void confirmStoppedInBackground_finishesFingerprintSettingsToo() {
        launchWithoutUserPassword();

        mScenario.onFragment(fragment -> {
            fragment.onActivityResult(CONFIRM_REQUEST, Activity.RESULT_CANCELED,
                    new Intent().putExtra(
                            ChooseLockSettingsHelper.EXTRA_KEY_FOREGROUND_ONLY_STOPPED, true));

            assertThat(fragment.requireActivity().isFinishing()).isTrue();
            assertThat(shadowOf(fragment.requireActivity()).getResultCode())
                    .isEqualTo(RESULT_TIMEOUT);
        });
    }

    @Test
    public void recreated_keepsUserPasswordWithoutConfirmingItAgain() {
        final LockscreenCredential[] userPassword = new LockscreenCredential[1];
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenAnswer(invocation -> {
                    // the credentials are zeroized after the call
                    userPassword[0] =
                            ((LockscreenCredential) invocation.getArgument(1)).duplicate();
                    return true;
                });
        launch(LockscreenCredential.createPin("1234"));

        mScenario.recreate();

        mScenario.onFragment(fragment -> {
            assertThat(shadowOf(fragment.requireActivity()).getNextStartedActivity()).isNull();
            assertThat(fragment.requireActivity().isFinishing()).isFalse();
        });
        confirmDeletePin();
        assertThat(userPassword[0]).isEqualTo(LockscreenCredential.createPin("1234"));
    }

    @Test
    public void stoppedInBackground_finishesFingerprintSettingsToo() {
        launch(LockscreenCredential.createPin("1234"));
        final Activity[] activity = new Activity[1];
        mScenario.onFragment(fragment -> activity[0] = fragment.requireActivity());

        mScenario.moveToState(Lifecycle.State.CREATED);

        assertThat(activity[0].isFinishing()).isTrue();
        assertThat(shadowOf(activity[0]).getResultCode()).isEqualTo(RESULT_TIMEOUT);
    }

    @Test
    public void stoppedWhileFinishing_returnsToFingerprintSettings() {
        launch(LockscreenCredential.createPin("1234"));
        final Activity[] activity = new Activity[1];
        mScenario.onFragment(fragment -> activity[0] = fragment.requireActivity());

        // e.g. Back
        activity[0].finish();
        mScenario.moveToState(Lifecycle.State.CREATED);

        assertThat(shadowOf(activity[0]).getResultCode()).isEqualTo(Activity.RESULT_CANCELED);
    }

    @Test
    public void setPin_launchesSetupActivity() {
        launch(LockscreenCredential.createPin("1234"));

        mScenario.onFragment(fragment -> {
            fragment.onPreferenceTreeClick(fragment.findPreference(KEY_SET_PIN));

            final Intent intent = shadowOf(fragment.requireActivity()).getNextStartedActivity();
            assertThat(intent.getComponent().getClassName())
                    .isEqualTo(BiometricSecondFactorPinSetupActivity.class.getName());
            assertThat(intent.getIntExtra(Intent.EXTRA_USER_ID, -1)).isEqualTo(USER_ID);
            assertThat(intent.getParcelableExtra(ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD,
                    LockscreenCredential.class)).isEqualTo(LockscreenCredential.createPin("1234"));
        });
    }

    @Test
    public void deletePin_confirmed_deletesPinAndUpdatesPreferences() {
        final boolean[] pinIsNone = {false};
        final LockscreenCredential[] userPassword = new LockscreenCredential[1];
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenAnswer(invocation -> {
                    // the credentials are zeroized after the call
                    pinIsNone[0] = ((LockscreenCredential) invocation.getArgument(0)).isNone();
                    userPassword[0] =
                            ((LockscreenCredential) invocation.getArgument(1)).duplicate();
                    mIsPinSet = false;
                    return true;
                });
        launch(LockscreenCredential.createPin("1234"));
        mScenario.onFragment(fragment -> {
            assertThat(fragment.findPreference(KEY_DELETE_PIN).isVisible()).isTrue();
            assertThat(fragment.findPreference(KEY_SET_PIN).getTitle().toString()).isEqualTo(
                    fragment.getString(R.string.biometric_second_factor_pin_change_title));
        });

        confirmDeletePin();

        verify(mLockPatternUtils).setBiometricSecondFactorPin(any(), any(),
                eq(false) /* autoConfirm */, eq(USER_ID));
        assertThat(pinIsNone[0]).isTrue();
        assertThat(userPassword[0]).isEqualTo(LockscreenCredential.createPin("1234"));
        mScenario.onFragment(fragment -> {
            assertThat(fragment.findPreference(KEY_DELETE_PIN).isVisible()).isFalse();
            assertThat(fragment.findPreference(KEY_SET_PIN).getTitle().toString()).isEqualTo(
                    fragment.getString(R.string.biometric_second_factor_pin_set_title));
        });
    }

    @Test
    public void deletePin_failure_showsErrorAndKeepsPreferences() {
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenReturn(false);
        launch(LockscreenCredential.createPin("1234"));

        confirmDeletePin();

        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(
                ApplicationProvider.getApplicationContext().getString(
                        R.string.biometric_second_factor_pin_change_failed));
        mScenario.onFragment(fragment ->
                assertThat(fragment.findPreference(KEY_DELETE_PIN).isVisible()).isTrue());
    }

    @Test
    public void deletePin_notConfirmed_doesNotDeletePin() {
        launch(LockscreenCredential.createPin("1234"));

        mScenario.onFragment(fragment ->
                fragment.onPreferenceTreeClick(fragment.findPreference(KEY_DELETE_PIN)));
        shadowOf(Looper.getMainLooper()).idle();
        ShadowAlertDialogCompat.getLatestAlertDialog()
                .getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        verify(mLockPatternUtils, never()).setBiometricSecondFactorPin(any(), any(), anyBoolean(),
                anyInt());
        mScenario.onFragment(fragment ->
                assertThat(fragment.findPreference(KEY_DELETE_PIN).isVisible()).isTrue());
    }

    private void launch(@Nullable LockscreenCredential userPassword) {
        final Bundle args = new Bundle();
        args.putInt(Intent.EXTRA_USER_ID, USER_ID);
        args.putParcelable(ChooseLockSettingsHelper.EXTRA_KEY_PASSWORD, userPassword);
        mScenario = FragmentScenario.launch(BiometricSecondFactorPinSettings.class, args,
                R.style.Theme_SubSettings, (FragmentFactory) null);
    }

    /** Launches the page without the primary credential, which makes it confirm it. */
    private void launchWithoutUserPassword() {
        ShadowLockPatternUtils.setKeyguardStoredPasswordQuality(
                DevicePolicyManager.PASSWORD_QUALITY_NUMERIC);
        launch(null);
    }

    private void confirmDeletePin() {
        mScenario.onFragment(fragment ->
                fragment.onPreferenceTreeClick(fragment.findPreference(KEY_DELETE_PIN)));
        shadowOf(Looper.getMainLooper()).idle();
        ShadowAlertDialogCompat.getLatestAlertDialog()
                .getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }
}
