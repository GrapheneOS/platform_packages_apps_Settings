/*
 * Copyright (C) 2020 The Android Open Source Project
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
package com.android.settings.development;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.os.RemoteException;

import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.core.instrumentation.SettingsStatsLog;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowStatsLog;
import org.robolectric.shadows.ShadowStatsLog.StatsLogItem;

import java.lang.reflect.Field;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowStatsLog.class})
public final class EnableVerboseVendorLoggingPreferenceControllerTest {

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    @Mock
    private SwitchPreference mPreference;
    @Mock
    private PreferenceScreen mPreferenceScreen;
    @Mock
    android.hardware.dumpstate.IDumpstateDevice mIDumpstateDeviceAidl;

    private Context mContext;
    private EnableVerboseVendorLoggingPreferenceController mController;

    @Before
    public void setUp() throws Exception {
        ShadowStatsLog.reset();
        mContext = ApplicationProvider.getApplicationContext();
        mController = spy(new EnableVerboseVendorLoggingPreferenceController(mContext));
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();

        // mock with Dumpstate HAL v1.1
        Field f = EnableVerboseVendorLoggingPreferenceController.class
                .getDeclaredField("mDumpstateHalVersion");
        f.setAccessible(true);
        f.setInt(mController, 1 /* DUMPSTATE_HAL_VERSION_1_1 */);

        when(mPreferenceScreen.findPreference(mController.getPreferenceKey()))
                .thenReturn(mPreference);
        mController.displayPreference(mPreferenceScreen);
    }

    @Test
    public void onPreferenceChange_settingEnableByAidl_enableVendorLoggingShouldBeOn()
            throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(true).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.onPreferenceChange(mPreference, true /* new value */);

        final boolean enabled = mController.getVerboseLoggingEnabled();
        assertThat(enabled).isTrue();

        List<StatsLogItem> events = ShadowStatsLog.getStatsLogs();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).atomId()).isEqualTo(
                SettingsStatsLog.VERBOSE_VENDOR_LOGGING_STATE_CHANGED);
    }

    @Test
    public void onPreferenceChange_settingDisableByAidl_enableVendorLoggingShouldBeOff()
            throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(false).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.onPreferenceChange(mPreference, false /* new value */);

        final boolean enabled = mController.getVerboseLoggingEnabled();
        assertThat(enabled).isFalse();

        List<StatsLogItem> events = ShadowStatsLog.getStatsLogs();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).atomId()).isEqualTo(
                SettingsStatsLog.VERBOSE_VENDOR_LOGGING_STATE_CHANGED);
    }

    @Test
    public void updateState_settingDisabledByAidl_preferenceShouldNotBeChecked() throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(false).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.setVerboseLoggingEnabled(false);
        mController.updateState(mPreference);
        ShadowLooper.idleMainLooper();

        verify(mPreference).setChecked(false);
    }

    @Test
    public void updateState_settingEnabledByAidl_preferenceShouldBeChecked() throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(true).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.setVerboseLoggingEnabled(true);
        mController.updateState(mPreference);
        ShadowLooper.idleMainLooper();

        verify(mPreference).setChecked(true);
    }

    @Test
    public void onDeveloperOptionDisabled_byAidl_shouldDisablePreference() throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(false).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.onDeveloperOptionsSwitchDisabled();

        final boolean enabled = mController.getVerboseLoggingEnabled();
        assertThat(enabled).isFalse();
        verify(mPreference).setChecked(false);
        verify(mPreference).setEnabled(false);

        List<StatsLogItem> events = ShadowStatsLog.getStatsLogs();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).atomId()).isEqualTo(
                SettingsStatsLog.VERBOSE_VENDOR_LOGGING_STATE_CHANGED);
    }

    @Test
    public void syncStateOnBoot_serviceAvailable_loggingEnabled_writesStateOnAtom()
            throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(true).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.syncStateOnBoot();

        List<StatsLogItem> events = ShadowStatsLog.getStatsLogs();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).atomId()).isEqualTo(
                SettingsStatsLog.VERBOSE_VENDOR_LOGGING_STATE_CHANGED);
    }

    @Test
    public void syncStateOnBoot_serviceAvailable_loggingDisabled_writesStateOffAtom()
            throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        doReturn(false).when(mIDumpstateDeviceAidl).getVerboseLoggingEnabled();

        mController.syncStateOnBoot();

        List<StatsLogItem> events = ShadowStatsLog.getStatsLogs();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).atomId()).isEqualTo(
                SettingsStatsLog.VERBOSE_VENDOR_LOGGING_STATE_CHANGED);
    }

    @Test
    public void syncStateOnBoot_serviceUnavailable_doesNotWriteAtom() {
        doReturn(null).when(mController).getDumpstateDeviceAidlService();

        mController.syncStateOnBoot();

        assertThat(ShadowStatsLog.getStatsLogs()).isEmpty();
    }

    @Test
    public void syncStateOnBoot_remoteException_doesNotWriteAtom() throws Exception {
        doReturn(mIDumpstateDeviceAidl).when(mController).getDumpstateDeviceAidlService();
        when(mIDumpstateDeviceAidl.getVerboseLoggingEnabled())
                .thenThrow(new RemoteException("Service error"));

        mController.syncStateOnBoot();

        assertThat(ShadowStatsLog.getStatsLogs()).isEmpty();
    }
}
