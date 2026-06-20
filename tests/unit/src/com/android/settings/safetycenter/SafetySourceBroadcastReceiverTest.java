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

package com.android.settings.safetycenter;

import static android.safetycenter.SafetyCenterManager.ACTION_REFRESH_SAFETY_SOURCES;
import static android.safetycenter.SafetyCenterManager.EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID;
import static android.safetycenter.SafetyCenterManager.EXTRA_REFRESH_SAFETY_SOURCE_IDS;
import static android.safetycenter.SafetyEvent.SAFETY_EVENT_TYPE_DEVICE_REBOOTED;
import static android.safetycenter.SafetyEvent.SAFETY_EVENT_TYPE_REFRESH_REQUESTED;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.util.concurrent.MoreExecutors.directExecutor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.FlagsParameterization;
import android.platform.test.flag.junit.SetFlagsRule;
import android.safetycenter.SafetyEvent;

import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.flags.Flags;
import com.android.settings.privatespace.PrivateSpaceSafetySource;
import com.android.settings.testutils.FakeFeatureFactory;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import platform.test.runner.parameterized.ParameterizedAndroidJunit4;
import platform.test.runner.parameterized.Parameters;

import java.util.List;

@RunWith(ParameterizedAndroidJunit4.class)
public class SafetySourceBroadcastReceiverTest {

    private static final String REFRESH_BROADCAST_ID = "REFRESH_BROADCAST_ID";

    private Context mApplicationContext;

    @Rule
    public final CheckFlagsRule mCheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Mock private SafetyCenterManagerWrapper mSafetyCenterManagerWrapper;

    @Mock private LockPatternUtils mLockPatternUtils;
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private SafetySourceBroadcastReceiver mSafetySourceBroadcastReceiver;

    @Parameters(name = "{0}")
    public static List<FlagsParameterization> getParams() {
        return FlagsParameterization.allCombinationsOf(
                Flags.FLAG_BACKGROUND_REFRESH_WITHOUT_PENDING_RESULT);
    }

    public SafetySourceBroadcastReceiverTest(FlagsParameterization flags) {
        mSetFlagsRule.setFlagsParameterization(flags);
    }

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mApplicationContext = ApplicationProvider.getApplicationContext();
        final FakeFeatureFactory featureFactory = FakeFeatureFactory.setupForTest();
        when(featureFactory.securityFeatureProvider.getLockPatternUtils(mApplicationContext))
                .thenReturn(mLockPatternUtils);
        SafetyCenterManagerWrapper.sInstance = mSafetyCenterManagerWrapper;
        mSafetySourceBroadcastReceiver = new SafetySourceBroadcastReceiver();
        mSafetySourceBroadcastReceiver.setTestExecutor(directExecutor());
    }

    @After
    public void tearDown() {
        SafetyCenterManagerWrapper.sInstance = null;
    }

    @Test
    public void onReceive_onRefresh_whenSafetyCenterIsDisabled_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(false);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {LockScreenSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);

        verify(mSafetyCenterManagerWrapper, never())
                .setSafetySourceData(any(), any(), any(), any());
    }

    @Test
    public void onReceive_onRefresh_whenSafetyCenterIsEnabled_withNoIntentAction_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {LockScreenSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);

        verify(mSafetyCenterManagerWrapper, never())
                .setSafetySourceData(any(), any(), any(), any());
    }

    @Test
    public void onReceive_onRefresh_whenSafetyCenterIsEnabled_withNullSourceIds_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);

        verify(mSafetyCenterManagerWrapper, never())
                .setSafetySourceData(any(), any(), any(), any());
    }

    @Test
    public void onReceive_onRefresh_whenSafetyCenterIsEnabled_withNoSourceIds_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCE_IDS, new String[] {})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);

        verify(mSafetyCenterManagerWrapper, never())
                .setSafetySourceData(any(), any(), any(), any());
    }

    @Test
    public void onReceive_onRefresh_whenSafetyCenterIsEnabled_withNoBroadcastId_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {LockScreenSafetySource.SAFETY_SOURCE_ID});

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);

        verify(mSafetyCenterManagerWrapper, never())
                .setSafetySourceData(any(), any(), any(), any());
    }

    @Test
    public void onReceive_onRefresh_setsRefreshEvent() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {LockScreenSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<SafetyEvent> captor = ArgumentCaptor.forClass(SafetyEvent.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), any(), any(), captor.capture());

        assertThat(captor.getValue())
                .isEqualTo(
                        new SafetyEvent.Builder(SAFETY_EVENT_TYPE_REFRESH_REQUESTED)
                                .setRefreshBroadcastId(REFRESH_BROADCAST_ID)
                                .build());
    }

    @Test
    public void onReceive_onRefresh_withLockscreenSourceId_setsLockscreenData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {LockScreenSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(LockScreenSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onRefresh_withBiometricsSourceId_setsBiometricData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {BiometricsSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(BiometricsSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onRefresh_withFaceUnlockSourceId_setsFaceUnlockData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {FaceSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(FaceSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onRefresh_withWearUnlockSourceId_setsWearUnlockData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {WearSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(WearSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onRefresh_withFingerprintUnlockSourceId_setsFingerprintUnlockData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {FingerprintSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(FingerprintSafetySource.SAFETY_SOURCE_ID);
    }

    /**
     * Tests that on receiving the refresh broadcast request with the PS source id, the PS data is
     * set.
     */
    @Test
    public void onReceive_onRefresh_withPrivateSpaceSourceId_setsPrivateSpaceData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {PrivateSpaceSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(PrivateSpaceSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onRefresh_withAppLockSourceId_setsAppLockData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent =
                new Intent()
                        .setAction(ACTION_REFRESH_SAFETY_SOURCES)
                        .putExtra(
                                EXTRA_REFRESH_SAFETY_SOURCE_IDS,
                                new String[] {AppLockSafetySource.SAFETY_SOURCE_ID})
                        .putExtra(EXTRA_REFRESH_SAFETY_SOURCES_BROADCAST_ID, REFRESH_BROADCAST_ID);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(1))
                .setSafetySourceData(any(), captor.capture(), any(), any());

        assertThat(captor.getValue()).isEqualTo(AppLockSafetySource.SAFETY_SOURCE_ID);
    }

    @Test
    public void onReceive_onBootCompleted_setsBootCompleteEvent() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent = new Intent().setAction(Intent.ACTION_BOOT_COMPLETED);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<SafetyEvent> captor = ArgumentCaptor.forClass(SafetyEvent.class);
        verify(mSafetyCenterManagerWrapper, atLeastOnce())
                .setSafetySourceData(any(), any(), any(), captor.capture());

        SafetyEvent bootEvent = new SafetyEvent.Builder(SAFETY_EVENT_TYPE_DEVICE_REBOOTED).build();
        assertThat(captor.getAllValues()).contains(bootEvent);
    }

    @Test
    public void onReceive_onBootCompleted_flagOn_sendsAllSafetySourcesData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        Intent intent = new Intent().setAction(Intent.ACTION_BOOT_COMPLETED);

        mSafetySourceBroadcastReceiver.onReceive(mApplicationContext, intent);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mSafetyCenterManagerWrapper, times(8))
                .setSafetySourceData(any(), captor.capture(), any(), any());
        List<String> safetySourceIdList = captor.getAllValues();

        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(id -> id.equals(LockScreenSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(id -> id.equals(BiometricsSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(id -> id.equals(FaceSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(
                                        id -> id.equals(FingerprintSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(
                                        id -> id.equals(WearSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                        safetySourceIdList.stream()
                                .anyMatch(
                                        id -> id.equals(PrivateSpaceSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                safetySourceIdList.stream()
                        .anyMatch(id -> id.equals(IdentityCheckSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
        assertThat(
                safetySourceIdList.stream()
                        .anyMatch(id -> id.equals(AppLockSafetySource.SAFETY_SOURCE_ID)))
                .isTrue();
    }
}
