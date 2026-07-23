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

import static com.google.common.base.Preconditions.checkNotNull;

import android.app.Application;
import android.os.OutcomeReceiver;
import android.security.Flags;
import android.telephony.PinResult;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.android.settings.R;
import com.android.settings.security.simprotection.AutoManagedSimPinHelper;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.function.Consumer;

/**
 * ViewModel orchestrating the toggle state flows of SIM PIN protection (Automatic or Manual).
 * Serves as the source of truth for the toggle's background processes and ensures
 * enrollment/unenrollment tasks survive configuration changes.
 */
public class SimPinToggleViewModel extends AndroidViewModel {
    private static final String TAG = "SimPinToggleVM";

    /** Defines the specific type of toggle flow currently active. */
    public enum ToggleFlow {
        NONE,
        TURNING_ON_MANUAL,
        TURNING_ON_AUTOMATIC,
        TURNING_OFF_MANUAL,
        TURNING_OFF_AUTOMATIC
    }

    /** Represents the specific outcome of a toggle flow. */
    public enum ResultCode {
        SUCCESS,
        ERROR,
        CANCELLED
    }

    /**
     * Represents the outcome of a toggle flow.
     *
     * @param flow The toggle flow that was executed.
     * @param resultCode The specific result code of the flow.
     */
    public record ToggleFlowResult(@NonNull ToggleFlow flow, @NonNull ResultCode resultCode) {}

    private ToggleFlow mActiveFlow = ToggleFlow.NONE;
    private int mSubId;
    private final AutoManagedSimPinHelper mHelper;
    private final TelephonyManager mTelephonyManager;

    private final MutableLiveData<SimPinViewModelEvent<ActionRequest>> mUiActionRequest =
            new MutableLiveData<>();
    private final MutableLiveData<SimPinViewModelEvent<ToggleFlowResult>> mFlowResult =
            new MutableLiveData<>();

    /**
     * Constructs the ViewModel and initializes necessary helpers.
     *
     * @param application The application context.
     */
    public SimPinToggleViewModel(@NonNull Application application) {
        super(application);
        mHelper = new AutoManagedSimPinHelper(application);
        mTelephonyManager = application.getSystemService(TelephonyManager.class);
    }

    @VisibleForTesting
    public SimPinToggleViewModel(
            @NonNull Application application,
            @NonNull AutoManagedSimPinHelper helper,
            @NonNull TelephonyManager telephonyManager) {
        super(application);
        mHelper = helper;
        mTelephonyManager = telephonyManager;
    }

    /**
     * Gets the LiveData stream for requesting UI actions (Dialogs, Biometrics).
     *
     * @return A LiveData containing routed UI action request events.
     */
    @NonNull
    public LiveData<SimPinViewModelEvent<ActionRequest>> getUiActionRequest() {
        return mUiActionRequest;
    }

    /**
     * Gets the LiveData stream reporting the success or failure of the overall toggle flow.
     *
     * @return A LiveData containing routed flow result events.
     */
    @NonNull
    public LiveData<SimPinViewModelEvent<ToggleFlowResult>> getFlowResult() {
        return mFlowResult;
    }

    /**
     * @return The currently active toggle flow.
     */
    @NonNull
    public ToggleFlow getActiveFlow() {
        return mActiveFlow;
    }

    /**
     * Initiates the process of enabling SIM PIN protection via the toggle.
     *
     * @param subId The subscription ID.
     * @param useAutoFlow Whether to use the automatic sim management.
     */
    public void startToggleOnFlow(int subId, boolean useAutoFlow) {
        if (mActiveFlow != ToggleFlow.NONE) {
            Log.w(TAG, "Attempted to start flow while another flow is active.");
            return;
        }

        mSubId = subId;
        if (useAutoFlow) {
            mActiveFlow = ToggleFlow.TURNING_ON_AUTOMATIC;
            enrollToAutoPinManagementWithPresetCheck();
        } else {
            mActiveFlow = ToggleFlow.TURNING_ON_MANUAL;
            requestShowEnterCurrentPinDialog();
        }
    }

    /**
     * Initiates the process of disabling SIM PIN protection via the toggle.
     *
     * @param subId The subscription ID.
     * @param isAuto Whether the SIM is currently enrolled in automatic mode.
     */
    public void startToggleOffFlow(int subId, boolean isAuto) {
        if (mActiveFlow != ToggleFlow.NONE) {
            Log.w(TAG, "Attempted to start flow while another flow is active.");
            return;
        }

        mSubId = subId;
        if (isAuto) {
            mActiveFlow = ToggleFlow.TURNING_OFF_AUTOMATIC;
            mUiActionRequest.setValue(
                    new SimPinViewModelEvent<>(new ActionRequest.PromptBiometrics()));
        } else {
            mActiveFlow = ToggleFlow.TURNING_OFF_MANUAL;
            requestShowEnterCurrentPinDialog();
        }
    }

    private class CheckPinEntryAttemptsCallback implements FutureCallback<Boolean> {
        private final String mDefaultPin;

        CheckPinEntryAttemptsCallback(String defaultPin) {
            mDefaultPin = defaultPin;
        }

        @Override
        public void onSuccess(Boolean attemptsBelowMinimum) {
            if (attemptsBelowMinimum) {
                requestShowEnterCurrentPinDialog();
            } else {
                Log.d(TAG, "Using default PIN for enrollment.");
                enrollToAutoPinManagement(mDefaultPin, /* isDefaultPin= */ true);
            }
        }

        @Override
        public void onFailure(Throwable t) {
            Log.w(TAG, "Failure check PIN entries left: " + t.getMessage());
            requestShowEnterCurrentPinDialog();
        }
    }

    private void enrollToAutoPinManagementWithPresetCheck() {
        mHelper.getCarrierPresetSimPin(
                mSubId,
                getApplication().getMainExecutor(),
                new Consumer<String>() {
                    @Override
                    public void accept(@Nullable String defaultPin) {
                        if (TextUtils.isEmpty(defaultPin)) {
                            // No default PIN - show dialog.
                            Log.d(TAG, "No default PIN, asking user.");
                            requestShowEnterCurrentPinDialog();
                        } else {
                            // Default PIN not empty - see if we can use it.
                            ListenableFuture<Boolean> future =
                                    mHelper.isNumberOfPinEntryAttemptsBelowMinimum(mSubId);
                            Futures.addCallback(
                                    future,
                                    new CheckPinEntryAttemptsCallback(defaultPin),
                                    getApplication().getMainExecutor());
                        }
                    }
                });
    }

    private void requestShowEnterCurrentPinDialog() {
        Futures.addCallback(
                mHelper.getPinAttemptsRemaining(mSubId),
                new FutureCallback<Integer>() {
                    @Override
                    public void onSuccess(@NonNull Integer attemptsRemaining) {
                        ActionRequest actionRequest =
                                attemptsRemaining <= 0
                                        ? new ActionRequest.ShowEnterCurrentPinDialog()
                                        : new ActionRequest.ShowEnterCurrentPinDialog(
                                                attemptsRemaining);
                        mUiActionRequest.setValue(new SimPinViewModelEvent<>(actionRequest));
                    }

                    @Override
                    public void onFailure(@NonNull Throwable t) {
                        Log.e(TAG, "Failed to get PIN attempts", t);
                        mUiActionRequest.setValue(
                                new SimPinViewModelEvent<>(
                                        new ActionRequest.ShowEnterCurrentPinDialog()));
                    }
                },
                getApplication().getMainExecutor());
    }

    /** Responds to a successful biometric authentication from the UI layer. */
    public void handleAuthenticationSuccess() {
        if (mActiveFlow == ToggleFlow.TURNING_OFF_AUTOMATIC) {
            unenrollFromAutomaticPinManagement();
        }
    }

    /** Responds to a failed biometric authentication from the UI layer. */
    public void handleAuthenticationError() {
        cancelFlow();
    }

    /** Handles the pin entered by the user. */
    public void handlePinEntered(@Nullable String pin) {
        if (!AutoManagedSimPinHelper.isPinValid(pin)) {
            mUiActionRequest.setValue(
                    new SimPinViewModelEvent<>(new ActionRequest.ShowInvalidPinFormatDialog()));
            return;
        }

        checkNotNull(pin); // we know it's not null, it'd be invalid if it was
        switch (mActiveFlow) {
            case TURNING_ON_MANUAL -> enableIccLock(pin);
            case TURNING_OFF_MANUAL -> disableIccLock(pin);
            case TURNING_ON_AUTOMATIC -> enrollToAutoPinManagement(pin, /* isDefaultPin= */ false);
            default -> failFlow();
        }
    }

    /** Handles the user cancelling pin entry. */
    public void handleEntryCancelled() {
        cancelFlow();
    }

    private void cancelFlow() {
        ToggleFlow cancelledFlow = mActiveFlow;
        mActiveFlow = ToggleFlow.NONE;
        mFlowResult.setValue(
                new SimPinViewModelEvent<>(
                        new ToggleFlowResult(cancelledFlow, ResultCode.CANCELLED)));
    }

    private void failFlow() {
        ToggleFlow failedFlow = mActiveFlow;
        mActiveFlow = ToggleFlow.NONE;
        mFlowResult.setValue(
                new SimPinViewModelEvent<>(new ToggleFlowResult(failedFlow, ResultCode.ERROR)));
    }

    private void finishFlow() {
        ToggleFlow completedFlow = mActiveFlow;
        mActiveFlow = ToggleFlow.NONE;
        mFlowResult.setValue(
                new SimPinViewModelEvent<>(
                        new ToggleFlowResult(completedFlow, ResultCode.SUCCESS)));
    }

    private void enableIccLock(String pin) {
        ListenableFuture<PinResult> future = mHelper.setIccLockState(pin, true, mSubId);
        Futures.addCallback(future, new IccLockCallback(), getApplication().getMainExecutor());
    }

    private void disableIccLock(String pin) {
        ListenableFuture<PinResult> future = mHelper.setIccLockState(pin, false, mSubId);
        Futures.addCallback(future, new IccLockCallback(), getApplication().getMainExecutor());
    }

    private class IccLockCallback implements FutureCallback<PinResult> {
        @Override
        public void onSuccess(PinResult result) {
            int attemptsRemaining = result.getAttemptsRemaining();
            if (result.getResult() == PinResult.PIN_RESULT_TYPE_INCORRECT
                    && attemptsRemaining > 0) {
                mUiActionRequest.setValue(
                        new SimPinViewModelEvent<>(
                                new ActionRequest.ShowIncorrectPinDialog(attemptsRemaining)));
            } else if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
                finishFlow();
            } else {
                failFlow();
            }
        }

        @Override
        public void onFailure(Throwable t) {
            Log.w(TAG, "Failure to set ICC lock state: " + t.getMessage());
            failFlow();
        }
    }

    private void enrollToAutoPinManagement(String currentPin, boolean isDefaultPin) {
        mTelephonyManager
                .createForSubscriptionId(mSubId)
                .enrollSimInAutoPinManagement(
                        currentPin,
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<
                                String, TelephonyManager.SimAutoPinManagementException>() {
                            @Override
                            public void onResult(@NonNull String generatedPin) {
                                mUiActionRequest.setValue(
                                        new SimPinViewModelEvent<>(
                                                new ActionRequest.ShowGeneratedPin(generatedPin)));
                                finishFlow();
                            }

                            @Override
                            public void onError(
                                    @NonNull TelephonyManager.SimAutoPinManagementException error) {
                                handleEnrollmentError(error, isDefaultPin);
                            }
                        });
    }

    private void handleEnrollmentError(
            @NonNull TelephonyManager.SimAutoPinManagementException error, boolean isDefaultPin) {
        int errorCode = error.getErrorCode();
        Log.w(TAG, "Error enrolling: " + errorCode);

        if (Flags.simPinAutoManagementAdditions()
                && errorCode == TelephonyManager.SIM_PIN_ENROLLMENT_RESULT_FAILED_WRONG_PIN
                && error.getAttemptsRemaining() > 0) {
            ActionRequest actionRequest =
                    isDefaultPin
                            ? new ActionRequest.ShowEnterCurrentPinDialog(
                                    error.getAttemptsRemaining())
                            : new ActionRequest.ShowIncorrectPinDialog(
                                    error.getAttemptsRemaining());
            mUiActionRequest.setValue(new SimPinViewModelEvent<>(actionRequest));
        } else {
            failFlow();
        }
    }

    private void unenrollFromAutomaticPinManagement() {
        mTelephonyManager
                .createForSubscriptionId(mSubId)
                .unenrollSimFromAutoPinManagement(
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<
                                Void, TelephonyManager.SimAutoPinManagementException>() {
                            @Override
                            public void onResult(@Nullable Void result) {
                                Log.d(TAG, "Unenrollment successful.");
                                Toast.makeText(
                                                getApplication(),
                                                R.string.sim_pin_reset_to_original_success,
                                                Toast.LENGTH_LONG)
                                        .show();
                                finishFlow();
                            }

                            @Override
                            public void onError(
                                    @NonNull TelephonyManager.SimAutoPinManagementException error) {
                                Log.w(TAG, "Error unenrolling: " + error.getErrorCode());
                                failFlow();
                            }
                        });
    }
}
