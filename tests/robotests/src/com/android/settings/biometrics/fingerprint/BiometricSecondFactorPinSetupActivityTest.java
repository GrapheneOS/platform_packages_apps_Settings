package com.android.settings.biometrics.fingerprint;

import static android.view.WindowManager.LayoutParams.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS;

import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assume.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;

import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.internal.widget.LockscreenCredential;
import com.android.settings.R;
import com.android.settings.testutils.FakeFeatureFactory;

import com.google.android.setupcompat.template.FooterBarMixin;
import com.google.android.setupdesign.GlifLayout;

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

@RunWith(RobolectricTestRunner.class)
public class BiometricSecondFactorPinSetupActivityTest {
    private static final int USER_ID = 10;

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Mock
    private LockPatternUtils mLockPatternUtils;

    private ActivityController<BiometricSecondFactorPinSetupActivity> mController;
    private BiometricSecondFactorPinSetupActivity mActivity;

    @Before
    public void setUp() {
        final FakeFeatureFactory featureFactory = FakeFeatureFactory.setupForTest();
        when(featureFactory.securityFeatureProvider.getLockPatternUtils(any()))
                .thenReturn(mLockPatternUtils);

        final Intent intent = BiometricSecondFactorPinSetupActivity.createIntent(
                ApplicationProvider.getApplicationContext(), USER_ID,
                LockscreenCredential.createPin("1234"));
        mController = Robolectric.buildActivity(BiometricSecondFactorPinSetupActivity.class,
                intent).setup();
        mActivity = mController.get();
    }

    @Test
    public void started_hidesNonSystemOverlayWindows() {
        assertThat(mActivity.getWindow().getAttributes().privateFlags
                & SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS)
                .isEqualTo(SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS);
    }

    @Test
    public void save_pinTooShort_showsErrorAndDoesNotSave() {
        enterPins(mActivity, "123", "123");
        clickSave(mActivity);

        final EditText pinEntry = mActivity.findViewById(R.id.pin_entry);
        assertThat(pinEntry.getError()).isNotNull();
        verify(mLockPatternUtils, never()).setBiometricSecondFactorPin(any(), any(), anyBoolean(),
                anyInt());
        assertThat(mActivity.isFinishing()).isFalse();
    }

    @Test
    public void save_confirmationDoesNotMatch_showsErrorAndDoesNotSave() {
        enterPins(mActivity, "123456", "123457");
        clickSave(mActivity);

        final EditText pinConfirmation = mActivity.findViewById(R.id.pin_confirmation);
        assertThat(pinConfirmation.getError().toString())
                .isEqualTo(mActivity.getString(R.string.lockpassword_confirm_pins_dont_match));
        final EditText pinEntry = mActivity.findViewById(R.id.pin_entry);
        assertThat(pinEntry.getError()).isNull();
        verify(mLockPatternUtils, never()).setBiometricSecondFactorPin(any(), any(), anyBoolean(),
                anyInt());
        assertThat(mActivity.isFinishing()).isFalse();
    }

    @Test
    public void save_success_finishesWithResultOk() {
        final LockscreenCredential[] savedPin = new LockscreenCredential[1];
        final LockscreenCredential[] userPassword = new LockscreenCredential[1];
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenAnswer(invocation -> {
                    // the credentials are zeroized after the call
                    savedPin[0] = ((LockscreenCredential) invocation.getArgument(0)).duplicate();
                    userPassword[0] =
                            ((LockscreenCredential) invocation.getArgument(1)).duplicate();
                    return true;
                });

        enterPins(mActivity, "123456", "123456");
        clickSave(mActivity);

        verify(mLockPatternUtils).setBiometricSecondFactorPin(any(), any(),
                eq(false) /* autoConfirm */, eq(USER_ID));
        assertThat(savedPin[0]).isEqualTo(LockscreenCredential.createPin("123456"));
        assertThat(userPassword[0]).isEqualTo(LockscreenCredential.createPin("1234"));
        assertThat(mActivity.isFinishing()).isTrue();
        assertThat(shadowOf(mActivity).getResultCode()).isEqualTo(Activity.RESULT_OK);
    }

    @Test
    public void save_failure_finishesWithResultCanceled() {
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenReturn(false);

        enterPins(mActivity, "123456", "123456");
        clickSave(mActivity);

        assertThat(mActivity.isFinishing()).isTrue();
        assertThat(shadowOf(mActivity).getResultCode()).isEqualTo(Activity.RESULT_CANCELED);
    }

    @Test
    public void autoConfirm_onlyOfferedForPinThatIsLongEnough() {
        assumeTrue(LockPatternUtils.BIOMETRIC_SECOND_FACTOR_PIN_AUTO_CONFIRM_UI_ENABLED);
        final CheckBox autoConfirm = mActivity.findViewById(R.id.auto_confirm);
        final View securityMessage = mActivity.findViewById(R.id.auto_confirm_security_message);
        assertThat(autoConfirm.getVisibility()).isEqualTo(View.GONE);
        assertThat(securityMessage.getVisibility()).isEqualTo(View.GONE);

        enterPins(mActivity, "12345", "");
        assertThat(autoConfirm.getVisibility()).isEqualTo(View.GONE);
        assertThat(securityMessage.getVisibility()).isEqualTo(View.GONE);

        enterPins(mActivity, "123456", "");
        assertThat(autoConfirm.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(securityMessage.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(autoConfirm.isChecked()).isFalse();

        // It doesn't stay enabled for a PIN that it's no longer offered for.
        autoConfirm.setChecked(true);
        enterPins(mActivity, "12345", "");
        assertThat(autoConfirm.getVisibility()).isEqualTo(View.GONE);
        assertThat(autoConfirm.isChecked()).isFalse();
    }

    @Test
    public void save_autoConfirmEnabled_savesPinWithAutoConfirm() {
        assumeTrue(LockPatternUtils.BIOMETRIC_SECOND_FACTOR_PIN_AUTO_CONFIRM_UI_ENABLED);
        when(mLockPatternUtils.setBiometricSecondFactorPin(any(), any(), anyBoolean(), anyInt()))
                .thenReturn(true);

        enterPins(mActivity, "123456", "123456");
        ((CheckBox) mActivity.findViewById(R.id.auto_confirm)).setChecked(true);
        clickSave(mActivity);

        verify(mLockPatternUtils).setBiometricSecondFactorPin(any(), any(),
                eq(true) /* autoConfirm */, eq(USER_ID));
        assertThat(shadowOf(mActivity).getResultCode()).isEqualTo(Activity.RESULT_OK);
    }

    @Test
    public void cancel_finishes() {
        getFooterBar(mActivity).getSecondaryButtonView().performClick();

        assertThat(mActivity.isFinishing()).isTrue();
        assertThat(shadowOf(mActivity).getResultCode()).isEqualTo(Activity.RESULT_CANCELED);
    }

    @Test
    public void stoppedInBackground_finishesWithTimeout() {
        mController.pause().stop();

        assertThat(mActivity.isFinishing()).isTrue();
        assertThat(shadowOf(mActivity).getResultCode()).isEqualTo(RESULT_TIMEOUT);
    }

    private static void enterPins(Activity activity, String pin, String confirmation) {
        ((EditText) activity.findViewById(R.id.pin_entry)).setText(pin);
        ((EditText) activity.findViewById(R.id.pin_confirmation)).setText(confirmation);
    }

    private static void clickSave(Activity activity) {
        getFooterBar(activity).getPrimaryButtonView().performClick();
    }

    private static FooterBarMixin getFooterBar(Activity activity) {
        final GlifLayout layout = activity.findViewById(R.id.glif_layout);
        return layout.getMixin(FooterBarMixin.class);
    }
}
