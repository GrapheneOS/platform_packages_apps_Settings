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

import android.bluetooth.BluetoothCodecConfig;
import android.bluetooth.BluetoothCodecType;
import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settingslib.core.lifecycle.Lifecycle;

import java.util.ArrayList;
import java.util.List;

/** Dialog preference controller to set the Bluetooth A2DP config of quality */
public class QualityDialogPreferenceController extends AbstractBluetoothDialogPreferenceController {

    private static final String KEY = "bluetooth_a2dp_codec_playback_quality";
    private static final String TAG = "BtQualityCtr";

    private static final int LHDCV5_QUALITY_INDEX_MASK = 0xC000;
    private static final int LHDCV5_QUALITY_INDEX_TAG = 0x8000;
    private static final int LHDCV5_QUALITY_INDEX_VALUE_MASK = 0xFF;
    private static final int LHDCV5_LOW3_INDEX = 3;
    private static final int LHDCV5_HIGH_INDEX = 7;
    private static final int LHDCV5_HIGH1_INDEX = 8;

    private static final long LHDC_PEER_MAX_BITRATE_MASK = 0xF00L;
    private static final long LHDCV5_MAX_BIT_RATE_400K = 0x10L;
    private static final long LHDCV5_MAX_BIT_RATE_500K = 0x20L;
    private static final long LHDCV5_MAX_BIT_RATE_900K = 0x30L;

    private static final long LHDC_PEER_MIN_BITRATE_MASK = 0xF0000L;
    private static final long LHDCV5_MIN_BIT_RATE_160K = 0x40L;
    private static final long LHDCV5_MIN_BIT_RATE_256K = 0x80L;
    private static final long LHDCV5_MIN_BIT_RATE_400K = 0xC0L;

    public QualityDialogPreferenceController(
            Context context, Lifecycle lifecycle, A2dpConfigStore store) {
        super(context, lifecycle, store);
    }

    @Override
    public String getPreferenceKey() {
        return KEY;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        ((BaseBluetoothDialogPreference) mPreference).setCallback(this);
    }

    @Override
    protected void writeConfigurationValues(final int index) {
        Log.d(TAG, "writeConfigurationValues: index=" + index);

        final BluetoothCodecConfig currentConfig = getCurrentCodecConfig();
        if (currentConfig == null) {
            Log.e(TAG, "writeConfigurationValues: current config is null");
            return;
        }
        final BluetoothCodecType codecType = currentConfig.getExtendedCodecType();
        if (QualityDialogConfig.isLdacCodecType(codecType)) {
            // Reject invalid indexes explicitly so a stale UI event cannot silently
            // rewrite LDAC state in codecSpecific1.
            if (!isSelectableIndexForCurrentConfig(index, currentConfig)) {
                Log.e(TAG, "writeConfigurationValues: invalid LDAC index=" + index);
                return;
            }
            long codecSpecific1Value = 1000 + index;
            Log.d(TAG, "LDAC: set codecSpecific1 to " + codecSpecific1Value);
            mA2dpConfigStore.setCodecSpecific1Value(codecSpecific1Value);
            return;
        }

        if (QualityDialogConfig.isLhdcv5CodecType(codecType)) {
            // Reject indexes outside the current LHDCV5 policy window to prevent
            // non-UI callers from forcing an unsupported quality level.
            if (!isSelectableIndexForCurrentConfig(index, currentConfig)) {
                Log.e(TAG, "writeConfigurationValues: invalid LHDCV5 index=" + index);
                return;
            }
            long codecSpecific1Value = mA2dpConfigStore.getCodecSpecific1Value();
            // Preserve non-quality bits in codecSpecific1
            codecSpecific1Value &= ~LHDCV5_QUALITY_INDEX_MASK;
            codecSpecific1Value &= ~LHDCV5_QUALITY_INDEX_VALUE_MASK;
            codecSpecific1Value |= LHDCV5_QUALITY_INDEX_TAG;
            codecSpecific1Value |= index;
            Log.d(
                    TAG,
                    "LHDCv5: set codecSpecific1 to "
                            + codecSpecific1Value
                            + " (0x"
                            + Long.toHexString(codecSpecific1Value)
                            + ")");
            mA2dpConfigStore.setCodecSpecific1Value(codecSpecific1Value);
            return;
        }

        Log.e(
                TAG,
                "writeConfigurationValues: unsupported codec type=" + codecTypeToString(codecType));
    }

    @Override
    protected int getCurrentIndexByConfig(BluetoothCodecConfig config) {
        if (config == null) {
            Log.e(TAG, "Unable to get current config index. Config is null.");
            return getDefaultIndex();
        }

        BluetoothCodecType codecType = config.getExtendedCodecType();
        Log.d(
                TAG,
                "getCurrentIndexByConfig: codecType="
                        + codecTypeToString(codecType)
                        + ", codecSpecific1="
                        + config.getCodecSpecific1()
                        + " (0x"
                        + Long.toHexString(config.getCodecSpecific1())
                        + ")");
        return convertCfgToBtnIndex((int) config.getCodecSpecific1(), codecType);
    }

    @Override
    public List<Integer> getSelectableIndex() {
        final BluetoothCodecConfig currentConfig = getCurrentCodecConfig();
        if (currentConfig == null) {
            Log.e(TAG, "getSelectableIndex: current config is null");
            return new ArrayList<>();
        }

        BluetoothCodecType codecType = currentConfig.getExtendedCodecType();
        int numOptions = QualityDialogConfig.getOptionCountForCodecType(codecType);
        if (numOptions == 0) {
            Log.e(
                    TAG,
                    "getSelectableIndex: unsupported codec type=" + codecTypeToString(codecType));
            return new ArrayList<>();
        }

        List<Integer> selectableIndex = new ArrayList<>();
        for (int i = 0; i < numOptions; i++) {
            if (isSelectableIndexForCurrentConfig(i, currentConfig)) {
                selectableIndex.add(i);
            }
        }
        return selectableIndex;
    }

    @Override
    public void updateState(Preference preference) {
        final BluetoothCodecConfig currentConfig = getCurrentCodecConfig();
        final QualityDialogPreference qualityPreference = (QualityDialogPreference) preference;

        if (currentConfig != null) {
            BluetoothCodecType codecType = currentConfig.getExtendedCodecType();

            if (QualityDialogConfig.isSupportedCodecType(codecType)) {
                if (QualityDialogConfig.isLhdcv5CodecType(codecType)
                        && !hasSupportedLhdcv5SampleRate(currentConfig, true)) {
                    Log.e(TAG, "updateState: LHDCV5 unsupported sample rate");
                    qualityPreference.setCodecType(null);
                    preference.setEnabled(false);
                    preference.setSummary("");
                    return;
                }
                // Only enable the preference if the dialog model is successfully rebuilt,
                // preventing stale summaries when overlays or codec IDs are inconsistent.
                boolean configured = qualityPreference.setCodecType(codecType);
                preference.setEnabled(configured);
                if (configured) {
                    // Populate dialog entries before refreshSummary() runs
                    // so summary generation sees valid data.
                    super.updateState(preference);
                } else {
                    preference.setSummary("");
                }
                return;
            }

            // Clear cached entries when the active codec is unsupported
            // so stale options do not survive.
            qualityPreference.setCodecType(codecType);
        }

        preference.setEnabled(false);
        preference.setSummary("");
    }

    @Override
    public void onHDAudioEnabled(boolean enabled) {
        mPreference.setEnabled(false);
    }

    @VisibleForTesting
    int convertCfgToBtnIndex(int config, @Nullable BluetoothCodecType codecType) {
        Log.d(
                TAG,
                "convertCfgToBtnIndex: config=0x"
                        + Integer.toHexString(config)
                        + ", codecType="
                        + codecTypeToString(codecType));
        if (QualityDialogConfig.isLdacCodecType(codecType)) {
            int index = config - 1000;
            if (!isValidIndexForCodecType(index, codecType)) {
                index = getDefaultIndexForCodecType(codecType);
                Log.d(TAG, "LDAC mismatch, fallback to default: " + index);
            } else {
                Log.d(TAG, "LDAC matched index: " + index);
            }
            return index;
        }

        if (QualityDialogConfig.isLhdcv5CodecType(codecType)) {
            if ((config & LHDCV5_QUALITY_INDEX_MASK) == LHDCV5_QUALITY_INDEX_TAG) {
                int index = config & LHDCV5_QUALITY_INDEX_VALUE_MASK;
                if (isValidIndexForCodecType(index, codecType)) {
                    Log.d(TAG, "LHDCv5 matched index: " + index);
                    return index;
                }
            }

            int index = getDefaultIndexForCodecType(codecType);
            Log.d(TAG, "LHDCv5 mismatch, fallback to default: " + index);
            return index;
        }

        Log.e(TAG, "convertCfgToBtnIndex: unsupported codec type=" + codecTypeToString(codecType));
        return QualityDialogConfig.getDefaultIndexForCodecType(codecType);
    }

    private int getDefaultIndexForCodecType(@Nullable BluetoothCodecType codecType) {
        return QualityDialogConfig.getDefaultIndexForCodecType(codecType);
    }

    private boolean isValidIndexForCodecType(int index, @Nullable BluetoothCodecType codecType) {
        return index >= 0 && index < QualityDialogConfig.getOptionCountForCodecType(codecType);
    }

    private boolean isSelectableIndexForCodecType(
            int index, @Nullable BluetoothCodecType codecType) {
        return QualityDialogConfig.isSelectableIndexForCodecType(index, codecType);
    }

    private boolean isSelectableIndexForCurrentConfig(
            int index, BluetoothCodecConfig currentConfig) {
        if (currentConfig == null) {
            return false;
        }

        final BluetoothCodecType codecType = currentConfig.getExtendedCodecType();
        if (QualityDialogConfig.isLdacCodecType(codecType)) {
            return isSelectableIndexForCodecType(index, codecType);
        }

        if (QualityDialogConfig.isLhdcv5CodecType(codecType)) {
            if (!isSelectableIndexForCodecType(index, codecType)) {
                return false;
            }

            if (!hasSupportedLhdcv5SampleRate(currentConfig, true)) {
                return false;
            }

            if (index == QualityDialogConfig.LHDCV5_DEFAULT_INDEX) {
                return true;
            }

            // Clamp the manual LHDCV5 options with the peer bitrate window first,
            // then apply the higher-priority sample-rate product policy.
            final int sampleRate = getHighestSampleRate(currentConfig);
            final int minSupportedQuality =
                    Math.max(
                            getLhdcv5MinSupportedQuality(currentConfig),
                            getLhdcv5MinSupportedQualityForSampleRate(sampleRate));
            final int maxSupportedQuality =
                    Math.min(
                            getLhdcv5MaxSupportedQuality(currentConfig),
                            getLhdcv5MaxSupportedQualityForSampleRate(sampleRate));
            if (minSupportedQuality > maxSupportedQuality) {
                Log.e(
                        TAG,
                        "isSelectableIndexForCurrentConfig: invalid LHDCV5 range for sampleRate="
                                + sampleRateToString(sampleRate)
                                + " min="
                                + minSupportedQuality
                                + " max="
                                + maxSupportedQuality);
                return false;
            }
            return index >= minSupportedQuality && index <= maxSupportedQuality;
        }

        return false;
    }

    private int getLhdcv5MinSupportedQuality(BluetoothCodecConfig currentConfig) {
        final long peerMinBitrate =
                (currentConfig.getCodecSpecific1() & LHDC_PEER_MIN_BITRATE_MASK) >> 12;
        if (peerMinBitrate == LHDCV5_MIN_BIT_RATE_160K) {
            return 1;
        }
        if (peerMinBitrate == LHDCV5_MIN_BIT_RATE_256K) {
            return 3;
        }
        if (peerMinBitrate == LHDCV5_MIN_BIT_RATE_400K) {
            return 5;
        }
        return 0;
    }

    private int getLhdcv5MaxSupportedQuality(BluetoothCodecConfig currentConfig) {
        final long peerMaxBitrate =
                (currentConfig.getCodecSpecific1() & LHDC_PEER_MAX_BITRATE_MASK) >> 4;
        if (peerMaxBitrate == LHDCV5_MAX_BIT_RATE_400K) {
            return 5;
        }
        if (peerMaxBitrate == LHDCV5_MAX_BIT_RATE_500K) {
            return 6;
        }
        if (peerMaxBitrate == LHDCV5_MAX_BIT_RATE_900K) {
            return 7;
        }
        return 8;
    }

    private int getLhdcv5MinSupportedQualityForSampleRate(int sampleRate) {
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_96000
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_192000) {
            return LHDCV5_LOW3_INDEX;
        }
        return QualityDialogConfig.LHDCV5_LOW0_INDEX;
    }

    private int getLhdcv5MaxSupportedQualityForSampleRate(int sampleRate) {
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_44100
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_48000) {
            return LHDCV5_HIGH_INDEX;
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_96000
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_192000) {
            return LHDCV5_HIGH1_INDEX;
        }
        return QualityDialogConfig.LHDCV5_LOW0_INDEX - 1;
    }

    private boolean hasSupportedLhdcv5SampleRate(
            BluetoothCodecConfig currentConfig, boolean logIfUnsupported) {
        final int sampleRate = getHighestSampleRate(currentConfig);
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_44100
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_48000
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_96000
                || sampleRate == BluetoothCodecConfig.SAMPLE_RATE_192000) {
            return true;
        }
        if (logIfUnsupported) {
            Log.e(TAG, "Unsupported LHDCV5 sample rate=" + sampleRateToString(sampleRate));
        }
        return false;
    }

    private String sampleRateToString(int sampleRate) {
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_44100) {
            return "44.1kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_48000) {
            return "48kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_88200) {
            return "88.2kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_96000) {
            return "96kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_176400) {
            return "176.4kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_192000) {
            return "192kHz";
        }
        if (sampleRate == BluetoothCodecConfig.SAMPLE_RATE_NONE) {
            return "none";
        }
        return "0x" + Integer.toHexString(sampleRate);
    }

    private String codecTypeToString(@Nullable BluetoothCodecType codecType) {
        return QualityDialogConfig.codecTypeToString(codecType);
    }
}
