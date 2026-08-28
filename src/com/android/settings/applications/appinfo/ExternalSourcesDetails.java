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
 * limitations under the License.
 */
package com.android.settings.applications.appinfo;

import static android.app.Activity.RESULT_CANCELED;
import static android.app.Activity.RESULT_OK;
import static android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES;
import static android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;

import android.app.AppOpsManager;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.pm.Flags;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.Preference.OnPreferenceChangeListener;

import com.android.settings.R;
import com.android.settings.Settings;
import com.android.settings.applications.AppInfoWithHeader;
import com.android.settings.applications.AppStateInstallAppsBridge;
import com.android.settings.applications.AppStateInstallAppsBridge.InstallAppsState;
import com.android.settings.applications.AppStoreUtil;
import com.android.settingslib.RestrictedLockUtilsInternal;
import com.android.settingslib.RestrictedSelectorWithWidgetPreference;
import com.android.settingslib.RestrictedSwitchPreference;
import com.android.settingslib.applications.ApplicationsState.AppEntry;

public class ExternalSourcesDetails extends AppInfoWithHeader
        implements OnPreferenceChangeListener {

    private static final String KEY_EXTERNAL_SOURCE_SWITCH = "external_sources_settings_switch";
    private static final String KEY_EXTERNAL_SOURCES_SETTINGS_ALWAYS_ALLOW =
            "external_sources_settings_always_allow";
    private static final String KEY_EXTERNAL_SOURCES_SETTINGS_ALLOW_ONCE =
            "external_sources_settings_ask_every_time";
    private static final String KEY_EXTERNAL_SOURCES_SETTINGS_DESCRIPTION =
            "external_sources_settings_description";

    private AppStateInstallAppsBridge mAppBridge;
    private AppOpsManager mAppOpsManager;
    private UserManager mUserManager;
    private RestrictedSwitchPreference mSwitchPref;
    private RestrictedSelectorWithWidgetPreference mAlwaysAllowPref;
    private RestrictedSelectorWithWidgetPreference mAskEveryTimePref;
    private InstallAppsState mInstallAppsState;

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (Flags.useThreeButtonSideloadingAppScreen()) {
            getListView().setFilterTouchesWhenObscured(true);
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Context context = getActivity();
        mAppBridge = new AppStateInstallAppsBridge(context, mState, null);
        mAppOpsManager = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        mUserManager = UserManager.get(context);

        addPreferencesFromResource(R.xml.external_sources_details);
        mSwitchPref = (RestrictedSwitchPreference) findPreference(KEY_EXTERNAL_SOURCE_SWITCH);
        mSwitchPref.setOnPreferenceChangeListener(this);
        mAlwaysAllowPref = findPreference(KEY_EXTERNAL_SOURCES_SETTINGS_ALWAYS_ALLOW);
        mAlwaysAllowPref.setOnClickListener(pref -> onPreferenceChange(mSwitchPref, true));
        mAskEveryTimePref = findPreference(KEY_EXTERNAL_SOURCES_SETTINGS_ALLOW_ONCE);
        mAskEveryTimePref.setOnClickListener(pref -> onPreferenceChange(mSwitchPref, false));

        if (Flags.useThreeButtonSideloadingAppScreen()) {
            mSwitchPref.setVisible(false);
            mAlwaysAllowPref.setVisible(true);
            mAskEveryTimePref.setVisible(true);
            Preference footer = findPreference(KEY_EXTERNAL_SOURCES_SETTINGS_DESCRIPTION);
            if (footer != null) {
                footer.setTitle(R.string.install_apps_from_unknown_sources_warning);
            }
        } else {
            mSwitchPref.setVisible(true);
            mAlwaysAllowPref.setVisible(false);
            mAskEveryTimePref.setVisible(false);
        }
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        final boolean checked = (Boolean) newValue;
        if (preference == mSwitchPref) {
            if (mInstallAppsState != null && checked != mInstallAppsState.canInstallApps()) {
                if (Settings.ManageAppExternalSourcesActivity.class.getName().equals(
                        getIntent().getComponent().getClassName())) {
                    setResult(checked ? RESULT_OK : RESULT_CANCELED);
                }
                setCanInstallApps(checked);
                refreshUi();
            }
            return true;
        }
        return false;
    }

    public static CharSequence getPreferenceSummary(Context context, AppEntry entry) {
        final UserHandle userHandle = UserHandle.getUserHandleForUid(entry.info.uid);
        final UserManager um = UserManager.get(context);
        if (um.hasBaseUserRestriction(DISALLOW_INSTALL_UNKNOWN_SOURCES, userHandle)) {
            return context.getString(com.android.settingslib.R.string.disabled);
        } else if (um.hasUserRestrictionForUser(DISALLOW_INSTALL_UNKNOWN_SOURCES, userHandle)) {
            return context.getString(
                    com.android.settingslib.widget.restricted.R.string.disabled_by_admin);
        } else if (um.hasUserRestrictionForUser(DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                userHandle)) {
            if (RestrictedLockUtilsInternal.isPolicyEnforcedByAdvancedProtection(context,
                    DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY, userHandle.getIdentifier())) {
                return context.getString(com.android.settingslib.R.string.disabled);
            } else {
                return context.getString(
                        com.android.settingslib.widget.restricted.R.string.disabled_by_admin);
            }
        }
        final InstallAppsState appsState = new AppStateInstallAppsBridge(context, null, null)
                .createInstallAppsStateFor(entry.info.packageName, entry.info.uid);
        return context.getString(appsState.canInstallApps()
                ? R.string.app_permission_summary_allowed
                : R.string.app_permission_summary_not_allowed);
    }

    private void setCanInstallApps(boolean newState) {
        mAppOpsManager.setMode(AppOpsManager.OP_REQUEST_INSTALL_PACKAGES,
                mPackageInfo.applicationInfo.uid, mPackageName,
                newState ? AppOpsManager.MODE_ALLOWED : AppOpsManager.MODE_ERRORED);
    }

    @Override
    protected boolean refreshUi() {
        if (mPackageInfo == null || mPackageInfo.applicationInfo == null) {
            return false;
        }
        if (Flags.useThreeButtonSideloadingAppScreen()) {
            if (AppStoreUtil.isQualifiedRegisteredAppStore(getContext(), mPackageName)) {
                mAlwaysAllowPref.setChecked(false);
                mAlwaysAllowPref.setEnabled(false);
                mAskEveryTimePref.setChecked(true);
                mAskEveryTimePref.setEnabled(false);
                mAlwaysAllowPref.setSummary(com.android.settingslib.R.string.disabled);
                return true;
            }
            if (mUserManager.hasBaseUserRestriction(DISALLOW_INSTALL_UNKNOWN_SOURCES,
                    UserHandle.of(UserHandle.myUserId()))) {
                mAlwaysAllowPref.setChecked(false);
                mAlwaysAllowPref.setEnabled(false);
                mAskEveryTimePref.setChecked(true);
                mAskEveryTimePref.setEnabled(false);
                return true;
            }

            mAlwaysAllowPref.checkRestrictionAndSetDisabled(DISALLOW_INSTALL_UNKNOWN_SOURCES);
            mAskEveryTimePref.checkRestrictionAndSetDisabled(DISALLOW_INSTALL_UNKNOWN_SOURCES);

            if (!mAlwaysAllowPref.isDisabledByAdmin() && !mAskEveryTimePref.isDisabledByAdmin()) {
                mAlwaysAllowPref.checkRestrictionAndSetDisabled(
                        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);
                mAskEveryTimePref.checkRestrictionAndSetDisabled(
                        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);
            }

            if (mAlwaysAllowPref.isDisabledByAdmin() || mAskEveryTimePref.isDisabledByAdmin()) {
                return true;
            }

            mInstallAppsState = mAppBridge.createInstallAppsStateFor(mPackageName,
                    mPackageInfo.applicationInfo.uid);
            if (!mInstallAppsState.isPotentialAppSource()) {
                mAlwaysAllowPref.setEnabled(false);
                mAskEveryTimePref.setEnabled(false);
                return true;
            }

            boolean canInstall = mInstallAppsState.canInstallApps();
            mAlwaysAllowPref.setChecked(canInstall);
            mAskEveryTimePref.setChecked(!canInstall);

            mAlwaysAllowPref.checkEcmRestrictionAndSetDisabled(
                    AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName,
                    canInstall);
            mAskEveryTimePref.checkEcmRestrictionAndSetDisabled(
                    AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName,
                    canInstall);
            return true;
        } else {
            if (AppStoreUtil.isQualifiedRegisteredAppStore(getContext(), mPackageName)) {
                mSwitchPref.setChecked(false);
                mSwitchPref.setSummary(com.android.settingslib.R.string.disabled);
                mSwitchPref.setEnabled(false);
                return true;
            }
            if (mUserManager.hasBaseUserRestriction(DISALLOW_INSTALL_UNKNOWN_SOURCES,
                    UserHandle.of(UserHandle.myUserId()))) {
                mSwitchPref.setChecked(false);
                mSwitchPref.setSummary(com.android.settingslib.R.string.disabled);
                mSwitchPref.setEnabled(false);
                return true;
            }

            mSwitchPref.checkRestrictionAndSetDisabled(DISALLOW_INSTALL_UNKNOWN_SOURCES);

            if (!mSwitchPref.isDisabledByAdmin()) {
                mSwitchPref.checkRestrictionAndSetDisabled(
                        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);
            }

            if (mSwitchPref.isDisabledByAdmin()) {
                return true;
            }

            mInstallAppsState = mAppBridge.createInstallAppsStateFor(mPackageName,
                    mPackageInfo.applicationInfo.uid);
            if (!mInstallAppsState.isPotentialAppSource()) {
                // Invalid app entry. Should not allow changing permission
                mSwitchPref.setEnabled(false);
                return true;
            }

            mSwitchPref.setChecked(mInstallAppsState.canInstallApps());
            mSwitchPref.checkEcmRestrictionAndSetDisabled(
                    AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName,
                    mInstallAppsState.canInstallApps());
            return true;
        }
    }

    @Override
    protected AlertDialog createDialog(int id, int errorCode) {
        return null;
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.MANAGE_EXTERNAL_SOURCES;
    }
}
