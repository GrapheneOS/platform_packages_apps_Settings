/*
 * Copyright (C) 2022 The Android Open Source Project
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyManager;
import android.app.admin.DevicePolicyResourcesManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.app.admin.policy.DeviceConnectivityManagement.Wifi;
import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.flags.Flags;
import com.android.settingslib.RestrictedLockUtils;
import com.android.settingslib.RestrictedPreferenceHelper;
import com.android.wifitrackerlib.WifiEntry;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowRestrictedPreference.class)
public class LongPressWifiEntryPreferenceTest {

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Spy
    Context mContext = ApplicationProvider.getApplicationContext();
    @Mock
    Fragment mFragment;
    @Mock
    WifiEntry mWifiEntry;
    @Mock
    DevicePolicyManager mDevicePolicyManager;
    @Mock
    DevicePolicyResourcesManager mDevicePolicyResourcesManager;
    @Mock
    EnforcingAdmin mEnforcingAdmin;
    @Mock
    PolicyEnforcementInfo mPolicyEnforcementInfo;

    LongPressWifiEntryPreference mPreference;

    @Before
    public void setUp() {
        // Fake mWifiEntry as an available Wi-Fi network, and it's not connected.
        when(mWifiEntry.canConnect()).thenReturn(true);
        when(mWifiEntry.canDisconnect()).thenReturn(false);
        when(mWifiEntry.isSaved()).thenReturn(false);

        mPreference = spy(new LongPressWifiEntryPreference(mContext, mWifiEntry, mFragment));

        doReturn(mDevicePolicyManager).when(mContext).getSystemService(DevicePolicyManager.class);
        doReturn(mDevicePolicyManager)
                .when(mContext)
                .getSystemService(Context.DEVICE_POLICY_SERVICE);
        when(mDevicePolicyManager.getResources()).thenReturn(mDevicePolicyResourcesManager);
        when(mDevicePolicyResourcesManager.getString(any(), any()))
                .thenReturn("Blocked by IT admin");
    }

    @Test
    public void shouldBeEnabled_canConnect_returnTrue() {
        // Fake mWifiEntry as an available Wi-Fi network, and it's not connected.
        when(mWifiEntry.canConnect()).thenReturn(true);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    public void shouldBeEnabled_canNotConnect_returnFalse() {
        // Fake mWifiEntry as a restricted Wi-Fi network, and cannot connect.
        when(mWifiEntry.canConnect()).thenReturn(false);

        assertThat(mPreference.shouldBeEnabled()).isFalse();
    }

    @Test
    public void shouldBeEnabled_canNotConnectButCanDisconnect_returnTrue() {
        // Fake mWifiEntry as a connected Wi-Fi network without saved configuration.
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.canDisconnect()).thenReturn(true);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    public void shouldBeEnabled_canNotConnectButIsConnecting_returnTrue() {
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.canDisconnect()).thenReturn(false);
        when(mWifiEntry.getConnectedState()).thenReturn(WifiEntry.CONNECTED_STATE_CONNECTING);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void shouldBeEnabled_canNotConnectButIsSaved_flagDisabled_returnTrue() {
        // Fake mWifiEntry as a saved Wi-Fi network
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.isSaved()).thenReturn(true);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void shouldBeEnabled_isSavedButHasAdminRestrictions_returnFalse() {
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.isSaved()).thenReturn(true);
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(true);

        assertThat(mPreference.shouldBeEnabled()).isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void shouldBeEnabled_isSavedAndNoAdminRestrictions_returnTrue() {
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.isSaved()).thenReturn(true);
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(false);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    public void shouldBeEnabled_canNotConnectButCanDisconnectAndIsSaved_returnTrue() {
        // Fake mWifiEntry as a connected Wi-Fi network
        when(mWifiEntry.canConnect()).thenReturn(false);
        when(mWifiEntry.canDisconnect()).thenReturn(true);
        when(mWifiEntry.isSaved()).thenReturn(true);

        assertThat(mPreference.shouldBeEnabled()).isTrue();
    }

    @Test
    public void checkRestrictionAndSetDisabled_hasAdminRestrictions_doSetDisabledByAdmin() {
        when(mContext.getUser()).thenReturn(null);
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(true);

        mPreference.checkRestrictionAndSetDisabled();

        verify(mPreference).setDisabledByAdmin(any(RestrictedLockUtils.EnforcedAdmin.class));
    }

    @Test
    public void checkRestrictionAndSetDisabled_noAdminRestrictions_doNotSetDisabledByAdmin() {
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(false);

        mPreference.checkRestrictionAndSetDisabled();

        verify(mPreference, never()).setDisabledByAdmin(
                any(RestrictedLockUtils.EnforcedAdmin.class));
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void checkRestrictionAndSetDisabled_policyEnforced_setDisabledByEnforcingAdmin() {
        RestrictedPreferenceHelper mockHelper = mock(RestrictedPreferenceHelper.class);
        doReturn(mockHelper).when(mPreference).getRestrictedPreferenceHelper();
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(true);
        when(mWifiEntry.isManaged()).thenReturn(false);
        when(mWifiEntry.isForceManagedWifiOnly()).thenReturn(true);

        mPreference.checkRestrictionAndSetDisabled();

        verify(mockHelper).setAdminPolicyRestriction(Wifi.WIFI_NETWORK_SELECTION.getId());
        verify(mPreference, never())
                .setDisabledByAdmin(any(RestrictedLockUtils.EnforcedAdmin.class));
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void checkRestrictionAndSetDisabled_policyEnforced_flagDisabled_legacyAdmin() {
        when(mContext.getUser()).thenReturn(null);
        when(mWifiEntry.hasAdminRestrictions()).thenReturn(true);
        when(mWifiEntry.hasWifiSelectionPolicyEnforced()).thenReturn(true);

        mPreference.checkRestrictionAndSetDisabled();

        verify(mPreference, never()).setDisabledByAdmin(any(EnforcingAdmin.class));
        verify(mPreference).setDisabledByAdmin(any(RestrictedLockUtils.EnforcedAdmin.class));
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void refresh_unmanagedAndPolicyEnforced_rechecksRestriction() {
        when(mWifiEntry.isManaged()).thenReturn(false);
        when(mWifiEntry.hasWifiSelectionPolicyEnforced()).thenReturn(true);
        org.mockito.Mockito.clearInvocations(mPreference);

        mPreference.refresh();

        verify(mPreference).checkRestrictionAndSetDisabled();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void refresh_isManaged_doesNotRecheckRestriction() {
        when(mWifiEntry.isManaged()).thenReturn(true);
        when(mWifiEntry.hasWifiSelectionPolicyEnforced()).thenReturn(true);
        org.mockito.Mockito.clearInvocations(mPreference);

        mPreference.refresh();

        verify(mPreference, never()).checkRestrictionAndSetDisabled();
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void refresh_noPolicyEnforced_doesNotRecheckRestriction() {
        when(mWifiEntry.isManaged()).thenReturn(false);
        when(mWifiEntry.hasWifiSelectionPolicyEnforced()).thenReturn(false);
        org.mockito.Mockito.clearInvocations(mPreference);

        mPreference.refresh();

        verify(mPreference, never()).checkRestrictionAndSetDisabled();
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_WIFI_COMMERCIAL_NETWORKING)
    public void refresh_flagDisabled_doesNotRecheckRestriction() {
        when(mWifiEntry.isManaged()).thenReturn(false);
        when(mWifiEntry.hasWifiSelectionPolicyEnforced()).thenReturn(true);
        org.mockito.Mockito.clearInvocations(mPreference);

        mPreference.refresh();

        verify(mPreference, never()).checkRestrictionAndSetDisabled();
    }
}
