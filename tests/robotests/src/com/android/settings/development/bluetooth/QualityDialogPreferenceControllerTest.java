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

package com.android.settings.development.bluetooth;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothCodecConfig;
import android.bluetooth.BluetoothCodecStatus;
import android.bluetooth.BluetoothCodecType;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;

import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceScreen;

import com.android.settingslib.core.lifecycle.Lifecycle;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
public class QualityDialogPreferenceControllerTest {

    private static final String DEVICE_ADDRESS = "00:11:22:33:44:55";

    @Mock private BluetoothA2dp mBluetoothA2dp;
    @Mock private BluetoothAdapter mBluetoothAdapter;
    @Mock private PreferenceScreen mScreen;

    private QualityDialogPreferenceController mController;
    private QualityDialogPreference mPreference;
    private A2dpConfigStore mA2dpConfigStore;
    private BluetoothCodecStatus mCodecStatus;
    private BluetoothCodecConfig mCodecConfigAAC;
    private BluetoothCodecConfig mCodecConfigLDAC;
    private BluetoothDevice mActiveDevice;
    private Context mContext;
    private LifecycleOwner mLifecycleOwner;
    private Lifecycle mLifecycle;

    @Before
    public void setup() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = new Lifecycle(mLifecycleOwner);
        mA2dpConfigStore = spy(new A2dpConfigStore());
        mActiveDevice = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(DEVICE_ADDRESS);
        mController = new QualityDialogPreferenceController(mContext, mLifecycle, mA2dpConfigStore);
        mController.mBluetoothAdapter = mBluetoothAdapter;
        mPreference = new QualityDialogPreference(mContext);
        when(mScreen.findPreference(mController.getPreferenceKey())).thenReturn(mPreference);
        mController.displayPreference(mScreen);
        mCodecConfigAAC =
                new BluetoothCodecConfig.Builder()
                        .setCodecType(BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC)
                        .setSampleRate(
                                BluetoothCodecConfig.SAMPLE_RATE_48000
                                        | BluetoothCodecConfig.SAMPLE_RATE_88200)
                        .build();
        mCodecConfigLDAC =
                new BluetoothCodecConfig.Builder()
                        .setCodecType(BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC)
                        .setSampleRate(BluetoothCodecConfig.SAMPLE_RATE_96000)
                        .setCodecSpecific1(1001)
                        .build();
        when(mBluetoothAdapter.getActiveDevices(eq(BluetoothProfile.A2DP)))
                .thenReturn(Arrays.asList(mActiveDevice));
    }


    @Test
    public void getCurrentIndexByConfig_verifyIndex() {
        assertThat(mController.getCurrentIndexByConfig(mCodecConfigLDAC))
                .isEqualTo(
                        mController.convertCfgToBtnIndex(
                                1001, mCodecConfigLDAC.getExtendedCodecType()));
    }

    @Test
    public void updateState_codeTypeIsLDAC_enablePreference() {
        BluetoothCodecConfig[] mCodecConfigs = {mCodecConfigAAC, mCodecConfigLDAC};
        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mCodecConfigLDAC)
                        .setCodecsSelectableCapabilities(Arrays.asList(mCodecConfigs))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);
        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    public void updateState_codeTypeAAC_disablePreference() {
        BluetoothCodecConfig[] mCodecConfigs = {mCodecConfigAAC, mCodecConfigLDAC};
        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mCodecConfigAAC)
                        .setCodecsSelectableCapabilities(Arrays.asList(mCodecConfigs))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);
        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isFalse();
    }

    @Test
    public void updateState_codecTypeLHDCV5_enablePreference() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_96000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);
        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    public void updateState_codecTypeLHDCV5_unsupportedSampleRate_disablesPreference() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        // SAMPLE_RATE_88200 is unsupported for LHDC V5
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_88200);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);
        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isFalse();
        assertThat(mPreference.getSummary()).isEqualTo("");
    }

    @Test
    public void writeConfigurationValues_codecTypeLHDCV5_checkValues() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0L);
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_48000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        org.mockito.Mockito.clearInvocations(mA2dpConfigStore);

        int[] validIndices = {1, 2, 3, 4, 5, 6, 7, 9};
        for (int index : validIndices) {
            mController.writeConfigurationValues(index);
            verify(mA2dpConfigStore).setCodecSpecific1Value(0x8000L | index);
        }
    }

    @Test
    public void writeConfigurationValues_codecTypeLHDCV5_preservesBits() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x12345678L);
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_96000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        mController.writeConfigurationValues(5);
        verify(mA2dpConfigStore).setCodecSpecific1Value(0x12349605L);
    }

    @Test
    public void writeConfigurationValues_codecTypeLDAC_checkValues() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_SONY_LDAC);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0L);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        for (int i = 0; i < 4; i++) {
            mController.writeConfigurationValues(i);
            verify(mA2dpConfigStore).setCodecSpecific1Value(1000L + i);
        }
    }

    @Test
    public void writeConfigurationValues_codecTypeLDAC_preservesBits() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_SONY_LDAC);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x12345678L);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        mController.writeConfigurationValues(2);
        verify(mA2dpConfigStore).setCodecSpecific1Value(1002L);
    }

    @Test
    public void convertCfgToBtnIndex_codecTypeLHDCV5_verifyIndex() {
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);

        // Valid configs
        for (int i = 0; i < 10; i++) {
            assertThat(mController.convertCfgToBtnIndex(0x8000 | i, mockType)).isEqualTo(i);
        }

        // Invalid config (no magic tag)
        assertThat(mController.convertCfgToBtnIndex(1005, mockType))
                .isEqualTo(QualityDialogConfig.getDefaultIndexForCodecType(mockType));

        // Invalid config (index out of bounds)
        assertThat(mController.convertCfgToBtnIndex(0x8000 | 10, mockType))
                .isEqualTo(QualityDialogConfig.getDefaultIndexForCodecType(mockType));
    }

    @Test
    public void convertCfgToBtnIndex_codecTypeLDAC_verifyIndex() {
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_SONY_LDAC);

        // Valid configs
        for (int i = 0; i < 4; i++) {
            assertThat(mController.convertCfgToBtnIndex(1000 + i, mockType)).isEqualTo(i);
        }

        // Invalid configs
        assertThat(mController.convertCfgToBtnIndex(5, mockType))
                .isEqualTo(mController.getDefaultIndex());
        assertThat(mController.convertCfgToBtnIndex(1004, mockType))
                .isEqualTo(mController.getDefaultIndex());
    }

    @Test
    public void getSelectableIndex_codecTypeLHDCV5_noLimit_returnsTenOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x000L); // Max limit 1000k (0x00 << 4)
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_48000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        assertThat(mController.getSelectableIndex()).hasSize(8);
        assertThat(mController.getSelectableIndex()).containsExactly(1, 2, 3, 4, 5, 6, 7, 9);
    }

    @Test
    public void getSelectableIndex_codecTypeLHDCV5_limit900k_returnsNineOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x300L); // Max limit 900k (0x30 << 4)
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_48000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        assertThat(mController.getSelectableIndex()).hasSize(8);
        assertThat(mController.getSelectableIndex()).containsExactly(1, 2, 3, 4, 5, 6, 7, 9);
    }

    @Test
    public void getSelectableIndex_codecTypeLHDCV5_limit500k_returnsEightOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x200L); // Max limit 500k (0x20 << 4)
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_48000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        assertThat(mController.getSelectableIndex()).hasSize(7);
        assertThat(mController.getSelectableIndex()).containsExactly(1, 2, 3, 4, 5, 6, 9);
    }

    @Test
    public void getSelectableIndex_codecTypeLHDCV5_limit400k_returnsSevenOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x100L); // Max limit 400k (0x10 << 4)
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_48000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        assertThat(mController.getSelectableIndex()).hasSize(6);
        assertThat(mController.getSelectableIndex()).containsExactly(1, 2, 3, 4, 5, 9);
    }

    @Test
    public void getSelectableIndex_codecTypeLDAC_returnsFourOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_SONY_LDAC);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        assertThat(mController.getSelectableIndex()).hasSize(4);
        assertThat(mController.getSelectableIndex()).containsExactly(0, 1, 2, 3);
    }

    @Test
    public void getSelectableIndex_codecTypeLHDCV5_highSampleRate_returnsSevenOptions() {
        BluetoothCodecConfig mockConfig = org.mockito.Mockito.mock(BluetoothCodecConfig.class);
        BluetoothCodecType mockType = org.mockito.Mockito.mock(BluetoothCodecType.class);
        when(mockType.getCodecId()).thenReturn(BluetoothCodecType.CODEC_ID_LHDCV5);
        when(mockConfig.getExtendedCodecType()).thenReturn(mockType);
        when(mockConfig.getCodecSpecific1()).thenReturn(0x000L); // Max limit 1000k (0x00 << 4)
        when(mockConfig.getSampleRate()).thenReturn(BluetoothCodecConfig.SAMPLE_RATE_96000);

        mCodecStatus =
                new BluetoothCodecStatus.Builder()
                        .setCodecConfig(mockConfig)
                        .setCodecsSelectableCapabilities(Arrays.asList(mockConfig))
                        .build();
        when(mBluetoothA2dp.getCodecStatus(mActiveDevice)).thenReturn(mCodecStatus);
        mController.onBluetoothServiceConnected(mBluetoothA2dp);

        // Under 96kHz, options 0, 1, 2 are disabled by policy, 3-8 are selectable, 9 is Auto
        assertThat(mController.getSelectableIndex()).hasSize(7);
        assertThat(mController.getSelectableIndex()).containsExactly(3, 4, 5, 6, 7, 8, 9);
    }
}
