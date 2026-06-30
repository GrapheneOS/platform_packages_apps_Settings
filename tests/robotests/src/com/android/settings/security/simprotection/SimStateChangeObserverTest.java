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

import static com.google.common.truth.Truth.assertThat;

import static java.util.Collections.emptyList;

import android.content.Context;
import android.telephony.SubscriptionManager;

import androidx.annotation.NonNull;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSubscriptionManager;

import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
public class SimStateChangeObserverTest {

    private Context mContext;
    private ShadowSubscriptionManager mShadowSubscriptionManager;
    private LifecycleRegistry mLifecycle;
    private SimStateChangeObserver<Integer> mObserver;

    private AtomicInteger mSimState;
    private boolean mActionTriggered;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        SubscriptionManager subscriptionManager =
                mContext.getSystemService(SubscriptionManager.class);
        mShadowSubscriptionManager = Shadow.extract(subscriptionManager);

        mLifecycle =
                new LifecycleRegistry(
                        new LifecycleOwner() {
                            @NonNull
                            @Override
                            public Lifecycle getLifecycle() {
                                return mLifecycle;
                            }
                        });

        mSimState = new AtomicInteger(1);
        mActionTriggered = false;

        mObserver =
                new SimStateChangeObserver<>(
                        mContext,
                        /* stateSupplier= */ () -> mSimState.get(),
                        /* onStateChangedAction= */ () -> mActionTriggered = true);
        mLifecycle.addObserver(mObserver);
    }

    @Test
    public void onSubscriptionsChanged_stateUnchanged_doesNotTriggerAction() {
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
        ShadowLooper.idleMainLooper();

        // Simulate subscription change, but state remains 1
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(emptyList());
        ShadowLooper.idleMainLooper();

        assertThat(mActionTriggered).isFalse();
    }

    @Test
    public void onSubscriptionsChanged_stateChanged_triggersAction() {
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
        ShadowLooper.idleMainLooper();

        // Change the state
        mSimState.set(2);

        // Simulate subscription change
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(emptyList());
        ShadowLooper.idleMainLooper();

        assertThat(mActionTriggered).isTrue();
    }

    @Test
    public void lifecycle_onPause_unregistersListener() {
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
        ShadowLooper.idleMainLooper();
        mLifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE);

        // Change the state
        mSimState.set(2);

        // Simulate subscription change - should not trigger because we are paused (unregistered)
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(emptyList());
        ShadowLooper.idleMainLooper();

        assertThat(mActionTriggered).isFalse();
    }
}
