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
import android.os.OutcomeReceiver;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * ViewModel for showing the automatically-generated SIM PIN. Handles the biometric authentication
 * and telephony PIN retrieval, ensuring they survive configuration changes.
 */
public class ShowAutoManagedSimPinViewModel extends AndroidViewModel {
    private static final String TAG = "ShowAutoManagedSimPinVM";

    private final TelephonyManager mTelephonyManager;
    private final MutableLiveData<SimPinViewModelEvent<ActionRequest>> mActionRequest =
            new MutableLiveData<>();

    /** Creates a new view model instance. */
    public ShowAutoManagedSimPinViewModel(@NonNull Application application) {
        super(application);
        mTelephonyManager = application.getSystemService(TelephonyManager.class);
    }

    @NonNull
    public LiveData<SimPinViewModelEvent<ActionRequest>> getActionRequest() {
        return mActionRequest;
    }

    /** Starts the flow to fetch the PIN, beginning with authentication. */
    public void startFlow() {
        mActionRequest.setValue(new SimPinViewModelEvent<>(new ActionRequest.PromptBiometrics()));
    }

    /** Call when biometric authentication succeeds. */
    public void handleAuthenticationSuccess(int subId) {
        mTelephonyManager
                .createForSubscriptionId(subId)
                .getAutoManagedPinForSim(
                        getApplication().getMainExecutor(),
                        new OutcomeReceiver<>() {
                            @Override
                            public void onResult(@NonNull String result) {
                                mActionRequest.setValue(
                                        new SimPinViewModelEvent<>(
                                                new ActionRequest.ShowGeneratedPin(result)));
                            }

                            @Override
                            public void onError(
                                    @NonNull TelephonyManager.SimAutoPinManagementException error) {
                                Log.w(TAG, "Failure getting PIN: " + error);
                                mActionRequest.setValue(
                                        new SimPinViewModelEvent<>(
                                                new ActionRequest.ShowFetchPinErrorDialog()));
                            }
                        });
    }
}
