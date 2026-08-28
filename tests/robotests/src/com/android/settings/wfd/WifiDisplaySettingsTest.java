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

package com.android.settings.wfd;

import static android.companion.virtualdevice.flags.Flags.FLAG_SUPPORT_SINGLE_APP_MIRRORING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.hardware.display.DisplayManager;
import android.media.MediaRouter;
import android.net.wifi.p2p.WifiP2pManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.widget.FooterPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class WifiDisplaySettingsTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private Activity mActivity;
    @Mock
    private MediaRouter mMediaRouter;
    @Mock
    private PackageManager mPackageManager;
    @Mock
    private PreferenceScreen mPreferenceScreen;

    private Context mContext;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        when(mActivity.getSystemService(Context.MEDIA_ROUTER_SERVICE)).thenReturn(mMediaRouter);
        when(mActivity.getPackageManager()).thenReturn(mPackageManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)).thenReturn(true);
    }

    @Test
    public void isAvailable_nullService_shouldReturnFalse() {
        assertThat(WifiDisplaySettings.isAvailable(mActivity)).isFalse();
    }

    @Test
    public void isAvailable_noWifiDirectFeature_shouldReturnFalse() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT))
            .thenReturn(false);

        assertThat(WifiDisplaySettings.isAvailable(mActivity)).isFalse();
    }

    @Test
    public void isAvailable_hasService_shouldReturnTrue() {
        when(mActivity.getSystemService(Context.DISPLAY_SERVICE))
            .thenReturn(mock(DisplayManager.class));
        when(mActivity.getSystemService(Context.WIFI_P2P_SERVICE))
            .thenReturn(mock(WifiP2pManager.class));

        assertThat(WifiDisplaySettings.isAvailable(mActivity)).isTrue();
    }

    @Test
    public void updateZeroState_noPreference_addZeroStage() {
        when(mPreferenceScreen.getPreferenceCount()).thenReturn(0);

        WifiDisplaySettings.updateZeroState(mContext, mPreferenceScreen);

        verify(mPreferenceScreen).addPreference(any());
    }

    @Test
    public void updateZeroState_hasPreference_neverAddZeroStage() {
        when(mPreferenceScreen.getPreferenceCount()).thenReturn(1);

        WifiDisplaySettings.updateZeroState(mContext, mPreferenceScreen);

        verify(mPreferenceScreen, never()).addPreference(any());
    }

    @Test
    public void shareCastMediaRoute_filtersOutShareCastMediaRoute() {
        String shareCastId = "Test-Route-Id";
        String shareCastPackageName = "test.package";
        String shareCastRouteId = shareCastPackageName + ":" + shareCastId;
        Resources mockResources = mock(Resources.class);
        MediaRouter.RouteInfo route = mock(MediaRouter.RouteInfo.class);
        Context mockContext = mock(Context.class);
        when(route.isEnabled()).thenReturn(true);
        when(route.matchesTypes(anyInt())).thenReturn(true);
        when(route.getRouteId()).thenReturn(shareCastRouteId);
        when(mMediaRouter.getRouteCount()).thenReturn(1);
        when(mMediaRouter.getRouteAt(anyInt())).thenReturn(route);
        when(mockContext.getResources()).thenReturn(mockResources);
        when(mockResources.getString(com.android.internal.R.string.config_shareCastPackage))
                .thenReturn(shareCastPackageName);
        when(mockResources.getString(com.android.internal.R.string.config_shareCastRouteId))
                .thenReturn(shareCastId);
        when(mockContext.getSystemService(Context.MEDIA_ROUTER_SERVICE)).thenReturn(mMediaRouter);

        WifiDisplaySettings wifiDisplaySettings = new WifiDisplaySettings();
        wifiDisplaySettings.addMediaRoutePreferences(mockContext, mMediaRouter, mPreferenceScreen);

        verify(mPreferenceScreen, never()).addPreference(any());
    }


    @Test
    @EnableFlags(FLAG_SUPPORT_SINGLE_APP_MIRRORING)
    public void onViewCreated_addsPinnedConsentFooter() {
        WifiDisplaySettings wifiDisplaySettings = new WifiDisplaySettings();
        org.robolectric.shadows.androidx.fragment.FragmentController.setupFragment(
                wifiDisplaySettings);

        View consentFooter = wifiDisplaySettings.getView()
                .findViewById(R.id.wifi_display_pinned_consent);
        assertThat(consentFooter).isNotNull();
        TextView consentText = consentFooter.findViewById(R.id.wifi_display_consent_text);
        assertThat(consentText).isNotNull();
        assertThat(consentText.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(consentText.getText()).isNotNull();
    }
}
