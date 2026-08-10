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

import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.INotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;

import com.android.settingslib.widget.MainSwitchPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        com.android.settings.testutils.shadow.ShadowFragment.class,
})
@EnableFlags(Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
public class IntelligenceMainSwitchPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREFERENCE_KEY = "preference_key";

    private Context mContext;
    IntelligenceMainSwitchPreferenceController mController;
    @Mock
    INotificationManager mInm;
    private MainSwitchPreference mPreference;
    @Mock
    DialogFragment mFragment;
    @Mock FragmentManager mFragmentManager;
    @Mock FragmentTransaction mFragmentTransaction;

    ComponentName mApproved = new ComponentName("a", "a");

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mPreference = spy(new MainSwitchPreference(mContext));
        mController = new IntelligenceMainSwitchPreferenceController(mContext, PREFERENCE_KEY);
        mController.mBackend.setNm(mInm);

        final PreferenceManager preferenceManager = new PreferenceManager(mContext);
        final PreferenceScreen screen = preferenceManager.createPreferenceScreen(mContext);
        mPreference.setKey(PREFERENCE_KEY);
        screen.addPreference(mPreference);
        mController.displayPreference(screen);
        doReturn(mContext).when(mFragment).getContext();
        when(mFragment.getFragmentManager()).thenReturn(mFragmentManager);
        when(mFragmentManager.beginTransaction()).thenReturn(mFragmentTransaction);
        mController.setFragment(mFragment);
    }

    @Test
    public void isAvailable() {
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isChecked() throws Exception {
        when(mInm.getAllowedNotificationAssistant()).thenReturn(mApproved);
        assertThat(mController.isChecked()).isTrue();

        when(mInm.getAllowedNotificationAssistant()).thenReturn(null);
        assertThat(mController.isChecked()).isFalse();

    }

    @Test
    public void setChecked_true() throws Exception {
        assertFalse(mController.setChecked(true));

        verify(mInm, times(0)).setNotificationAssistantAccessGranted(any(), anyBoolean());
    }

    @Test
    public void setChecked_false() throws Exception {
        mController.setChecked(false);

        verify(mInm).setNotificationAssistantAccessGranted(null, true);
    }

    /**
     * Verifies that when FLAG_NM_OLD_NAS_MIGRATION_CLEANUP is enabled,
     * setNASMigrationDoneAndResetDefault is not invoked regardless of NAS settings update status.
     */
    @Test
    @EnableFlags(Flags.FLAG_NM_OLD_NAS_MIGRATION_CLEANUP)
    public void setNotificationAssistantGranted_flagEnabled_skipsMigrationReset() throws Exception {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NAS_SETTINGS_UPDATED, 0);

        mController.setNotificationAssistantGranted(mApproved);

        verify(mInm, never()).setNASMigrationDoneAndResetDefault(anyInt(), anyBoolean());
        verify(mInm).setNotificationAssistantAccessGranted(mApproved, true);
    }

    /**
     * Verifies that when FLAG_NM_OLD_NAS_MIGRATION_CLEANUP is disabled and
     * NAS_SETTINGS_UPDATED is 0,
     * setNASMigrationDoneAndResetDefault is called to perform legacy migration reset.
     */
    @Test
    @DisableFlags(Flags.FLAG_NM_OLD_NAS_MIGRATION_CLEANUP)
    public void setNotificationAssistantGranted_flagDisabled_resetsDefaultWhenNotUpdated()
            throws Exception {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.NAS_SETTINGS_UPDATED, 0);

        mController.setNotificationAssistantGranted(mApproved);

        verify(mInm).setNASMigrationDoneAndResetDefault(UserHandle.myUserId(), true);
        verify(mInm).setNotificationAssistantAccessGranted(mApproved, true);
    }
}
