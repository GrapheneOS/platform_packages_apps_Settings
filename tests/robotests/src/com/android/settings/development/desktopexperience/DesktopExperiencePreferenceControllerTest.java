/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.development.desktopexperience;

import static android.provider.Settings.Global.DEVELOPMENT_OVERRIDE_DESKTOP_EXPERIENCE_FEATURES;
import static android.window.DesktopModeFlags.ToggleOverride.OVERRIDE_OFF;
import static android.window.DesktopModeFlags.ToggleOverride.OVERRIDE_ON;
import static android.window.DesktopModeFlags.ToggleOverride.OVERRIDE_UNSET;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.res.Resources;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.development.DevelopmentSettingsDashboardFragment;
import com.android.settings.development.RebootConfirmationDialogFragment;
import com.android.window.flags.Flags;
import com.android.wm.shell.shared.desktopmode.FakeDesktopState;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        com.android.settings.testutils.shadow.ShadowFragment.class,
})
@EnableFlags(Flags.FLAG_SHOW_DESKTOP_EXPERIENCE_DEV_OPTION)
public class DesktopExperiencePreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private SwitchPreference mPreference;
    @Mock
    private PreferenceScreen mScreen;
    @Mock
    private DevelopmentSettingsDashboardFragment mFragment;
    @Mock
    private FragmentManager mFragmentManager;
    @Mock
    private FragmentTransaction mTransaction;

    private Resources mResources;
    private Context mContext;
    private DesktopExperiencePreferenceController mController;
    private FakeDesktopState mDesktopState;

    @Before
    public void setup() {
        MockitoAnnotations.initMocks(this);

        mDesktopState = new FakeDesktopState();

        FragmentActivity activity = spy(Robolectric.buildActivity(
                FragmentActivity.class).create().get());
        mContext = spy(ApplicationProvider.getApplicationContext());
        doReturn(mTransaction).when(mFragmentManager).beginTransaction();
        doReturn(mFragmentManager).when(activity).getSupportFragmentManager();
        doReturn(activity).when(mFragment).requireActivity();

        mResources = spy(mContext.getResources());
        when(mContext.getResources()).thenReturn(mResources);

        mController = new DesktopExperiencePreferenceController(mContext, mFragment, mDesktopState);

        when(mScreen.findPreference(mController.getPreferenceKey())).thenReturn(mPreference);
        mController.displayPreference(mScreen);

        // Set desktop mode available
        mDesktopState.setCanEnterDesktopMode(true);
    }

    @Test
    public void isAvailable_returnsTrue() {
        mController = spy(mController);
        mDesktopState.setCanShowDesktopExperienceDevOption(true);

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    @DisableFlags({Flags.FLAG_ENABLE_DESKTOP_WINDOWING_MODE})
    public void updateState_whenDesktopModeAvailableButNotEnabled_checkSummary() {
        mDesktopState.setDeviceEligibleForDesktopMode(true);
        SwitchPreference pref = new SwitchPreference(mContext);

        mController.updateState(pref);

        assertThat(pref.getSummary()).isEqualTo(mContext.getString(
                R.string.enable_desktop_experience_features_summary_with_desktop));
    }

    @Test
    public void updateState_whenContentModeEnabledAndDesktopModeEligible_checkEnabled() {
        mDesktopState.setDeviceEligibleForDesktopMode(false);
        SwitchPreference pref = new SwitchPreference(mContext);

        mController.updateState(pref);

        assertThat(pref.isEnabled()).isTrue();
        assertThat(pref.isChecked()).isFalse();
    }

    @Test
    public void updateState_whenContentModeEnabledAndDesktopModeEligible_checkDisabled() {
        mDesktopState.setDeviceEligibleForDesktopMode(true);
        SwitchPreference pref = new SwitchPreference(mContext);

        mController.updateState(pref);

        assertThat(pref.isEnabled()).isFalse();
        assertThat(pref.isChecked()).isTrue();
    }
}
