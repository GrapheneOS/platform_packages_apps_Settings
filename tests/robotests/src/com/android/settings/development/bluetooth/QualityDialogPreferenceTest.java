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

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothCodecConfig;
import android.bluetooth.BluetoothCodecType;
import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RadioGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class QualityDialogPreferenceTest {

    private Context mContext;
    private QualityDialogPreference mPreference;
    private BluetoothCodecType mCodecTypeLDAC;
    private BluetoothCodecType mCodecTypeLHDCV5;
    private BluetoothCodecType mCodecTypeAAC;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mPreference = new QualityDialogPreference(mContext);

        mCodecTypeLDAC = BluetoothCodecType.createFromId(BluetoothCodecType.CODEC_ID_SONY_LDAC);
        mCodecTypeLHDCV5 = BluetoothCodecType.createFromId(BluetoothCodecType.CODEC_ID_LHDCV5);
        mCodecTypeAAC =
                BluetoothCodecType.createFromType(BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC);
    }

    @Test
    public void setCodecType_codecTypeLDAC_loadsLDACResources() {
        boolean result = mPreference.setCodecType(mCodecTypeLDAC);

        assertThat(result).isTrue();
        assertThat(mPreference.getDefaultIndex()).isEqualTo(QualityDialogConfig.LDAC_DEFAULT_INDEX);
    }

    @Test
    public void setCodecType_codecTypeLHDCV5_loadsLHDCResources() {
        boolean result = mPreference.setCodecType(mCodecTypeLHDCV5);

        assertThat(result).isTrue();
        assertThat(mPreference.getDefaultIndex())
                .isEqualTo(QualityDialogConfig.LHDCV5_DEFAULT_INDEX);
    }

    @Test
    public void setCodecType_unsupportedCodec_returnsFalseAndResets() {
        // First set to a valid codec to cache state
        mPreference.setCodecType(mCodecTypeLDAC);

        // Transition to an unsupported codec
        boolean result = mPreference.setCodecType(mCodecTypeAAC);

        assertThat(result).isFalse();
        // Verifying that the preference has been cleanly reset to defaults
        assertThat(mPreference.getDefaultIndex()).isEqualTo(0);
    }

    @Test
    public void setCodecType_mismatchedArrayLengths_returnsFalseAndResets() {
        // Use Mockito to spy on the context and mock resources to return mismatched arrays
        Context spyContext = spy(mContext);
        Resources mockResources = mock(Resources.class);
        doReturn(mockResources).when(spyContext).getResources();

        // Stub LHDC V5 resources to have mismatched lengths
        String[] mockTitles = {"Title 1", "Title 2"};
        String[] mockSummaries = {"Summary 1"}; // length 1 instead of 2

        when(mockResources.getStringArray(
                        com.android.settings.R.array
                                .bluetooth_a2dp_codec_lhdc_playback_quality_titles))
                .thenReturn(mockTitles);
        when(mockResources.getStringArray(
                        com.android.settings.R.array
                                .bluetooth_a2dp_codec_lhdc_playback_quality_summaries))
                .thenReturn(mockSummaries);

        QualityDialogPreference preferenceWithMockContext = new QualityDialogPreference(spyContext);

        // Attempt to set LHDC V5 type
        boolean result = preferenceWithMockContext.setCodecType(mCodecTypeLHDCV5);

        assertThat(result).isFalse();
        assertThat(preferenceWithMockContext.getDefaultIndex()).isEqualTo(9);
    }

    @Test
    public void onBindDialogView_inflatesLDACRadioButtons() {
        mPreference.setCodecType(mCodecTypeLDAC);

        // Set up the view structure containing a RadioGroup
        FrameLayout parentView = new FrameLayout(mContext);
        RadioGroup radioGroup = new RadioGroup(mContext);
        radioGroup.setId(com.android.settings.R.id.bluetooth_audio_quality_radio_group);
        parentView.addView(radioGroup);

        mPreference.onBindDialogView(parentView);

        // Verify that 4 radio buttons were dynamically inflated and added
        assertThat(radioGroup.getChildCount()).isEqualTo(QualityDialogConfig.LDAC_OPTION_COUNT);
        for (int i = 0; i < radioGroup.getChildCount(); i++) {
            View child = radioGroup.getChildAt(i);
            assertThat(child).isInstanceOf(android.widget.RadioButton.class);
        }
    }

    @Test
    public void onBindDialogView_inflatesLHDCV5RadioButtons() {
        mPreference.setCodecType(mCodecTypeLHDCV5);

        // Set up the view structure containing a RadioGroup
        FrameLayout parentView = new FrameLayout(mContext);
        RadioGroup radioGroup = new RadioGroup(mContext);
        radioGroup.setId(com.android.settings.R.id.bluetooth_audio_quality_radio_group);
        parentView.addView(radioGroup);

        mPreference.onBindDialogView(parentView);

        // Verify that 10 radio buttons were dynamically inflated and added
        assertThat(radioGroup.getChildCount()).isEqualTo(QualityDialogConfig.LHDCV5_OPTION_COUNT);
        for (int i = 0; i < radioGroup.getChildCount(); i++) {
            View child = radioGroup.getChildAt(i);
            assertThat(child).isInstanceOf(android.widget.RadioButton.class);
        }
    }
}
