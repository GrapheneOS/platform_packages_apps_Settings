/*
 * Copyright (C) 2019 The Android Open Source Project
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

package com.android.settings.wifi;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.flags.Flags;
import com.android.wifitrackerlib.NetworkDetailsTracker;
import com.android.wifitrackerlib.WifiEntry;

import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.androidx.fragment.FragmentController;

@RunWith(RobolectricTestRunner.class)
public class ConfigureWifiEntryFragmentTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String KEY_SSID = "key_ssid";
    private static final String KEY_SECURITY = "key_security";

    private ConfigureWifiEntryFragment mConfigureWifiEntryFragment;

    @Mock
    private NetworkDetailsTracker mNetworkDetailsTracker;
    @Mock
    private WifiEntry mWifiEntry;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        Context context = spy(ApplicationProvider.getApplicationContext());
        when(context.getSystemService(Context.WIFI_SERVICE)).thenReturn(mock(WifiManager.class));
        when(mNetworkDetailsTracker.getWifiEntry()).thenReturn(mWifiEntry);

        Bundle bundle = new Bundle();
        bundle.putString(KEY_SSID, "Test AP");
        bundle.putInt(KEY_SECURITY, 1 /* WEP */);
        mConfigureWifiEntryFragment = new ConfigureWifiEntryFragment();
        mConfigureWifiEntryFragment.setArguments(bundle);
        mConfigureWifiEntryFragment.mNetworkDetailsTracker = mNetworkDetailsTracker;
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void onCreateView_canOnlyAutoConnect_showsFooterView() {
        when(mWifiEntry.canOnlyAutoConnect()).thenReturn(true);
        setupFragment();

        View rootView = mConfigureWifiEntryFragment.getView();
        View footerView = rootView.findViewById(R.id.wifi_footer);
        assertThat(footerView).isNotNull();
        assertThat(footerView.getVisibility()).isEqualTo(View.VISIBLE);

        TextView footerMessageView = footerView.findViewById(R.id.wifi_footer_message);
        assertThat(footerMessageView).isNotNull();
        assertThat(footerMessageView.getText().toString())
                .isEqualTo(ApplicationProvider.getApplicationContext().getString(
                        R.string.wifi_auto_connect_policy_message));
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void onCreateView_notCanOnlyAutoConnect_flagEnabled_hidesFooterView() {
        when(mWifiEntry.canOnlyAutoConnect()).thenReturn(false);
        setupFragment();

        View rootView = mConfigureWifiEntryFragment.getView();
        View footerView = rootView.findViewById(R.id.wifi_footer);
        assertThat(footerView).isNotNull();
        assertThat(footerView.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void onCreateView_canOnlyAutoConnect_flagDisabled_hidesFooterView() {
        when(mWifiEntry.canOnlyAutoConnect()).thenReturn(true);
        setupFragment();

        View rootView = mConfigureWifiEntryFragment.getView();
        View footerView = rootView.findViewById(R.id.wifi_footer);
        assertThat(footerView).isNotNull();
        assertThat(footerView.getVisibility()).isEqualTo(View.GONE);
    }

    @Ignore
    @Test
    public void getMetricsCategory_shouldReturnConfigureNetwork() {
        assertThat(mConfigureWifiEntryFragment.getMetricsCategory()).isEqualTo(
                SettingsEnums.SETTINGS_WIFI_CONFIGURE_NETWORK);
    }

    @Ignore
    @Test
    public void getMode_shouldBeModeConnected() {
        assertThat(mConfigureWifiEntryFragment.getMode()).isEqualTo(
                WifiConfigUiBase2.MODE_CONNECT);
    }

    @Ignore
    @Test
    public void launchFragment_shouldShowSubmitButton() {
        assertThat(mConfigureWifiEntryFragment.getSubmitButton()).isNotNull();
    }

    @Ignore
    @Test
    public void launchFragment_shouldShowCancelButton() {
        assertThat(mConfigureWifiEntryFragment.getCancelButton()).isNotNull();
    }

    @Ignore
    @Test
    public void onClickSubmitButton_shouldHandleSubmitAction() {
        mConfigureWifiEntryFragment.getSubmitButton().performClick();

        verify(mConfigureWifiEntryFragment).handleSubmitAction();
    }

    @Ignore
    @Test
    public void dispatchSubmit_shouldHandleSubmitAction() {
        mConfigureWifiEntryFragment.dispatchSubmit();

        verify(mConfigureWifiEntryFragment).handleSubmitAction();
    }

    @Ignore
    @Test
    public void onClickCancelButton_shouldHandleCancelAction() {
        mConfigureWifiEntryFragment.getCancelButton().performClick();

        verify(mConfigureWifiEntryFragment).handleCancelAction();
    }

    private void setupFragment() {
        FragmentController.setupFragment(mConfigureWifiEntryFragment);
    }
}
