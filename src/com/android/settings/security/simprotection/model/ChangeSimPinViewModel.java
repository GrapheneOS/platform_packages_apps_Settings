/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.security.simprotection.model;

import android.app.Application;
import android.telephony.PinResult;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.android.settings.security.simprotection.AutoManagedSimPinHelper;
import com.android.settingslib.utils.ThreadUtils;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.Callable;

/**
 * ViewModel for managing the multistep flow of changing a manual SIM PIN. Survives configuration
 * changes to ensure PIN entry and background tasks aren't lost.
 */
public class ChangeSimPinViewModel extends AndroidViewModel {
    private static final String TAG = "ChangeSimPinViewModel";

    public enum State {
        ENTER_CURRENT_PIN,
        ENTER_NEW_PIN,
        CONFIRM_NEW_PIN
    }

    public enum ErrorType {
        NONE,
        INVALID_FORMAT,
        MISMATCH,
        INCORRECT_PIN
    }

    private State mState = State.ENTER_CURRENT_PIN;
    private boolean mIsFlowActive = false;
    @Nullable private String mCurrentPin;
    @Nullable private String mNewPin;
    private int mSubId;
    private final AutoManagedSimPinHelper mHelper;

    private final MutableLiveData<SimPinViewModelEvent<DialogRequest>> mDialogRequest =
            new MutableLiveData<>();
    private final MutableLiveData<SimPinViewModelEvent<PinResult>> mPinChangeResult =
            new MutableLiveData<>();
    private final MutableLiveData<SimPinViewModelEvent<Boolean>> mCancelEvent =
            new MutableLiveData<>();

    public ChangeSimPinViewModel(@NonNull Application application) {
        super(application);
        mHelper = new AutoManagedSimPinHelper(application);
    }

    public LiveData<SimPinViewModelEvent<DialogRequest>> getDialogRequest() {
        return mDialogRequest;
    }

    public LiveData<SimPinViewModelEvent<PinResult>> getPinChangeResult() {
        return mPinChangeResult;
    }

    public LiveData<SimPinViewModelEvent<Boolean>> getCancelEvent() {
        return mCancelEvent;
    }

    /** Initiates the PIN change flow. */
    public void startChangePinFlow(int subId) {
        if (mIsFlowActive) {
            Log.w(TAG, "Attempted to start flow while another flow is active.");
            return;
        }
        mIsFlowActive = true;
        mSubId = subId;
        mState = State.ENTER_CURRENT_PIN;
        mCurrentPin = null;
        mNewPin = null;
        Futures.addCallback(
                mHelper.getPinAttemptsRemaining(mSubId),
                new FutureCallback<Integer>() {
                    @Override
                    public void onSuccess(@NonNull Integer attemptsRemaining) {
                        mDialogRequest.setValue(
                                new SimPinViewModelEvent<>(
                                        new DialogRequest(
                                                mState, ErrorType.NONE, attemptsRemaining)));
                    }

                    @Override
                    public void onFailure(@NonNull Throwable t) {
                        Log.e(TAG, "Failed to get PIN attempts", t);
                        // Fallback to not showing attempts
                        mDialogRequest.setValue(
                                new SimPinViewModelEvent<>(
                                        new DialogRequest(mState, ErrorType.NONE, 0)));
                    }
                },
                getApplication().getMainExecutor());
    }

    /** Called by the DialogFragment when the user presses OK. */
    public void handlePinEntered(@Nullable String pin) {
        boolean isPinValid = AutoManagedSimPinHelper.isPinValid(pin);
        if (!isPinValid) {
            mDialogRequest.setValue(
                    new SimPinViewModelEvent<>(
                            new DialogRequest(mState, ErrorType.INVALID_FORMAT, 0)));
            return;
        }

        if (mState == State.ENTER_CURRENT_PIN) {
            mCurrentPin = pin;
            mState = State.ENTER_NEW_PIN;
            mDialogRequest.setValue(
                    new SimPinViewModelEvent<>(new DialogRequest(mState, ErrorType.NONE, 0)));
        } else if (mState == State.ENTER_NEW_PIN) {
            mNewPin = pin;
            mState = State.CONFIRM_NEW_PIN;
            mDialogRequest.setValue(
                    new SimPinViewModelEvent<>(new DialogRequest(mState, ErrorType.NONE, 0)));
        } else if (mState == State.CONFIRM_NEW_PIN) {
            if (mNewPin == null || !mNewPin.equals(pin)) {
                mDialogRequest.setValue(
                        new SimPinViewModelEvent<>(
                                new DialogRequest(State.CONFIRM_NEW_PIN, ErrorType.MISMATCH, 0)));
            } else {
                tryChangeSimPin();
            }
        }
    }

    /** Called by the DialogFragment when the user presses Cancel. */
    public void handleEntryCancelled() {
        mIsFlowActive = false;
        resetState();
        mCancelEvent.setValue(new SimPinViewModelEvent<>(true));
    }

    private void resetState() {
        mState = State.ENTER_CURRENT_PIN;
        mCurrentPin = null;
        mNewPin = null;
    }

    private void tryChangeSimPin() {
        if (mCurrentPin == null || mNewPin == null) {
            Log.e(TAG, "Invalid state: Current or new PIN are uninitialized.");
            return;
        }

        TelephonyManager tm =
                getApplication()
                        .getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(mSubId);

        Callable<PinResult> changeSimPin = () -> tm.changeIccLockPin(mCurrentPin, mNewPin);
        ListenableFuture<PinResult> future = ThreadUtils.postOnBackgroundThread(changeSimPin);

        Futures.addCallback(
                future,
                new FutureCallback<PinResult>() {
                    @Override
                    public void onSuccess(PinResult result) {
                        if (result.getResult() != PinResult.PIN_RESULT_TYPE_SUCCESS) {
                            int attemptsRemaining = result.getAttemptsRemaining();
                            if (attemptsRemaining < 1) {
                                // At this point, the device would have automatically locked, no
                                // need to show the dialog.
                                handleEntryCancelled();
                                return;
                            }

                            mDialogRequest.setValue(
                                    new SimPinViewModelEvent<>(
                                            new DialogRequest(
                                                    State.ENTER_CURRENT_PIN,
                                                    ErrorType.INCORRECT_PIN,
                                                    attemptsRemaining)));
                        } else {
                            mIsFlowActive = false;
                            mPinChangeResult.setValue(new SimPinViewModelEvent<>(result));
                        }
                        resetState();
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        Log.w(TAG, "SIM PIN change failed: " + t.getMessage());
                        handleEntryCancelled();
                    }
                },
                getApplication().getMainExecutor());
    }

    /** Wrapper class to represent which dialog to show. */
    public static class DialogRequest {
        public final State state;
        public final ErrorType errorType;
        public final int attemptsRemaining;

        public DialogRequest(State state, ErrorType errorType, int attemptsRemaining) {
            this.state = state;
            this.errorType = errorType;
            this.attemptsRemaining = attemptsRemaining;
        }
    }
}
