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

package com.android.settings.security.simprotection;

import android.content.Context;
import android.telephony.SubscriptionManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * A lifecycle-aware observer that monitors SIM card changes. It uses a provided Supplier to
 * snapshot state, and triggers an action if the state changes.
 *
 * @param <T> The type of the state object being monitored.
 */
public class SimStateChangeObserver<T> implements DefaultLifecycleObserver {

    private static final String TAG = "SimStateChangeObserver";

    private final Context mContext;
    private final SubscriptionManager mSubscriptionManager;
    private final Supplier<T> mStateSupplier;
    private final Runnable mOnStateChangedAction;

    @Nullable private T mInitialState;
    @Nullable private SubscriptionManager.OnSubscriptionsChangedListener mSubscriptionListener;

    public SimStateChangeObserver(
            @NonNull Context context,
            @NonNull Supplier<T> stateSupplier,
            @NonNull Runnable onStateChangedAction) {
        mContext = context;
        mStateSupplier = stateSupplier;
        mOnStateChangedAction = onStateChangedAction;
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
    }

    @Override
    public void onCreate(@NonNull LifecycleOwner owner) {
        mInitialState = mStateSupplier.get();
        mSubscriptionListener =
                new SubscriptionManager.OnSubscriptionsChangedListener() {
                    @Override
                    public void onSubscriptionsChanged() {
                        T currentState = mStateSupplier.get();

                        // Trigger the action if the underlying state doesn't match the snapshot
                        if (!Objects.equals(mInitialState, currentState)) {
                            Log.i(TAG, "SIM state change detected. Triggering action.");
                            mOnStateChangedAction.run();
                        }
                    }
                };
    }

    @Override
    public void onResume(@NonNull LifecycleOwner owner) {
        if (mSubscriptionManager != null && mSubscriptionListener != null) {
            mSubscriptionManager.addOnSubscriptionsChangedListener(
                    mContext.getMainExecutor(), mSubscriptionListener);
        }
    }

    @Override
    public void onPause(@NonNull LifecycleOwner owner) {
        if (mSubscriptionManager != null && mSubscriptionListener != null) {
            mSubscriptionManager.removeOnSubscriptionsChangedListener(mSubscriptionListener);
        }
    }
}
