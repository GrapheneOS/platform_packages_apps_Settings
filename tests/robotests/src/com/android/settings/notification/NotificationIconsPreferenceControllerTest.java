/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.notification;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settingslib.RestrictedSelectorWithWidgetPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowDevicePolicyManager.class})
public class NotificationIconsPreferenceControllerTest {

    private static final String KEY_CATEGORY = "notification_icons_category";
    private static final String KEY_SHOW_ALL = "notification_icons_show_all";
    private static final String KEY_HIDE_SILENT = "notification_icons_hide_silent";
    private static final String KEY_SHOW_NONE = "notification_icons_show_none";

    private Context mContext;
    private NotificationIconsPreferenceController mController;
    private RestrictedSelectorWithWidgetPreference mShowAllPref;
    private RestrictedSelectorWithWidgetPreference mHideSilentPref;
    private RestrictedSelectorWithWidgetPreference mShowNonePref;
    private DevicePolicyManager mDpm;
    private ShadowDevicePolicyManager mShadowDpm;
    private ComponentName mAdminComponent;
    private PreferenceScreen mScreen;

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Before
    public void setUp() {
        Context baseContext = ApplicationProvider.getApplicationContext();
        mContext = new ContextWrapper(baseContext) {
            @Override
            public Context createContextAsUser(UserHandle user, int flags) {
                return new ContextWrapper(getBaseContext()) {
                    @Override
                    public int getUserId() {
                        return user.getIdentifier();
                    }
                };
            }
        };
        mDpm = baseContext.getSystemService(DevicePolicyManager.class);
        mShadowDpm = ShadowDevicePolicyManager.getShadow();

        mAdminComponent = new ComponentName("test", "test");
        mShadowDpm.setDeviceOwner(mAdminComponent);
        mShadowDpm.setDeviceOwnerComponentOnAnyUser(mAdminComponent);
        mShadowDpm.setDeviceOwnerUserId(UserHandle.myUserId());

        mController = new NotificationIconsPreferenceController(mContext, KEY_CATEGORY);

        mShowAllPref = new RestrictedSelectorWithWidgetPreference(mContext);
        mShowAllPref.setKey(KEY_SHOW_ALL);
        mHideSilentPref = new RestrictedSelectorWithWidgetPreference(mContext);
        mHideSilentPref.setKey(KEY_HIDE_SILENT);
        mShowNonePref = new RestrictedSelectorWithWidgetPreference(mContext);
        mShowNonePref.setKey(KEY_SHOW_NONE);

        mScreen = mock(PreferenceScreen.class);
        when(mScreen.findPreference(KEY_SHOW_ALL)).thenReturn(mShowAllPref);
        when(mScreen.findPreference(KEY_HIDE_SILENT)).thenReturn(mHideSilentPref);
        when(mScreen.findPreference(KEY_SHOW_NONE)).thenReturn(mShowNonePref);

        mController.displayPreference(mScreen);
    }

    @Test
    public void updateState_setsInitialSelection_hideSilent() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 1);

        mController.updateState(null);

        assertThat(mShowAllPref.isChecked()).isFalse();
        assertThat(mHideSilentPref.isChecked()).isTrue();
        assertThat(mShowNonePref.isChecked()).isFalse();
    }

    @Test
    public void updateState_setsInitialSelection_showAll() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 0);

        mController.updateState(null);

        assertThat(mShowAllPref.isChecked()).isTrue();
        assertThat(mHideSilentPref.isChecked()).isFalse();
        assertThat(mShowNonePref.isChecked()).isFalse();
    }

    @Test
    public void updateState_setsInitialSelection_showNone() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 2);

        mController.updateState(null);

        assertThat(mShowAllPref.isChecked()).isFalse();
        assertThat(mHideSilentPref.isChecked()).isFalse();
        assertThat(mShowNonePref.isChecked()).isTrue();
    }

    @Test
    public void onRadioButtonClicked_showAll_updatesSettingAndUi() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 1);
        mController.updateState(null);

        mController.onRadioButtonClicked(mShowAllPref);

        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, -1)).isEqualTo(0);
        assertThat(mShowAllPref.isChecked()).isTrue();
        assertThat(mHideSilentPref.isChecked()).isFalse();
        assertThat(mShowNonePref.isChecked()).isFalse();
    }

    @Test
    public void onRadioButtonClicked_hideSilent_updatesSettingAndUi() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 0);
        mController.updateState(null);

        mController.onRadioButtonClicked(mHideSilentPref);

        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, -1)).isEqualTo(1);
        assertThat(mShowAllPref.isChecked()).isFalse();
        assertThat(mHideSilentPref.isChecked()).isTrue();
        assertThat(mShowNonePref.isChecked()).isFalse();
    }

    @Test
    public void onRadioButtonClicked_showNone_updatesSettingAndUi() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, 1);
        mController.updateState(null);

        mController.onRadioButtonClicked(mShowNonePref);

        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS, -1)).isEqualTo(2);
        assertThat(mShowAllPref.isChecked()).isFalse();
        assertThat(mHideSilentPref.isChecked()).isFalse();
        assertThat(mShowNonePref.isChecked()).isTrue();
    }

    @Test
    public void updateState_restricted_disablesPreferences() {
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                mAdminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                mAdminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        mShadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        mDpm.setLockTaskFeatures(mAdminComponent, 0); // Disable all features

        mController.updateState(null);

        assertThat(mShowAllPref.isEnabled()).isFalse();
        assertThat(mHideSilentPref.isEnabled()).isFalse();
        assertThat(mShowNonePref.isEnabled()).isFalse();
    }

    @Test
    public void updateState_notRestricted_enablesPreferences() {
        mDpm.setLockTaskFeatures(
                mAdminComponent,
                DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS
                        | DevicePolicyManager.LOCK_TASK_FEATURE_HOME);

        mController.updateState(null);

        assertThat(mShowAllPref.isEnabled()).isTrue();
        assertThat(mHideSilentPref.isEnabled()).isTrue();
        assertThat(mShowNonePref.isEnabled()).isTrue();
    }

    @Test
    public void updateState_notRestricted_setsCorrectSummaries() {
        mDpm.setLockTaskFeatures(
                mAdminComponent,
                DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS
                        | DevicePolicyManager.LOCK_TASK_FEATURE_HOME);

        mController.updateState(null);

        assertThat(mShowAllPref.getSummary().toString())
                .isEqualTo(mContext.getString(
                        R.string.status_bar_notification_icons_show_all_summary));
        assertThat(mHideSilentPref.getSummary().toString())
                .isEqualTo(mContext.getString(
                        R.string.status_bar_notification_icons_hide_silent_summary));
        assertThat(mShowNonePref.getSummary().toString())
                .isEqualTo(mContext.getString(
                        R.string.status_bar_notification_icons_show_none_summary));
    }

    @Test
    public void updateState_restricted_setsDisabledSummary() {
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                mAdminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                mAdminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        mShadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        mDpm.setLockTaskFeatures(mAdminComponent, 0); // Disable all features

        mController.updateState(null);

        assertThat(mShowAllPref.getSummary().toString()).isEqualTo("Controlled by admin");
        assertThat(mHideSilentPref.getSummary().toString()).isEqualTo("Controlled by admin");
        assertThat(mShowNonePref.getSummary().toString()).isEqualTo("Controlled by admin");
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOn_returnsAvailable() {
        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.AVAILABLE);
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOff_returnsConditionallyUnavailable() {
        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE);
    }
}
