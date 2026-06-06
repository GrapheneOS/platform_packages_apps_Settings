/*
 * Copyright (C) 2018 The Android Open Source Project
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

package com.android.settings.biometrics.face;

import static android.app.Activity.RESULT_OK;
import static android.app.admin.DevicePolicyResources.Strings.Settings.FACE_SETTINGS_FOR_WORK_TITLE;

import static com.android.settings.Utils.SETTINGS_PACKAGE_NAME;
import static com.android.settings.Utils.isPrivateProfile;
import static com.android.settings.biometrics.BiometricEnrollBase.BIOMETRIC_AUTH_REQUEST;
import static com.android.settings.biometrics.BiometricEnrollBase.CHOOSE_LOCK_GENERIC_REQUEST;
import static com.android.settings.biometrics.BiometricEnrollBase.CONFIRM_REQUEST;
import static com.android.settings.biometrics.BiometricEnrollBase.ENROLL_REQUEST;
import static com.android.settings.biometrics.BiometricEnrollBase.EXTRA_KEY_CHALLENGE;
import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_FINISHED;
import static com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT;

import android.app.admin.DevicePolicyManager;
import android.app.admin.PolicyEnforcementInfo;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.Intent;
import android.content.res.ResourceId;
import android.hardware.face.FaceManager;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;
import android.widget.Button;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.Utils;
import com.android.settings.biometrics.BiometricEnrollBase;
import com.android.settings.biometrics.BiometricUtils;
import com.android.settings.biometrics.BiometricsOnboardingProto;
import com.android.settings.biometrics.GatekeeperPasswordProvider;
import com.android.settings.biometrics.IdentityCheckBiometricErrorDialog;
import com.android.settings.biometrics.metrics.BiometricsLogger;
import com.android.settings.core.SettingsBaseActivity;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.flags.Flags;
import com.android.settings.overlay.FeatureFactory;
import com.android.settings.password.ChooseLockGeneric;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settings.password.ConfirmDeviceCredentialActivity;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.RestrictedLockUtilsInternal;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.transition.SettingsTransitionHelper;
import com.android.settingslib.widget.LayoutPreference;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Settings screen for face authentication.
 */
@SearchIndexable
public class FaceSettings extends DashboardFragment {

    private static final String TAG = "FaceSettings";
    private static final String KEY_TOKEN = "hw_auth_token";
    private static final String KEY_CONFIRMING_PASSWORD = "confirming_password";
    private static final String KEY_RE_ENROLL_FACE = "re_enroll_face_unlock";
    private static final String KEY_BIOMETRICS_SUCCESSFULLY_AUTHENTICATED =
            "biometrics_successfully_authenticated";

    private static final String PREF_KEY_FACE_DESCRIPTION = "security_settings_face_description";
    private static final String PREF_KEY_DELETE_FACE_DATA =
            "security_settings_face_delete_faces_container";
    private static final String PREF_KEY_ENROLL_FACE_UNLOCK =
            "security_settings_face_enroll_faces_container";
    private static final String PREF_KEY_USE_FACE_TO_CATEGORY =
            "biometric_settings_use_face_to";
    private static final String PREF_KEY_FACE_ENROLLED_CATEGORY =
            "security_settings_face_enrolled_category";
    private static final String PREF_KEY_FACE_REMOVE =
            "security_settings_face_remove";
    private static final String PREF_KEY_FACE_ENROLL =
            "security_settings_face_enroll";
    public static final String SECURITY_SETTINGS_FACE_MANAGE_CATEGORY =
            "security_settings_face_manage_category";

    private static final int AUTO_ADD_FACE_REQUEST = 11;

    private UserManager mUserManager;
    private FaceManager mFaceManager;
    private DevicePolicyManager mDevicePolicyManager;
    private int mUserId;
    private int mSensorId = -1;
    private long mChallenge = 0;
    private byte[] mToken;
    private FaceSettingsAttentionPreferenceController mAttentionController;
    private FaceSettingsRemoveButtonPreferenceController mRemoveController;
    private FaceSettingsEnrollButtonPreferenceController mEnrollController;
    private FaceSettingsLockscreenBypassPreferenceController mLockscreenController;
    private List<AbstractPreferenceController> mControllers;

    private List<Preference> mTogglePreferences;
    private Preference mRemoveButton;
    private Preference mEnrollButton;
    private PreferenceCategory mFaceEnrolledCategory;
    private Preference mFaceRemoveButton;
    private Preference mFaceEnrollButton;
    private FaceFeatureProvider mFaceFeatureProvider;

    private boolean mConfirmingPassword;
    private boolean mBiometricsAuthenticationRequested;
    private long mGkPwHandle;
    private GatekeeperPasswordProvider mGatekeeperPasswordProvider;

    private final FaceSettingsRemoveButtonPreferenceController.Listener mRemovalListener = () -> {

        // Disable the toggles until the user re-enrolls
        for (Preference preference : mTogglePreferences) {
            preference.setEnabled(false);
        }

        // Hide the "remove" button and show the "set up face authentication" button.
        updateFaceAddAndRemovePreference(false);

        final BiometricsLogger logger = FeatureFactory.getFeatureFactory()
                .getBiometricsFeatureProvider().getBiometricsLogger();
        if (logger != null) {
            logger.logUnenrollmentSuccess(
                    BiometricsOnboardingProto.Modality.MODALITY_FACE_VALUE,
                    mUserId,
                    mFaceManager.getEnrolledFaces(mUserId).size());
        }
    };

    private final FaceSettingsEnrollButtonPreferenceController.Listener mEnrollListener = intent ->
            startActivityForResult(intent, ENROLL_REQUEST);

    /**
     * @param context
     * @return true if the Face hardware is detected.
     */
    public static boolean isFaceHardwareDetected(Context context) {
        FaceManager manager = Utils.getFaceManagerOrNull(context);
        boolean isHardwareDetected = false;
        if (manager == null) {
            Log.d(TAG, "FaceManager is null");
        } else {
            isHardwareDetected = manager.isHardwareDetected();
            Log.d(TAG, "FaceManager is not null. Hardware detected: " + isHardwareDetected);
        }
        return manager != null && isHardwareDetected;
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.FACE;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.security_settings_face;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putByteArray(KEY_TOKEN, mToken);
        outState.putBoolean(KEY_CONFIRMING_PASSWORD, mConfirmingPassword);
        if (Flags.faceSettingsCrashFix()) {
            outState.putLong("gk_pw_handle", mGkPwHandle);
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Context context = getPrefContext();
        if (!isFaceHardwareDetected(context)) {
            Log.w(TAG, "no faceManager, finish this");
            finish();
            return;
        }
        mGatekeeperPasswordProvider = new GatekeeperPasswordProvider(new LockPatternUtils(context));
        mUserManager = context.getSystemService(UserManager.class);
        mFaceManager = context.getSystemService(FaceManager.class);
        mDevicePolicyManager = context.getSystemService(DevicePolicyManager.class);

        final SettingsActivity activity = (SettingsActivity) requireActivity();
        final String callingPackage = activity.getInitialCallingPackage();
        if (callingPackage == null || !callingPackage.equals(activity.getPackageName())) {
            mUserId = UserHandle.myUserId();
        } else {
            // only allow these extras when called internally by Settings
            mToken = getIntent().getByteArrayExtra(KEY_TOKEN);
            mSensorId = getIntent().getIntExtra(BiometricEnrollBase.EXTRA_KEY_SENSOR_ID, -1);
            mChallenge = getIntent().getLongExtra(BiometricEnrollBase.EXTRA_KEY_CHALLENGE, 0L);
            mUserId = getIntent().getIntExtra(Intent.EXTRA_USER_ID, UserHandle.myUserId());
        }

        mFaceFeatureProvider = FeatureFactory.getFeatureFactory().getFaceFeatureProvider();

        if (mUserManager.getUserInfo(mUserId).isManagedProfile()) {
            getActivity().setTitle(
                    mDevicePolicyManager.getResources().getString(FACE_SETTINGS_FOR_WORK_TITLE,
                            () -> getActivity().getResources().getString(
                                    R.string.security_settings_face_profile_preference_title)));
        } else if (isPrivateProfile(mUserId, getContext())) {
            getActivity().setTitle(
                    getActivity().getResources().getString(
                    R.string.private_space_face_unlock_title));
        }

        mLockscreenController = Utils.isMultipleBiometricsSupported(context)
                ? use(BiometricLockscreenBypassPreferenceController.class)
                : use(FaceSettingsLockscreenBypassPreferenceController.class);
        mLockscreenController.setUserId(mUserId);

        final int descriptionResId = FeatureFactory.getFeatureFactory()
                .getFaceFeatureProvider().getFaceSettingsFeatureProvider()
                .getSettingPageDescription();
        if (ResourceId.isValid(descriptionResId)) {
            final Preference preference = findPreference(PREF_KEY_FACE_DESCRIPTION);
            preference.setTitle(descriptionResId);
            preference.setVisible(true);
        }

        final PreferenceCategory managePref =
                findPreference(SECURITY_SETTINGS_FACE_MANAGE_CATEGORY);
        Preference keyguardPref = findPreference(FaceSettingsKeyguardPreferenceController.KEY);
        Preference appPref = findPreference(FaceSettingsAppPreferenceController.KEY);
        Preference attentionPref = findPreference(FaceSettingsAttentionPreferenceController.KEY);
        Preference confirmPref = findPreference(FaceSettingsConfirmPreferenceController.KEY);
        Preference bypassPref =
                findPreference(mLockscreenController.getPreferenceKey());
        mTogglePreferences = new ArrayList<>(
                Arrays.asList(keyguardPref, appPref, attentionPref, confirmPref, bypassPref));

        if (Flags.biometricsOnboardingEducation()) {
            if (use(FaceSettingsKeyguardUnlockPreferenceController.class) != null) {
                Preference unlockKeyguard = findPreference(
                        use(FaceSettingsKeyguardUnlockPreferenceController.class)
                                .getPreferenceKey());
                mTogglePreferences.add(unlockKeyguard);
            }
            if (use(FaceSettingsAppsPreferenceController.class) != null) {
                Preference appsPref = findPreference(
                        use(FaceSettingsAppsPreferenceController.class).getPreferenceKey());
                mTogglePreferences.add(appsPref);
            }
        }

        if (isDisabledByAdmin()) {
            managePref.setTitle(getString(
                    com.android.settingslib.widget.restricted.R.string.disabled_by_admin));
        } else {
            managePref.setTitle(R.string.security_settings_face_settings_preferences_category);
        }

        mRemoveButton = findPreference(FaceSettingsRemoveButtonPreferenceController.KEY);
        mEnrollButton = findPreference(FaceSettingsEnrollButtonPreferenceController.KEY);

        if (Flags.biometricsOnboardingEducation()) {
            mFaceEnrolledCategory = findPreference(PREF_KEY_FACE_ENROLLED_CATEGORY);
            mFaceRemoveButton = findPreference(PREF_KEY_FACE_REMOVE);
            mFaceRemoveButton.setIcon(R.drawable.ic_face);
            mFaceRemoveButton.setOnPreferenceClickListener(
                    use(FaceSettingsRemoveButtonPreferenceController.class));
            mFaceEnrollButton = findPreference(PREF_KEY_FACE_ENROLL);
            mFaceEnrollButton.setIcon(R.drawable.ic_add_24dp);
            mFaceEnrollButton.setOnPreferenceClickListener(
                    use(FaceSettingsEnrollButtonPreferenceController.class));
        }

        final boolean hasEnrolled = mFaceManager.hasEnrolledTemplates(mUserId);
        updateFaceAddAndRemovePreference(hasEnrolled);

        // There is no better way to do this :/
        for (AbstractPreferenceController controller : mControllers) {
            if (controller instanceof FaceSettingsPreferenceController) {
                ((FaceSettingsPreferenceController) controller).setUserId(mUserId);
            } else if (controller instanceof FaceSettingsEnrollButtonPreferenceController) {
                ((FaceSettingsEnrollButtonPreferenceController) controller).setUserId(mUserId);
            } else if (controller instanceof FaceSettingsFooterPreferenceController) {
                ((FaceSettingsFooterPreferenceController) controller).setUserId(mUserId);
            }
        }
        mRemoveController.setUserId(mUserId);

        // Don't show keyguard controller for work and private profile settings.
        if (mUserManager.isManagedProfile(mUserId)
                || mUserManager.getUserInfo(mUserId).isPrivateProfile()) {
            removePreference(FaceSettingsKeyguardPreferenceController.KEY);
            removePreference(mLockscreenController.getPreferenceKey());
        }

        if (savedInstanceState != null) {
            mToken = savedInstanceState.getByteArray(KEY_TOKEN);
            mConfirmingPassword = savedInstanceState.getBoolean(KEY_CONFIRMING_PASSWORD);
            if (Flags.faceSettingsCrashFix()) {
                mGkPwHandle = savedInstanceState.getLong("gk_pw_handle");
            }
        }

        if (Flags.biometricsOnboardingEducation()) {
            final PreferenceCategory category =
                    findPreference(PREF_KEY_USE_FACE_TO_CATEGORY);
            category.setVisible(true);
            use(FaceSettingsKeyguardUnlockPreferenceController.class).setUserId(mUserId);
            use(FaceSettingsKeyguardUnlockPreferenceController.class)
                    .displayPreference(getPreferenceScreen());
            use(FaceSettingsAppsPreferenceController.class).setUserId(mUserId);
            use(FaceSettingsAppsPreferenceController.class)
                    .displayPreference(getPreferenceScreen());
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        final boolean hasEnrolled = mFaceManager.hasEnrolledTemplates(mUserId);
        updateFaceAddAndRemovePreference(hasEnrolled);

        // When the user has face id registered but failed enrolling in device lock state,
        // lead users directly to the confirm deletion dialog in Face Unlock settings.
        if (hasEnrolled) {
            final boolean isReEnrollFaceUnlock = getIntent().getBooleanExtra(
                    FaceSettings.KEY_RE_ENROLL_FACE, false);
            if (isReEnrollFaceUnlock) {
                if (Flags.biometricsOnboardingEducation()) {
                    if (mFaceRemoveButton.isEnabled()) {
                        mRemoveController.onPreferenceClick(mFaceRemoveButton);
                    }
                } else {
                    final Button removeBtn = ((LayoutPreference) mRemoveButton).findViewById(
                            R.id.security_settings_face_settings_remove_button);
                    if (removeBtn != null && removeBtn.isEnabled()) {
                        mRemoveController.onClick(removeBtn);
                    }
                }
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if (mToken == null && !mConfirmingPassword) {
            final ChooseLockSettingsHelper.Builder builder =
                    new ChooseLockSettingsHelper.Builder(getActivity(), this);
            final boolean launched = builder.setRequestCode(CONFIRM_REQUEST)
                    .setTitle(getString(R.string.security_settings_face_preference_title))
                    .setRequestGatekeeperPasswordHandle(true)
                    .setUserId(mUserId)
                    .setForegroundOnly(true)
                    .setReturnCredentials(true)
                    .show();

            mConfirmingPassword = true;
            if (!launched) {
                final Intent intent = new Intent();
                intent.setClassName(SETTINGS_PACKAGE_NAME, ChooseLockGeneric.class.getName());
                intent.putExtra(ChooseLockGeneric.ChooseLockGenericFragment.HIDE_INSECURE_OPTIONS,
                        true);
                intent.putExtra(Intent.EXTRA_USER_ID, mUserId);
                intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_REQUEST_GK_PW_HANDLE, true);
                intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_FOR_FINGERPRINT, true);
                startActivityForResult(intent, CHOOSE_LOCK_GENERIC_REQUEST);
            }
        } else {
            mAttentionController.setToken(mToken);
            mEnrollController.setToken(mToken);
        }

        if (!mFaceFeatureProvider.isAttentionSupported(getContext())) {
            removePreference(FaceSettingsAttentionPreferenceController.KEY);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == CONFIRM_REQUEST || requestCode == CHOOSE_LOCK_GENERIC_REQUEST) {
            if (mToken == null && !BiometricUtils.containsGatekeeperPasswordHandle(data)) {
                Log.e(TAG, "No credential");
                finish();
            }
            if (resultCode == RESULT_FINISHED || resultCode == RESULT_OK) {
                if (Flags.faceSettingsCrashFix()) {
                    mGkPwHandle = GatekeeperPasswordProvider.getGatekeeperPasswordHandle(data);
                    final Utils.BiometricStatus biometricAuthStatus =
                            Utils.requestBiometricAuthenticationForMandatoryBiometrics(
                                    getActivity(),
                                    mBiometricsAuthenticationRequested,
                                    mUserId);
                    if (biometricAuthStatus != Utils.BiometricStatus.NOT_ACTIVE) {
                        Utils.launchBiometricPromptForMandatoryBiometrics(this,
                                BIOMETRIC_AUTH_REQUEST,
                                mUserId, true /* hideBackground */);
                    } else {
                        enrollFaceIfNeeded();
                    }
                } else {
                    final Utils.BiometricStatus biometricAuthStatus =
                            Utils.requestBiometricAuthenticationForMandatoryBiometrics(
                                    getActivity(),
                                    mBiometricsAuthenticationRequested,
                                    mUserId);
                    if (biometricAuthStatus != Utils.BiometricStatus.NOT_ACTIVE) {
                        Utils.launchBiometricPromptForMandatoryBiometrics(this,
                                BIOMETRIC_AUTH_REQUEST,
                                mUserId, true /* hideBackground */);
                    } else {
                        enrollFaceIfNeeded(data);
                    }
                }
            }
        } else if (requestCode == ENROLL_REQUEST) {
            if (resultCode == RESULT_TIMEOUT) {
                setResult(resultCode, data);
                finish();
            }
        } else if (requestCode == BIOMETRIC_AUTH_REQUEST) {
            mBiometricsAuthenticationRequested = false;
            if (Flags.faceSettingsCrashFix() && resultCode == RESULT_OK) {
                enrollFaceIfNeeded();
            } else if (resultCode != RESULT_OK) {
                if (resultCode == ConfirmDeviceCredentialActivity.BIOMETRIC_LOCKOUT_ERROR_RESULT) {
                    IdentityCheckBiometricErrorDialog
                            .showBiometricErrorDialogAndFinishActivityOnDismiss(getActivity(),
                                    Utils.BiometricStatus.LOCKOUT);
                } else {
                    finish();
                }
            }
        } else if (requestCode == AUTO_ADD_FACE_REQUEST) {
            if (mToken == null && data != null) {
                mToken = data.getByteArrayExtra(
                        ChooseLockSettingsHelper.EXTRA_KEY_CHALLENGE_TOKEN);
            }
            if (mToken == null) {
                Log.w(TAG, "Add face, null token");
                finish();
                return;
            }

            if (mChallenge == -1L && data != null) {
                mChallenge = data.getLongExtra(EXTRA_KEY_CHALLENGE, -1L);
            }
            if (mChallenge == -1L) {
                Log.w(TAG, "Add face, invalid challenge");
                finish();
                return;
            }

            if (mSensorId == -1 && data != null) {
                mSensorId = data.getIntExtra(BiometricEnrollBase.EXTRA_KEY_SENSOR_ID, -1);
            }
            if (mSensorId == -1) {
                Log.w(TAG, "Add face, invalid sensor id");
                finish();
                return;
            }

            final boolean hasEnrolled = mFaceManager.hasEnrolledTemplates(mUserId);
            updateFaceAddAndRemovePreference(hasEnrolled);
        }
    }

    private void enrollFaceIfNeeded(Intent data) {
        final boolean hasEnrolled = mFaceManager.hasEnrolledTemplates(mUserId);
        if (hasEnrolled) {
            updateFaceAddAndRemovePreference(true);
            mFaceManager.generateChallenge(mUserId, (sensorId, userId, challenge) -> {
                mToken = BiometricUtils.requestGatekeeperHat(getPrefContext(), data,
                        mUserId,
                        challenge);
                mSensorId = sensorId;
                mChallenge = challenge;
                BiometricUtils.removeGatekeeperPasswordHandle(getPrefContext(), data);
                mAttentionController.setToken(mToken);
                mEnrollController.setToken(mToken);
                mConfirmingPassword = false;
            });
        } else {
            if (!GatekeeperPasswordProvider.containsGatekeeperPasswordHandle(data)) {
                Log.d(TAG, "Data null or GK PW missing");
                finish();
            }
            Intent intent = new Intent();
            intent.setClassName(SETTINGS_PACKAGE_NAME, FaceEnroll.class.getName());
            intent.putExtra(SettingsBaseActivity.EXTRA_PAGE_TRANSITION_TYPE,
                    SettingsTransitionHelper.TransitionType.TRANSITION_SLIDE);

            intent.putExtra(Intent.EXTRA_USER_ID, mUserId);
            final Long gkPwHandle = GatekeeperPasswordProvider.getGatekeeperPasswordHandle(data);
            if (gkPwHandle != null) {
                intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE,
                        gkPwHandle.longValue());
            } else {
                intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_CHALLENGE_TOKEN, mToken);
                intent.putExtra(BiometricEnrollBase.EXTRA_KEY_CHALLENGE, mChallenge);
            }
            startActivityForResult(intent, AUTO_ADD_FACE_REQUEST);
        }
    }

    private void enrollFaceIfNeeded() {
        final boolean hasEnrolled = mFaceManager.hasEnrolledTemplates(mUserId);
        if (hasEnrolled) {
            updateFaceAddAndRemovePreference(true);
            mFaceManager.generateChallenge(mUserId, (sensorId, userId, challenge) -> {
                mToken = mGatekeeperPasswordProvider.requestGatekeeperHat(mGkPwHandle,
                        challenge, mUserId);
                mSensorId = sensorId;
                mChallenge = challenge;
                mGatekeeperPasswordProvider.removeGatekeeperPasswordHandle(mGkPwHandle);
                mGkPwHandle = 0L;
                mAttentionController.setToken(mToken);
                mEnrollController.setToken(mToken);
                mConfirmingPassword = false;
            });
        } else {
            if (mGkPwHandle == 0L) {
                Log.d(TAG, "GK PW handle missing");
                finish();
            }
            Intent intent = new Intent();
            intent.setClassName(SETTINGS_PACKAGE_NAME, FaceEnroll.class.getName());
            intent.putExtra(SettingsBaseActivity.EXTRA_PAGE_TRANSITION_TYPE,
                    SettingsTransitionHelper.TransitionType.TRANSITION_SLIDE);
            intent.putExtra(Intent.EXTRA_USER_ID, mUserId);
            intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, mGkPwHandle);
            mGkPwHandle = 0L;
            startActivityForResult(intent, AUTO_ADD_FACE_REQUEST);
        }
    }

    @Override
    public void onStop() {
        super.onStop();

        if (!mEnrollController.isClicked() && !getActivity().isChangingConfigurations()
                && !mConfirmingPassword) {
            // Revoke challenge and finish
            if (mToken != null) {
                mFaceManager.revokeChallenge(mSensorId, mUserId, mChallenge);
                mToken = null;
            }
            // Let parent "Face & Fingerprint Unlock" can use this error code to close itself.
            setResult(RESULT_TIMEOUT);
            finish();
        }
    }

    @Override
    public int getHelpResource() {
        return R.string.help_url_face;
    }

    @Override
    protected List<AbstractPreferenceController> createPreferenceControllers(Context context) {
        if (!isFaceHardwareDetected(context)) {
            return null;
        }
        mControllers = buildPreferenceControllers(context);
        // There's no great way of doing this right now :/
        for (AbstractPreferenceController controller : mControllers) {
            if (controller instanceof FaceSettingsAttentionPreferenceController) {
                mAttentionController = (FaceSettingsAttentionPreferenceController) controller;
            } else if (controller instanceof FaceSettingsRemoveButtonPreferenceController) {
                mRemoveController = (FaceSettingsRemoveButtonPreferenceController) controller;
                mRemoveController.setListener(mRemovalListener);
                mRemoveController.setActivity((SettingsActivity) getActivity());
            } else if (controller instanceof FaceSettingsEnrollButtonPreferenceController) {
                mEnrollController = (FaceSettingsEnrollButtonPreferenceController) controller;
                mEnrollController.setListener(mEnrollListener);
            }
        }

        return mControllers;
    }

    private void updateFaceAddAndRemovePreference(boolean hasEnrolled) {
        if (Flags.biometricsOnboardingEducation()) {
            mFaceEnrolledCategory.setVisible(true);
            mFaceRemoveButton.setVisible(hasEnrolled);
            mFaceEnrollButton.setVisible(!hasEnrolled);
        } else {
            mEnrollButton.setVisible(!hasEnrolled);
            mRemoveButton.setVisible(hasEnrolled);
        }
    }

    private boolean isDisabledByAdmin() {
        if (android.app.admin.flags.Flags.policyTransparencyRefactorEnabled()
                && android.app.admin.flags.Flags.setKeyguardDisabledFeaturesCoexistence()) {
            PolicyEnforcementInfo info =
                    RestrictedLockUtilsInternal.getEnforcingAdminsForKeyguardFeatures(getContext(),
                            DevicePolicyManager.KEYGUARD_DISABLE_FACE, mUserId);
            return info != null && info.getMostImportantEnforcingAdmin() != null;
        }
        return RestrictedLockUtilsInternal.checkIfKeyguardFeaturesDisabled(
                getContext(), DevicePolicyManager.KEYGUARD_DISABLE_FACE, mUserId) != null;
    }

    private static List<AbstractPreferenceController> buildPreferenceControllers(Context context) {
        final List<AbstractPreferenceController> controllers = new ArrayList<>();
        controllers.add(new FaceSettingsKeyguardPreferenceController(context));
        controllers.add(new FaceSettingsAppPreferenceController(context));
        controllers.add(new FaceSettingsAttentionPreferenceController(context));
        controllers.add(new FaceSettingsRemoveButtonPreferenceController(context));
        controllers.add(new FaceSettingsConfirmPreferenceController(context));
        controllers.add(new FaceSettingsEnrollButtonPreferenceController(context));
        controllers.add(new FaceSettingsFooterPreferenceController(context));
        return controllers;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.security_settings_face) {

                @Override
                public List<AbstractPreferenceController> createPreferenceControllers(
                        Context context) {
                    if (isFaceHardwareDetected(context)) {
                        return buildPreferenceControllers(context);
                    } else {
                        return null;
                    }
                }

                @Override
                protected boolean isPageSearchEnabled(Context context) {
                    if (isFaceHardwareDetected(context)) {
                        return hasEnrolledBiometrics(context);
                    }

                    return false;
                }

                @Override
                public List<String> getNonIndexableKeys(Context context) {
                    final List<String> keys = super.getNonIndexableKeys(context);
                    final boolean isFaceHardwareDetected = isFaceHardwareDetected(context);
                    Log.d(TAG, "Get non indexable keys. isFaceHardwareDetected: "
                            + isFaceHardwareDetected + ", size:" + keys.size());
                    if (isFaceHardwareDetected) {
                        final boolean hasEnrolled = hasEnrolledBiometrics(context);
                        keys.add(hasEnrolled ? PREF_KEY_ENROLL_FACE_UNLOCK
                                : PREF_KEY_DELETE_FACE_DATA);
                    }

                    if (!isAttentionSupported(context)) {
                        keys.add(FaceSettingsAttentionPreferenceController.KEY);
                    }

                    return keys;
                }

                private boolean isAttentionSupported(Context context) {
                    FaceFeatureProvider featureProvider =
                            FeatureFactory.getFeatureFactory().getFaceFeatureProvider();
                    return featureProvider.isAttentionSupported(context);
                }

                private boolean hasEnrolledBiometrics(Context context) {
                    final FaceManager faceManager = Utils.getFaceManagerOrNull(context);
                    if (faceManager != null) {
                        return faceManager.hasEnrolledTemplates(UserHandle.myUserId());
                    }
                    return false;
                }
            };
}
