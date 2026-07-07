/*
 * Copyright (C) 2016 The Android Open Source Project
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

package com.android.settings;

import static com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.supervision.ISupervisionManager;
import android.app.supervision.flags.Flags;
import android.content.Context;
import android.content.Intent;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.android.settings.core.OnActivityResultListener;
import com.android.settings.homepage.SettingsHomepageActivity;
import com.android.settings.homepage.TopLevelSettings;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowActivityEmbeddingUtils;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settingslib.RestrictedPreferenceHelper;
import com.android.settingslib.RestrictedPreferenceHelperProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowServiceManager;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowUserManager.class)
public class SettingsActivityTest {

    @Mock
    private FragmentManager mFragmentManager;
    @Mock
    private ActivityManager.TaskDescription mTaskDescription;
    @Mock
    private ISupervisionManager mMockSupervisionManager;
    private SettingsActivity mActivity;
    private Context mContext;

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mContext = RuntimeEnvironment.application;
        mActivity = spy(Robolectric.buildActivity(SettingsActivity.class).create().get());

        ShadowServiceManager.addBinderService(
                Context.SUPERVISION_SERVICE,
                ISupervisionManager.class,
                mMockSupervisionManager
        );
    }

    @Test
    public void launchSettingFragment_nullExtraShowFragment_shouldNotCrash() {
        when(mActivity.getSupportFragmentManager()).thenReturn(mFragmentManager);
        doReturn(mContext.getContentResolver()).when(mActivity).getContentResolver();
        when(mFragmentManager.beginTransaction()).thenReturn(mock(FragmentTransaction.class));
        doReturn(RuntimeEnvironment.application.getClassLoader()).when(mActivity).getClassLoader();

        mActivity.launchSettingFragment(null, mock(Intent.class));
    }

    @Test
    public void setTaskDescription_shouldUpdateIcon() {
        mActivity.setTaskDescription(mTaskDescription);

        verify(mTaskDescription).setIcon(any());
    }

    @Test
    public void getSharedPreferences_intentExtraIsNull_shouldNotCrash() {
        final Intent intent = new Intent();
        intent.putExtra(EXTRA_SHOW_FRAGMENT, (String)null);
        doReturn(intent).when(mActivity).getIntent();
        doReturn(mContext.getPackageName()).when(mActivity).getPackageName();
        FakeFeatureFactory.setupForTest();

        mActivity.getSharedPreferences(mContext.getPackageName() + "_preferences", 0);
    }

    @Test
    public void onActivityResult_shouldDelegateToListener() {
        final List<Fragment> fragments = new ArrayList<>();
        fragments.add(new Fragment());
        fragments.add(new ListenerFragment());

        final FragmentManager manager = mock(FragmentManager.class);
        when(mActivity.getSupportFragmentManager()).thenReturn(manager);
        when(manager.getFragments()).thenReturn(fragments);

        mActivity.onActivityResult(0, 0, new Intent());

        assertThat(((ListenerFragment) fragments.get(1)).mOnActivityResultCalled).isTrue();
    }

    @Test
    @Config(shadows = {ShadowActivityEmbeddingUtils.class})
    public void onResume_searchInPrimaryPaneEnabled_setHighlightMenuKey() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        SettingsApplication app = mock(SettingsApplication.class);
        SettingsHomepageActivity homeActivity = mock(SettingsHomepageActivity.class);
        TopLevelSettings mainFragment = mock(TopLevelSettings.class);
        when(mActivity.getApplicationContext()).thenReturn(app);
        when(app.getHomeActivity()).thenReturn(homeActivity);
        when(homeActivity.getMainFragment()).thenReturn(mainFragment);
        final Intent intent = new Intent();
        intent.putExtra(Settings.EXTRA_SETTINGS_EMBEDDED_DEEP_LINK_HIGHLIGHT_MENU_KEY, "test_key");
        when(mActivity.getIntent()).thenReturn(intent);

        mActivity.onResume();

        verify(mainFragment).setHighlightMenuKey("test_key", true);
    }

    @Test
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void onActivityResult_bypassSupervision_flagEnabled_updatesRestriction() {
        final PreferenceFragmentCompat mockFragment = mock(PreferenceFragmentCompat.class);
        final RestrictedPreferenceHelper mockHelper = mock(RestrictedPreferenceHelper.class);
        final Preference mockPreference = mock(Preference.class,
                withSettings().extraInterfaces(RestrictedPreferenceHelperProvider.class));

        when(((RestrictedPreferenceHelperProvider) mockPreference).getRestrictedPreferenceHelper())
                .thenReturn(mockHelper);
        when(mockFragment.findPreference("test_key")).thenReturn(mockPreference);

        final List<Fragment> fragments = new ArrayList<>();
        fragments.add(mockFragment);

        final FragmentManager manager = mock(FragmentManager.class);
        when(mActivity.getSupportFragmentManager()).thenReturn(manager);
        when(manager.getFragments()).thenReturn(fragments);

        final Intent data = new Intent();
        data.putExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY, "test_key");
        data.putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, "test_restriction");

        mActivity.onActivityResult(
                RestrictedPreferenceHelper.REQUEST_BYPASS_SUPERVISION_RESTRICTION,
                Activity.RESULT_OK,
                data);

        verify(mockHelper).setUserRestriction("test_restriction");
        verify(mockPreference).performClick();
    }

    @Test
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void onActivityResult_bypassSupervision_flagDisabled_doesNotUpdateRestriction() {
        final PreferenceFragmentCompat mockFragment = mock(PreferenceFragmentCompat.class);
        final RestrictedPreferenceHelper mockHelper = mock(RestrictedPreferenceHelper.class);
        final Preference mockPreference = mock(Preference.class,
                withSettings().extraInterfaces(RestrictedPreferenceHelperProvider.class));

        when(((RestrictedPreferenceHelperProvider) mockPreference).getRestrictedPreferenceHelper())
                .thenReturn(mockHelper);
        when(mockFragment.findPreference("test_key")).thenReturn(mockPreference);

        final List<Fragment> fragments = new ArrayList<>();
        fragments.add(mockFragment);

        final FragmentManager manager = mock(FragmentManager.class);
        when(mActivity.getSupportFragmentManager()).thenReturn(manager);
        when(manager.getFragments()).thenReturn(fragments);

        final Intent data = new Intent();
        data.putExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY, "test_key");
        data.putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, "test_restriction");

        mActivity.onActivityResult(
                RestrictedPreferenceHelper.REQUEST_BYPASS_SUPERVISION_RESTRICTION,
                Activity.RESULT_OK,
                data);

        verify(mockHelper, never()).setUserRestriction(any());
        verify(mockPreference, never()).performClick();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void onDestroy_bypassSupervision_flagEnabled_endsSupervisionSessions() throws Exception {
        final PreferenceFragmentCompat mockFragment = mock(PreferenceFragmentCompat.class);
        final RestrictedPreferenceHelper mockHelper = mock(RestrictedPreferenceHelper.class);
        final Preference mockPreference = mock(Preference.class,
                withSettings().extraInterfaces(RestrictedPreferenceHelperProvider.class));

        when(((RestrictedPreferenceHelperProvider) mockPreference).getRestrictedPreferenceHelper())
                .thenReturn(mockHelper);
        when(mockFragment.findPreference("test_key")).thenReturn(mockPreference);

        final List<Fragment> fragments = new ArrayList<>();
        fragments.add(mockFragment);

        final FragmentManager manager = mock(FragmentManager.class);
        when(mActivity.getSupportFragmentManager()).thenReturn(manager);
        when(manager.getFragments()).thenReturn(fragments);

        final Intent data = new Intent();
        data.putExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY, "test_key");
        data.putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, "test_restriction");

        // Simulate successful supervision restriction bypass
        mActivity.onActivityResult(
                RestrictedPreferenceHelper.REQUEST_BYPASS_SUPERVISION_RESTRICTION,
                Activity.RESULT_OK,
                data);
        verify(mockHelper).setUserRestriction("test_restriction");

        when(mActivity.isFinishing()).thenReturn(true);
        mActivity.onDestroy();
        verify(mMockSupervisionManager).stopAllSupervisionSessions(anyInt());
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void onDestroy_noBypassSupervision_flagEnabled_doesNotEndSupervisionSessions()
            throws Exception {
        final FragmentManager manager = mock(FragmentManager.class);
        when(mActivity.getSupportFragmentManager()).thenReturn(manager);

        when(mActivity.isFinishing()).thenReturn(true);
        mActivity.onDestroy();
        verify(mMockSupervisionManager, never()).stopAllSupervisionSessions(anyInt());
    }

    public static class ListenerFragment extends Fragment implements OnActivityResultListener {

        private boolean mOnActivityResultCalled;

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            mOnActivityResultCalled = true;
        }
    }
}
