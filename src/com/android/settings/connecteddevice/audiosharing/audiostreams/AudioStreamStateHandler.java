/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.connecteddevice.audiosharing.audiostreams;

import static android.text.Spanned.SPAN_EXCLUSIVE_INCLUSIVE;

import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;

import com.android.settings.overlay.FeatureFactory;
import com.android.settingslib.Utils;
import com.android.settingslib.bluetooth.BluetoothUtils;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;
import com.android.settingslib.utils.ThreadUtils;

class AudioStreamStateHandler {
    private static final String TAG = "AudioStreamStateHandler";
    private static final boolean DEBUG = BluetoothUtils.D;
    @VisibleForTesting static final int EMPTY_STRING_RES = 0;

    final Handler mHandler = new Handler(Looper.getMainLooper());
    final MetricsFeatureProvider mMetricsFeatureProvider =
            FeatureFactory.getFeatureFactory().getMetricsFeatureProvider();
    AudioStreamsRepository mAudioStreamsRepository = AudioStreamsRepository.getInstance();

    AudioStreamStateHandler() {}

    void handleStateChange(
            @Nullable AudioStreamStateHandler prevStateHandler,
            AudioStreamPreference preference,
            AudioStreamsProgressCategoryController controller,
            AudioStreamsHelper helper,
            AudioStreamScanHelper scanHelper) {
        var newState = getStateEnum();
        if (preference.getAudioStreamState() == newState) {
            return;
        }
        if (DEBUG) {
            Log.d(
                    TAG,
                    "moveToState() : moving preference : ["
                            + preference.getAudioStreamBroadcastId()
                            + ", "
                            + preference.getAudioStreamBroadcastName()
                            + "] from state : "
                            + preference.getAudioStreamState()
                            + " to state : "
                            + newState);
        }
        if (prevStateHandler != null) {
            prevStateHandler.onExit(scanHelper, newState);
        }

        preference.setAudioStreamState(newState);

        onEnter(preference, controller, helper, scanHelper);

        // Update UI
        ThreadUtils.postOnMainThread(
                () -> {
                    if (shouldRemovePreference()) {
                        controller.removePreference(preference);
                        return;
                    }
                    CharSequence dynamicSummary = getDynamicSummary(preference, helper);
                    String summary =
                            getSummary() != EMPTY_STRING_RES
                                    ? preference.getContext().getString(getSummary())
                                    : "";
                    CharSequence finalSummary = dynamicSummary != null ? dynamicSummary : summary;
                    if (newState
                            == AudioStreamsProgressCategoryController.AudioStreamState
                                    .ADD_SOURCE_BAD_CODE) {
                        SpannableString summarySpan = new SpannableString(finalSummary);
                        int colorError = Utils.getColorErrorDefaultColor(preference.getContext());
                        summarySpan.setSpan(
                                new ForegroundColorSpan(colorError),
                                0,
                                finalSummary.length(),
                                SPAN_EXCLUSIVE_INCLUSIVE);
                        preference.setSummary(summarySpan);
                    } else {
                        preference.setSummary(finalSummary);
                    }
                    preference.setIsConnected(
                            newState
                                            == AudioStreamsProgressCategoryController
                                                    .AudioStreamState.SOURCE_ADDED
                                    || (BluetoothUtils.isAudioSharingHysteresisModeFixAvailable(
                                                    preference.getContext())
                                            && newState
                                                    == AudioStreamsProgressCategoryController
                                                            .AudioStreamState.SOURCE_PRESENT));
                    preference.setOnPreferenceClickListener(getOnClickListener(controller));
                });
    }

    /**
     * Perform action related to the audio stream state (e.g, addSource) This method is intended to
     * be optionally overridden by subclasses to provide custom behavior based on the audio stream
     * state change.
     */
    void onEnter(
            AudioStreamPreference preference,
            AudioStreamsProgressCategoryController controller,
            AudioStreamsHelper helper,
            AudioStreamScanHelper scanHelper) {}

    /**
     * Perform action when exiting one state.
     */
    void onExit(AudioStreamScanHelper scanHelper,
            AudioStreamsProgressCategoryController.AudioStreamState newState) {
    }

    /**
     * The preference summary for the audio stream state (e.g, Scanning...) This method is intended
     * to be optionally overridden.
     */
    @StringRes
    int getSummary() {
        return EMPTY_STRING_RES;
    }

    /**
     * The dynamic preference summary for the audio stream state. This method is intended
     * to be optionally overridden.
     */
    @Nullable
    CharSequence getDynamicSummary(AudioStreamPreference preference, AudioStreamsHelper helper) {
        return null;
    }

    /**
     * The preference on click event for the audio stream state (e.g, open up a dialog) This method
     * is intended to be optionally overridden.
     */
    @Nullable
    Preference.OnPreferenceClickListener getOnClickListener(
            AudioStreamsProgressCategoryController controller) {
        return null;
    }

    /**
     * Indicates if the preference should be removed from the screen when the state is reached.
     */
    boolean shouldRemovePreference() {
        return false;
    }

    /** Subclasses should always override. */
    AudioStreamsProgressCategoryController.AudioStreamState getStateEnum() {
        return AudioStreamsProgressCategoryController.AudioStreamState.UNKNOWN;
    }

    @VisibleForTesting
    void setAudioStreamsRepositoryForTesting(AudioStreamsRepository repository) {
        mAudioStreamsRepository = repository;
    }
}
