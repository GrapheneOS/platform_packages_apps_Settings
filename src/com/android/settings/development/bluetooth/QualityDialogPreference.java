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

import android.bluetooth.BluetoothCodecType;
import android.content.Context;
import android.util.AttributeSet;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.annotation.Nullable;

import com.android.settings.R;

/** Dialog preference to set the Bluetooth A2DP config of LDAC/LHDCv5 quality */
public class QualityDialogPreference extends BaseBluetoothDialogPreference
        implements RadioGroup.OnCheckedChangeListener {

    private static final String TAG = "BtQualityPref";

    @Nullable
    private BluetoothCodecType mCurrentCodecType =
            BluetoothCodecType.createFromId(BluetoothCodecType.CODEC_ID_SONY_LDAC);

    private int mDefaultIndex = QualityDialogConfig.LDAC_DEFAULT_INDEX;

    public QualityDialogPreference(Context context) {
        super(context);
    }

    public QualityDialogPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public QualityDialogPreference(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public QualityDialogPreference(
            Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    @Override
    protected int getRadioButtonGroupId() {
        return R.id.bluetooth_audio_quality_radio_group;
    }

    @Override
    protected int getDefaultIndex() {
        Log.d(
                TAG,
                "getDefaultIndex: "
                        + mDefaultIndex
                        + " (codecType="
                        + codecTypeToString(mCurrentCodecType)
                        + ")");
        return mDefaultIndex;
    }

    /**
     * Sets the Bluetooth codec type for this dialog preference.
     *
     * @param codecType the codec type to set
     * @return true if the codec type is supported and setup is successful, false otherwise
     */
    public boolean setCodecType(@Nullable BluetoothCodecType codecType) {
        if (!QualityDialogConfig.isSupportedCodecType(codecType)) {
            // Clear cached dialog data so stale options cannot leak across codec switches.
            resetDialogState(codecType);
            Log.w(TAG, "setCodecType: unsupported codec type=" + codecTypeToString(codecType));
            return false;
        }

        if (!mRadioButtonIds.isEmpty() && isSameCodecType(mCurrentCodecType, codecType)) {
            Log.d(
                    TAG,
                    "setCodecType: codec type did not change ("
                            + codecTypeToString(codecType)
                            + "), preserving IDs");
            return true;
        }

        Log.d(TAG, "setCodecType: " + codecTypeToString(codecType));

        mCurrentCodecType = codecType;
        mDefaultIndex = getDefaultIndexForCodecType(codecType);
        resetDialogState(codecType);

        Context context = getContext();
        String[] titles;
        String[] summaries;
        if (QualityDialogConfig.isLhdcv5CodecType(codecType)) {
            titles = context.getResources().getStringArray(
                    R.array.bluetooth_a2dp_codec_lhdc_playback_quality_titles);
            summaries = context.getResources().getStringArray(
                    R.array.bluetooth_a2dp_codec_lhdc_playback_quality_summaries);
        } else if (QualityDialogConfig.isLdacCodecType(codecType)) {
            titles = context.getResources().getStringArray(
                    com.android.settingslib.R.array
                            .bluetooth_a2dp_codec_ldac_playback_quality_titles);
            summaries = context.getResources().getStringArray(
                    com.android.settingslib.R.array
                            .bluetooth_a2dp_codec_ldac_playback_quality_summaries);
        } else {
            // Unsupported codecs must not silently fall through to LDAC resources.
            resetDialogState(codecType);
            Log.e(
                    TAG,
                    "setCodecType: no dialog arrays for codec type="
                            + codecTypeToString(codecType));
            return false;
        }

        // Validate overlay arrays before enabling the dialog to prevent rendering
        // out-of-sync entries.
        if (titles.length != summaries.length
                || titles.length != QualityDialogConfig.getOptionCountForCodecType(codecType)) {
            Log.e(
                    TAG,
                    "setCodecType: invalid option arrays for "
                            + codecTypeToString(codecType)
                            + " (titles="
                            + titles.length
                            + ", summaries="
                            + summaries.length
                            + ")");
            resetDialogState(codecType);
            return false;
        }

        for (int i = 0; i < titles.length; i++) {
            int id = View.generateViewId();
            mRadioButtonIds.add(id);
            mRadioButtonStrings.add(titles[i]);
            mSummaryStrings.add(summaries[i]);
        }
        return true;
    }

    @Override
    protected void onBindDialogView(View view) {
        Log.d(TAG, "onBindDialogView");
        RadioGroup radioGroup = view.findViewById(getRadioButtonGroupId());
        if (radioGroup != null) {
            radioGroup.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(getContext());
            for (int i = 0; i < mRadioButtonIds.size(); i++) {
                RadioButton radioButton =
                        (RadioButton)
                                inflater.inflate(
                                        R.layout.preference_widget_dialog_radiobutton,
                                        radioGroup,
                                        false);
                radioButton.setId(mRadioButtonIds.get(i));
                radioGroup.addView(radioButton);
                Log.d(TAG, "inflated and added RadioButton ID: " + mRadioButtonIds.get(i));
            }
        }
        super.onBindDialogView(view);
    }

    @Override
    public void onCheckedChanged(RadioGroup group, int checkedId) {
        Log.d(TAG, "onCheckedChanged: checkedId=" + checkedId);
        int index = mRadioButtonIds.indexOf(checkedId);
        Log.d(TAG, "matched index: " + index + " in mRadioButtonIds: " + mRadioButtonIds);
        super.onCheckedChanged(group, checkedId);
    }

    private int getDefaultIndexForCodecType(@Nullable BluetoothCodecType codecType) {
        return QualityDialogConfig.getDefaultIndexForCodecType(codecType);
    }

    private void resetDialogState(@Nullable BluetoothCodecType codecType) {
        mCurrentCodecType = codecType;
        mDefaultIndex =
                QualityDialogConfig.isSupportedCodecType(codecType)
                        ? getDefaultIndexForCodecType(codecType)
                        : 0;
        mRadioButtonIds.clear();
        mRadioButtonStrings.clear();
        mSummaryStrings.clear();
    }

    private boolean isSameCodecType(
            @Nullable BluetoothCodecType first, @Nullable BluetoothCodecType second) {
        if (first == null && second == null) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        return first.getCodecId() == second.getCodecId();
    }

    private String codecTypeToString(@Nullable BluetoothCodecType codecType) {
        return QualityDialogConfig.codecTypeToString(codecType);
    }
}
