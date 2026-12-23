package com.android.settings.users;

import static com.android.settings.users.UserDetailsSettings.EXTRA_USER_ID;

import android.app.Activity;
import android.app.Dialog;
import android.app.KeyguardManager;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.Intent;
import android.content.pm.UserInfo;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.core.SubSettingLauncher;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.Utils;

import java.util.Map;

public class UserDisablePermissionsSettings extends SettingsPreferenceFragment
        implements Preference.OnPreferenceChangeListener {

    private static final String TAG = "UserDisablePermissions";

    private static final String KEY_INTRO = "user_disable_permissions_intro";
    private static final String KEY_DISABLE_MICROPHONE = "disable_microphone";
    private static final Map<String, String> RESTRICTIONS_BY_PREFERENCE_KEY = Map.of(
            "disable_camera", UserManager.DISALLOW_CAMERA_PERMANENTLY,
            "disable_location", UserManager.DISALLOW_LOCATION_PERMANENTLY,
            KEY_DISABLE_MICROPHONE, UserManager.DISALLOW_MICROPHONE_PERMANENTLY);

    private static final String STATE_PENDING_PREFERENCE_KEY = "pending_preference_key";
    private static final int DIALOG_CONFIRM_DISABLE = 1;

    private UserManager mUserManager;
    private UserInfo mTargetUser;
    private ActivityResultLauncher<Intent> mCredentialConfirmationLauncher;
    @Nullable
    private String mPendingPreferenceKey;

    static void launch(Preference preference, int userId) {
        Bundle extras = preference.getExtras();
        extras.putInt(EXTRA_USER_ID, userId);

        new SubSettingLauncher(preference.getContext())
                .setDestination(UserDisablePermissionsSettings.class.getName())
                .setSourceMetricsCategory(extras.getInt(DashboardFragment.CATEGORY,
                        SettingsEnums.PAGE_UNKNOWN))
                .setTitleText(preference.getTitle())
                .setArguments(extras)
                .launch();
    }

    static boolean isAvailable(UserManager userManager, @Nullable UserInfo targetUser) {
        return userManager.isAdminUser()
                && targetUser != null
                && targetUser.id != UserHandle.USER_SYSTEM
                && targetUser.isFull()
                && !targetUser.isMain()
                && !targetUser.isGuest();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context context = requireContext();
        mUserManager = context.getSystemService(UserManager.class);
        Bundle arguments = getArguments();
        int userId = arguments != null
                ? arguments.getInt(EXTRA_USER_ID, UserHandle.USER_NULL) : UserHandle.USER_NULL;
        mTargetUser = userId != UserHandle.USER_NULL ? mUserManager.getUserInfo(userId) : null;
        if (!isAvailable(mUserManager, mTargetUser)) {
            Log.w(TAG, "Permissions can't be disabled for user " + userId);
            mTargetUser = null;
            finish();
            return;
        }

        if (savedInstanceState != null) {
            mPendingPreferenceKey = savedInstanceState.getString(STATE_PENDING_PREFERENCE_KEY);
        }
        mCredentialConfirmationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        disablePendingPermission();
                    } else {
                        mPendingPreferenceKey = null;
                    }
                });

        addPreferencesFromResource(R.xml.user_disable_permissions);
        findPreference(KEY_INTRO).setTitle(
                getString(R.string.user_disable_permissions_intro, mTargetUser.name));
        for (String preferenceKey : RESTRICTIONS_BY_PREFERENCE_KEY.keySet()) {
            Preference preference = findPreference(preferenceKey);
            preference.setOnPreferenceChangeListener(this);
            // The shared blocked sensor icons are tinted with an attribute this theme doesn't set
            preference.getIcon().mutate().setTintList(
                    Utils.getColorAttr(getContext(), android.R.attr.colorControlNormal));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mTargetUser != null) {
            updatePreferenceStates();
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_PENDING_PREFERENCE_KEY, mPendingPreferenceKey);
    }

    @Override
    public int getMetricsCategory() {
        return METRICS_CATEGORY_UNKNOWN;
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        boolean confirmationShowing = getChildFragmentManager().findFragmentByTag(
                Integer.toString(DIALOG_CONFIRM_DISABLE)) != null;
        if (Boolean.TRUE.equals(newValue) && !confirmationShowing) {
            mPendingPreferenceKey = preference.getKey();
            showDialog(DIALOG_CONFIRM_DISABLE);
        }
        // The switch is updated once the restriction is set.
        return false;
    }

    @Override
    public int getDialogMetricsCategory(int dialogId) {
        // METRICS_CATEGORY_UNKNOWN isn't allowed for dialogs.
        return SettingsEnums.DIALOG_USER_ENABLE_CALLING_AND_SMS;
    }

    @Override
    public Dialog onCreateDialog(int dialogId) {
        if (dialogId != DIALOG_CONFIRM_DISABLE) {
            throw new IllegalArgumentException("Unsupported dialogId " + dialogId);
        }
        final String preferenceKey = mPendingPreferenceKey;
        if (preferenceKey == null || mTargetUser == null) {
            // Restored dialog with nothing left to confirm.
            return new AlertDialog.Builder(requireContext()).create();
        }
        CharSequence permissionName = findPreference(preferenceKey).getTitle();
        String message = getString(R.string.user_disable_permissions_confirm_message,
                permissionName, mTargetUser.name);
        if (KEY_DISABLE_MICROPHONE.equals(preferenceKey)) {
            message += "\n\n" + getString(
                    R.string.user_disable_permissions_confirm_message_microphone);
        }
        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.user_disable_permissions_confirm_title)
                .setMessage(message)
                .setPositiveButton(R.string.disable_text,
                        (dialog, which) -> confirmCredentialThenDisable(preferenceKey))
                .setNegativeButton(android.R.string.cancel,
                        (dialog, which) -> mPendingPreferenceKey = null)
                .create();
    }

    private void confirmCredentialThenDisable(String preferenceKey) {
        mPendingPreferenceKey = preferenceKey;
        KeyguardManager keyguardManager = requireContext().getSystemService(KeyguardManager.class);
        Intent credentialIntent = keyguardManager.createConfirmDeviceCredentialIntent(
                getString(R.string.user_disable_permissions_confirm_title), null);
        if (credentialIntent == null) {
            // No screen lock.
            disablePendingPermission();
            return;
        }
        mCredentialConfirmationLauncher.launch(credentialIntent);
    }

    private void disablePendingPermission() {
        String preferenceKey = mPendingPreferenceKey;
        mPendingPreferenceKey = null;
        if (preferenceKey == null || mTargetUser == null) {
            return;
        }
        String restriction = RESTRICTIONS_BY_PREFERENCE_KEY.get(preferenceKey);
        mUserManager.setUserRestriction(restriction, true, mTargetUser.getUserHandle());
        updatePreferenceStates();
    }

    private void updatePreferenceStates() {
        RESTRICTIONS_BY_PREFERENCE_KEY.forEach((preferenceKey, restriction) -> {
            boolean disabledPermanently = mUserManager.hasUserRestrictionForUser(restriction,
                    mTargetUser.getUserHandle());
            TwoStatePreference preference = findPreference(preferenceKey);
            preference.setChecked(disabledPermanently);
            preference.setEnabled(!disabledPermanently);
        });
    }
}
