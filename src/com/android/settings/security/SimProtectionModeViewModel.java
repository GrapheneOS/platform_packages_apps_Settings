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

package com.android.settings.security;

import static com.google.common.base.Preconditions.checkNotNull;

import android.app.Application;
import android.os.OutcomeReceiver;
import android.telephony.PinResult;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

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

    public enum ActiveFlow {
        NONE,
        ENABLING_MANUAL,
        ENABLING_AUTOMATIC
    }

    /**
     * Base class representing a specific UI action requested by the ViewModel. Designed as a closed
     * hierarchy to guarantee mutually exclusive, valid UI states.
     */
    public abstract static sealed class ActionRequest {

        /** Action to prompt the user for biometric authentication. */
        public static final class PromptBiometrics extends ActionRequest {}

        /** Action to show the standard SIM PIN entry dialog. */
        public static final class ShowPinDialog extends ActionRequest {}

        /**
         * Action to show the PIN entry dialog with a warning that the previously entered PIN failed
         * format validation.
         */
        public static final class ShowInvalidPinFormatDialog extends ActionRequest {}

        /**
         * Action to show the PIN entry dialog with a warning that the entered PIN was incorrect,
         * including the number of hardware attempts remaining.
         */
        public static final class ShowIncorrectPinDialog extends ActionRequest {
            /** The number of unlock attempts remaining before the SIM is locked. */
            private final int mAttemptsRemaining;

            /**
             * @param attemptsRemaining The number of attempts remaining before SIM lock.
             */
            public ShowIncorrectPinDialog(int attemptsRemaining) {
                this.mAttemptsRemaining = attemptsRemaining;
            }

            /**
             * @return The number of unlock attempts remaining before the SIM is locked.
             */
            public int getAttemptsRemaining() {
                return mAttemptsRemaining;
            }
        }

        /** Action to display a newly generated SIM PIN to the user. */
        public static final class ShowGeneratedPin extends ActionRequest {
            /** The automatically generated PIN. */
            @NonNull private final String mGeneratedPin;

            /**
             * @param generatedPin The PIN string to display.
             */
            public ShowGeneratedPin(@NonNull String generatedPin) {
                this.mGeneratedPin = generatedPin;
            }

            /**
             * @return The automatically generated PIN.
             */
            @NonNull
            public String getGeneratedPin() {
                return mGeneratedPin;
            }
        }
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
        if (mHelper.isPinAutoManagedForSubscription(mSubId)) {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.PromptBiometrics()));
        } else {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.ShowPinDialog()));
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
        mUiActionRequest.setValue(
                new RoutedSimPinViewModelEvent<>(
                        mActiveFlow, new ActionRequest.PromptBiometrics()));
    }

    /** Responds to a successful biometric authentication from the UI layer. */
    public void handleAuthenticationSuccess() {
        if (mActiveFlow == ActiveFlow.ENABLING_MANUAL) {
            unenrollFromAutomaticPinManagement();
        } else if (mActiveFlow == ActiveFlow.ENABLING_AUTOMATIC) {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.ShowPinDialog()));
        }
    }

    /** Responds to a failed biometric authentication from the UI layer. */
    public void handleAuthenticationError() {
        failFlow();
    }

    /** Handles the pin entered by the user. */
    public void handlePinEntered(@Nullable String pin) {
        if (!AutoManagedSimPinHelper.isPinValid(pin)) {
            mUiActionRequest.setValue(
                    new RoutedSimPinViewModelEvent<>(
                            mActiveFlow, new ActionRequest.ShowInvalidPinFormatDialog()));
            return;
        }

        checkNotNull(pin); // we know it's not null, it'd be invalid if it was
        if (mActiveFlow == ActiveFlow.ENABLING_MANUAL) {
            enableIccLock(pin);
        } else if (mActiveFlow == ActiveFlow.ENABLING_AUTOMATIC) {
            if (mHelper.isIccLockEnabled(mSubId)) {
                disableIccLockAndEnroll(pin);
            } else {
                enrollToAutoPinManagement(pin);
            }
        }
    }

    /** Handles the user cancelling pin entry. */
    public void handleEntryCancelled() {
        failFlow();
    }

    private void failFlow() {
        ActiveFlow failedFlow = mActiveFlow;
        mActiveFlow = ActiveFlow.NONE;
        mFlowResult.setValue(
                new RoutedSimPinViewModelEvent<>(failedFlow, new FlowResult(failedFlow, false)));
    }

    private void finishFlow() {
        ActiveFlow completedFlow = mActiveFlow;
        mActiveFlow = ActiveFlow.NONE;
        mFlowResult.setValue(
                new RoutedSimPinViewModelEvent<>(
                        completedFlow, new FlowResult(completedFlow, true)));
    }

    private void unenrollFromAutomaticPinManagement() {
        mTelephonyManager
                .createForSubscriptionId(mSubId)
                .unenrollSimFromAutoPinManagement(
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<
                                Void, TelephonyManager.SimAutoPinManagementException>() {
                            @Override
                            public void onResult(Void result) {
                                mUiActionRequest.setValue(
                                        new RoutedSimPinViewModelEvent<>(
                                                mActiveFlow, new ActionRequest.ShowPinDialog()));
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
                        if (result.getResult() == PinResult.PIN_RESULT_TYPE_INCORRECT) {
                            mUiActionRequest.setValue(
                                    new RoutedSimPinViewModelEvent<>(
                                            mActiveFlow,
                                            new ActionRequest.ShowIncorrectPinDialog(
                                                    result.getAttemptsRemaining())));
                        } else if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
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

    private void disableIccLockAndEnroll(String pin) {
        ListenableFuture<PinResult> future = mHelper.setIccLockState(pin, false, mSubId);
        Futures.addCallback(
                future,
                new FutureCallback<PinResult>() {
                    @Override
                    public void onSuccess(PinResult result) {
                        if (result.getResult() == PinResult.PIN_RESULT_TYPE_INCORRECT) {
                            mUiActionRequest.setValue(
                                    new RoutedSimPinViewModelEvent<>(
                                            mActiveFlow,
                                            new ActionRequest.ShowIncorrectPinDialog(
                                                    result.getAttemptsRemaining())));
                        } else if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
                            enrollToAutoPinManagement(pin);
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

    private void enrollToAutoPinManagement(String currentPin) {
        mTelephonyManager
                .createForSubscriptionId(mSubId)
                .enrollSimInAutoPinManagement(
                        currentPin,
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<
                                String, TelephonyManager.SimAutoPinManagementException>() {
                            @Override
                            public void onResult(String generatedPin) {
                                mUiActionRequest.setValue(
                                        new RoutedSimPinViewModelEvent<>(
                                                mActiveFlow,
                                                new ActionRequest.ShowGeneratedPin(generatedPin)));
                                finishFlow();
                            }

                            @Override
                            public void onError(
                                    @NonNull TelephonyManager.SimAutoPinManagementException error) {
                                Log.w(TAG, "Error enrolling: " + error.getErrorCode());
                                // TODO: b/481609383 - Show the PIN entry dialog again if the error
                                // indicates the PIN was wrong.
                                failFlow();
                            }
                        });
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
