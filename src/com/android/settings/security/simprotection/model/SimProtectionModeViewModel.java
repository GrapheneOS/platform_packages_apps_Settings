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
 * ViewModel orchestrating the enablement of Manual or Automatic SIM PIN protection. Serves as the
 * single source of truth for both mutually-exclusive toggle states.
 *
 * <p>The usage is the following: a click makes the controller start a view model flow. View model
 * communicates back to the controller via action requests that trigger UI actions (such as showing
 * a dialog, auth, etc). Upon the result of a UI action (e.g. dialogs communicate the result back to
 * the controller via fragment results), the controller can trigger further flow steps in the view
 * model. When the flow finishes, the view model communicates it back to the controller via
 * triggering a flow result.
 */
public class SimProtectionModeViewModel extends AndroidViewModel {
    private static final String TAG = "SimProtectionModeVM";

    @SuppressWarnings({"RequiresNullabilityAnnotation"})
    public enum ActiveFlow {
        NONE,
        ENABLING_MANUAL,
        ENABLING_AUTOMATIC
    }

    /** Represents the outcome of a SIM protection state change flow. */
    public static class FlowResult {
        private final ActiveFlow mFlow;
        private final boolean mSuccess;

        /**
         * Constructs a new FlowResult.
         *
         * @param flow The flow that was executed.
         * @param success Whether the flow completed successfully.
         */
        public FlowResult(ActiveFlow flow, boolean success) {
            this.mFlow = flow;
            this.mSuccess = success;
        }

        /**
         * @return The associated {@link ActiveFlow}.
         */
        public ActiveFlow getFlow() {
            return mFlow;
        }

        /**
         * @return {@code true} if the flow was successful, {@code false} otherwise.
         */
        public boolean isSuccess() {
            return mSuccess;
        }
    }

    private ActiveFlow mActiveFlow = ActiveFlow.NONE;
    private int mSubId;
    private final AutoManagedSimPinHelper mHelper;
    private final TelephonyManager mTelephonyManager;

    @SuppressWarnings({"RequiresNullabilityAnnotation"})
    private enum ManualFlowState {
        NONE,
        ENTER_NEW_PIN,
        CONFIRM_NEW_PIN
    }

    private ManualFlowState mManualFlowState = ManualFlowState.NONE;
    @Nullable private String mNewPin;

    private final MutableLiveData<RoutedSimPinViewModelEvent<ActionRequest>> mUiActionRequest =
            new MutableLiveData<>();
    private final MutableLiveData<RoutedSimPinViewModelEvent<FlowResult>> mFlowResult =
            new MutableLiveData<>();

    /**
     * Constructs the ViewModel and initializes necessary helpers.
     *
     * @param application The application context.
     */
    public SimProtectionModeViewModel(@NonNull Application application) {
        super(application);
        mHelper = new AutoManagedSimPinHelper(application);
        mTelephonyManager = application.getSystemService(TelephonyManager.class);
    }

    @VisibleForTesting
    public SimProtectionModeViewModel(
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
    public LiveData<RoutedSimPinViewModelEvent<ActionRequest>> getUiActionRequest() {
        return mUiActionRequest;
    }

    /**
     * Gets the LiveData stream reporting the success or failure of the overall flow.
     *
     * @return A LiveData containing routed flow result events.
     */
    @NonNull
    public LiveData<RoutedSimPinViewModelEvent<FlowResult>> getFlowResult() {
        return mFlowResult;
    }

    /**
     * Initiates the process of enabling manual SIM PIN protection.
     *
     * @param subId The subscription ID.
     */
    public void startManualFlow(int subId) {
        if (mActiveFlow != ActiveFlow.NONE) {
            Log.w(TAG, "Attempted to start manual flow while another flow is active.");
            return;
        }

        mSubId = subId;
        mActiveFlow = ActiveFlow.ENABLING_MANUAL;
        mManualFlowState = ManualFlowState.NONE;
        mNewPin = null;
        if (mHelper.isPinAutoManagedForSubscription(mSubId)) {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.PromptBiometrics()));
        } else {
            requestShowEnterCurrentPinDialog();
        }
    }

    /**
     * Initiates the process of enabling automatic SIM PIN protection.
     *
     * @param subId The subscription ID.
     */
    public void startAutomaticFlow(int subId) {
        if (mActiveFlow != ActiveFlow.NONE) {
            Log.w(TAG, "Attempted to start automatic flow while another flow is active.");
            return;
        }

        mSubId = subId;
        mActiveFlow = ActiveFlow.ENABLING_AUTOMATIC;
        enrollToAutoPinManagementWithPresetCheck();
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
                if (mHelper.isIccLockEnabled(mSubId)) {
                    disableIccLockAndEnroll(mDefaultPin, /* isDefaultPin= */ true);
                } else {
                    enrollToAutoPinManagement(mDefaultPin, /* isDefaultPin= */ true);
                }
            }
        }

        @Override
        public void onFailure(Throwable t) {
            Log.w(TAG, "Failure check PIN entries left: " + t.getMessage());
            requestShowEnterCurrentPinDialog();
        }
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
                        mUiActionRequest.setValue(
                                new RoutedSimPinViewModelEvent<>(mActiveFlow, actionRequest));
                    }

                    @Override
                    public void onFailure(@NonNull Throwable t) {
                        Log.e(TAG, "Failed to get PIN attempts", t);
                        mUiActionRequest.setValue(
                                new RoutedSimPinViewModelEvent<>(
                                        mActiveFlow,
                                        new ActionRequest.ShowEnterCurrentPinDialog()));
                    }
                },
                getApplication().getMainExecutor());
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

    /** Responds to a successful biometric authentication from the UI layer. */
    public void handleAuthenticationSuccess() {
        if (mActiveFlow == ActiveFlow.ENABLING_MANUAL) {
            mManualFlowState = ManualFlowState.ENTER_NEW_PIN;
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.ShowNewPinDialog()));
        }
    }

    /** Responds to a failed biometric authentication from the UI layer. */
    public void handleAuthenticationError() {
        failFlow();
    }

    /** Handles the pin entered by the user. */
    public void handlePinEntered(@Nullable String pin) {
        if (!AutoManagedSimPinHelper.isPinValid(pin)) {
            handleInvalidPinFormat();
            return;
        }

        checkNotNull(pin); // we know it's not null, it'd be invalid if it was

        switch (mActiveFlow) {
            case ENABLING_MANUAL -> handleManualFlowPinEntry(pin);
            case ENABLING_AUTOMATIC -> handleAutomaticFlowPinEntry(pin);
            default -> Log.w(TAG, "PIN entered but no flow is active");
        }
    }

    private void handleInvalidPinFormat() {
        if (mActiveFlow == ActiveFlow.ENABLING_MANUAL) {
            switch (mManualFlowState) {
                case ENTER_NEW_PIN -> {
                    mUiActionRequest.setValue(
                            new RoutedSimPinViewModelEvent<>(
                                    mActiveFlow, new ActionRequest.ShowNewPinWithHintDialog()));
                    return;
                }
                case CONFIRM_NEW_PIN -> {
                    mUiActionRequest.setValue(
                            new RoutedSimPinViewModelEvent<>(
                                    mActiveFlow,
                                    new ActionRequest.ShowConfirmNewPinWithHintDialog()));
                    return;
                }
                case NONE -> {}
            }
        }

        mUiActionRequest.setValue(
                new RoutedSimPinViewModelEvent<>(
                        mActiveFlow, new ActionRequest.ShowInvalidPinFormatDialog()));
    }

    private void handleManualFlowPinEntry(@NonNull String pin) {
        switch (mManualFlowState) {
            case ENTER_NEW_PIN -> processNewPinEntry(pin);
            case CONFIRM_NEW_PIN -> processConfirmPinEntry(pin);
            default -> {
                // Verifying the current PIN (e.g. from an incorrect PIN fallback)
                enableIccLock(pin);
            }
        }
    }

    private void processNewPinEntry(@NonNull String pin) {
        mNewPin = pin;
        mManualFlowState = ManualFlowState.CONFIRM_NEW_PIN;
        mUiActionRequest.setValue(
                new RoutedSimPinViewModelEvent<>(
                        mActiveFlow, new ActionRequest.ShowConfirmNewPinDialog()));
    }

    private void processConfirmPinEntry(@NonNull String pin) {
        if (!pin.equals(mNewPin)) {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.ShowConfirmNewPinAfterMismatchDialog()));
            return;
        }

        mManualFlowState = ManualFlowState.NONE;
        unenrollFromAutomaticPinManagement(pin);
    }

    private void handleAutomaticFlowPinEntry(@NonNull String pin) {
        if (mHelper.isIccLockEnabled(mSubId)) {
            disableIccLockAndEnroll(pin, /* isDefaultPin= */ false);
        } else {
            enrollToAutoPinManagement(pin, /* isDefaultPin= */ false);
        }
    }

    /** Handles the user cancelling pin entry. */
    public void handleEntryCancelled() {
        failFlow();
    }

    private void failFlow() {
        ActiveFlow failedFlow = mActiveFlow;
        resetFlowState();
        mFlowResult.setValue(
                new RoutedSimPinViewModelEvent<>(failedFlow, new FlowResult(failedFlow, false)));
    }

    private void finishFlow() {
        ActiveFlow completedFlow = mActiveFlow;
        resetFlowState();
        mFlowResult.setValue(
                new RoutedSimPinViewModelEvent<>(
                        completedFlow, new FlowResult(completedFlow, true)));
    }

    private void resetFlowState() {
        mActiveFlow = ActiveFlow.NONE;
        mManualFlowState = ManualFlowState.NONE;
        mNewPin = null;
    }

    private void unenrollFromAutomaticPinManagement(@NonNull String newPin) {
        mTelephonyManager
                .createForSubscriptionId(mSubId)
                .unenrollSimFromAutoPinManagement(
                        newPin,
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<
                                Void, TelephonyManager.SimAutoPinManagementException>() {
                            @Override
                            public void onResult(@Nullable Void result) {
                                enableIccLock(newPin);
                            }

                            @Override
                            public void onError(
                                    @NonNull TelephonyManager.SimAutoPinManagementException error) {
                                Log.w(TAG, "Error unenrolling: " + error.getErrorCode());
                                failFlow();
                            }
                        });
    }

    private void enableIccLock(String pin) {
        ListenableFuture<PinResult> future = mHelper.setIccLockState(pin, true, mSubId);
        Futures.addCallback(
                future,
                new FutureCallback<PinResult>() {
                    @Override
                    public void onSuccess(PinResult result) {
                        int attemptsRemaining = result.getAttemptsRemaining();
                        if (result.getResult() == PinResult.PIN_RESULT_TYPE_INCORRECT
                                && attemptsRemaining > 0) {
                            mUiActionRequest.setValue(
                                    new RoutedSimPinViewModelEvent<>(
                                            mActiveFlow,
                                            new ActionRequest.ShowIncorrectPinDialog(
                                                    attemptsRemaining)));
                        } else if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
                            Toast.makeText(
                                            getApplication(),
                                            R.string.sim_change_succeeded,
                                            Toast.LENGTH_LONG)
                                    .show();
                            finishFlow();
                        } else {
                            failFlow();
                        }
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        Log.w(TAG, "Failure setting ICC lock: " + t.getMessage());
                        failFlow();
                    }
                },
                getApplication().getMainExecutor());
    }

    private void disableIccLockAndEnroll(String pin, boolean isDefaultPin) {
        ListenableFuture<PinResult> future = mHelper.setIccLockState(pin, false, mSubId);
        Futures.addCallback(
                future,
                new FutureCallback<PinResult>() {
                    @Override
                    public void onSuccess(PinResult result) {
                        int attemptsRemaining = result.getAttemptsRemaining();
                        if (result.getResult() == PinResult.PIN_RESULT_TYPE_INCORRECT
                                && attemptsRemaining > 0) {
                            ActionRequest actionRequest =
                                    isDefaultPin
                                            ? new ActionRequest.ShowEnterCurrentPinDialog(
                                                    attemptsRemaining)
                                            : new ActionRequest.ShowIncorrectPinDialog(
                                                    attemptsRemaining);
                            mUiActionRequest.setValue(
                                    new RoutedSimPinViewModelEvent<>(mActiveFlow, actionRequest));
                        } else if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
                            enrollToAutoPinManagement(pin, isDefaultPin);
                        } else {
                            failFlow();
                        }
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        Log.w(TAG, "Failure turning off ICC lock: " + t.getMessage());
                        failFlow();
                    }
                },
                getApplication().getMainExecutor());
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
                                        new RoutedSimPinViewModelEvent<>(
                                                mActiveFlow,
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
            mUiActionRequest.setValue(new RoutedSimPinViewModelEvent<>(mActiveFlow, actionRequest));
        } else {
            failFlow();
        }
    }

    /**
     * Event wrapper that includes the target flow for routing purposes. Ensures that UI events are
     * delivered to the correct corresponding controller.
     *
     * @param <T> type of the object the event contains
     */
    public static class RoutedSimPinViewModelEvent<T> extends SimPinViewModelEvent<T> {
        private final ActiveFlow mTargetFlow;

        /**
         * Constructs a new routed event wrapper for the given content.
         *
         * @param targetFlow The flow this event belongs to.
         * @param content The data payload of the event.
         */
        public RoutedSimPinViewModelEvent(@NonNull ActiveFlow targetFlow, @NonNull T content) {
            super(content);
            mTargetFlow = targetFlow;
        }

        /**
         * @return The target flow intended to consume this event.
         */
        @NonNull
        public ActiveFlow getTargetFlow() {
            return mTargetFlow;
        }
    }
}
