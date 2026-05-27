/*
 * Copyright (C) 2016 The Android Open Source Project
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

package com.android.settings.datetime;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

import android.app.time.TimeManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import org.mockito.ArgumentCaptor;
import org.mockito.Captor;

import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnPause;
import com.android.settingslib.core.lifecycle.events.OnResume;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
public class TimeChangeListenerMixinTest {

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    @Mock
    private UpdateTimeAndDateCallback mCallback;
    @Mock
    private TimeManager mTimeManager;
    @Captor
    private ArgumentCaptor<TimeManager.TimeZoneDetectorListener>
            mTimeZoneDetectorListenerCaptor;

    private Context mContext;
    private TimeChangeListenerMixin mMixin;

    @Before
    public void setUp() {
        mContext = spy(ApplicationProvider.getApplicationContext());
        doReturn(mTimeManager).when(mContext).getSystemService(TimeManager.class);
        mMixin = new TimeChangeListenerMixin(mContext, mCallback);
    }

    @Test
    public void shouldImplementMixinInterfaces() {
        assertThat(mMixin instanceof LifecycleObserver).isTrue();
        assertThat(mMixin instanceof OnPause).isTrue();
        assertThat(mMixin instanceof OnResume).isTrue();
    }

    @Test
    public void onResume_shouldRegisterIntentFilter() {
        mMixin.onResume();
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIME_TICK));
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIME_CHANGED)
                .addFlags(Intent.FLAG_RECEIVER_INCLUDE_BACKGROUND));
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIMEZONE_CHANGED));
        ShadowLooper.idleMainLooper();

        verify(mCallback, times(3)).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void onPause_shouldUnregisterIntentFilter() {
        mMixin.onResume();
        mMixin.onPause();
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIME_TICK));
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIME_CHANGED)
                .addFlags(Intent.FLAG_RECEIVER_INCLUDE_BACKGROUND));
        mContext.sendBroadcast(new Intent(Intent.ACTION_TIMEZONE_CHANGED));

        verify(mCallback, never()).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void onResume_shouldRegisterAutoTimeSettingsObserver() {
        mMixin.onResume();

        mContext.getContentResolver().notifyChange(
                Settings.Global.getUriFor(Settings.Global.AUTO_TIME), /* observer= */ null);
        ShadowLooper.idleMainLooper();

        verify(mCallback).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void onPause_shouldUnregisterAutoTimeSettingsObserver() {
        mMixin.onResume();
        mMixin.onPause();

        mContext.getContentResolver().notifyChange(
                Settings.Global.getUriFor(Settings.Global.AUTO_TIME), /* observer= */ null);
        ShadowLooper.idleMainLooper();

        verify(mCallback, never()).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void onResume_shouldRegisterTimeZoneDetectorListener() {
        mMixin.onResume();

        verify(mTimeManager).addTimeZoneDetectorListener(
                any(), mTimeZoneDetectorListenerCaptor.capture());

        // Trigger the captured listener
        mTimeZoneDetectorListenerCaptor.getValue().onChange();

        verify(mCallback).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void onResume_shouldRegisterTimeZoneDetectorListenerWithCorrectExecutor() {
        mMixin.onResume();

        verify(mTimeManager).addTimeZoneDetectorListener(
                eq(mContext.getMainExecutor()),
                mTimeZoneDetectorListenerCaptor.capture());

        assertThat(mTimeZoneDetectorListenerCaptor.getValue()).isNotNull();
    }

    @Test
    public void onResume_shouldRegisterSettingsObserverWithCorrectParameters() {
        ContentResolver contentResolver = spy(mContext.getContentResolver());
        doReturn(contentResolver).when(mContext).getContentResolver();

        mMixin.onResume();

        ArgumentCaptor<ContentObserver> observerCaptor =
                ArgumentCaptor.forClass(ContentObserver.class);
        verify(contentResolver).registerContentObserver(
                eq(Settings.Global.getUriFor(Settings.Global.AUTO_TIME)),
                eq(false),
                observerCaptor.capture());

        assertThat(observerCaptor.getValue()).isNotNull();
    }

    @Test
    public void onPause_shouldUnregisterTimeZoneDetectorListener() {
        mMixin.onResume();
        mMixin.onPause();

        verify(mTimeManager).removeTimeZoneDetectorListener(any());
    }

    @Test
    public void onPause_shouldUnregisterContentObserverAndTimeZoneDetectorListener() {
        ContentResolver contentResolver = spy(mContext.getContentResolver());
        doReturn(contentResolver).when(mContext).getContentResolver();

        mMixin.onResume();

        ArgumentCaptor<ContentObserver> observerCaptor =
                ArgumentCaptor.forClass(ContentObserver.class);
        verify(contentResolver).registerContentObserver(
                any(),
                any(Boolean.class),
                observerCaptor.capture());

        verify(mTimeManager).addTimeZoneDetectorListener(
                any(),
                mTimeZoneDetectorListenerCaptor.capture());

        mMixin.onPause();

        verify(contentResolver).unregisterContentObserver(observerCaptor.getValue());
        verify(mTimeManager).removeTimeZoneDetectorListener(
                mTimeZoneDetectorListenerCaptor.getValue());
    }

    @Test
    public void onPause_withNullTimeManager_shouldNotCrashAndUnregisterContentObserver() {
        ContentResolver contentResolver = spy(mContext.getContentResolver());
        doReturn(contentResolver).when(mContext).getContentResolver();

        doReturn(null).when(mContext).getSystemService(TimeManager.class);

        mMixin.onResume();

        ArgumentCaptor<ContentObserver> observerCaptor =
                ArgumentCaptor.forClass(ContentObserver.class);
        verify(contentResolver).registerContentObserver(
                any(),
                any(Boolean.class),
                observerCaptor.capture());

        mMixin.onPause();

        verify(contentResolver).unregisterContentObserver(observerCaptor.getValue());
    }

    @Test
    public void settingsObserver_onChange_shouldTriggerCallback() {
        ContentResolver contentResolver = spy(mContext.getContentResolver());
        doReturn(contentResolver).when(mContext).getContentResolver();

        mMixin.onResume();

        ArgumentCaptor<ContentObserver> observerCaptor =
                ArgumentCaptor.forClass(ContentObserver.class);
        verify(contentResolver).registerContentObserver(
                any(),
                any(Boolean.class),
                observerCaptor.capture());

        ContentObserver observer = observerCaptor.getValue();
        observer.onChange(false);

        verify(mCallback).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void settingsObserver_onChange_withNullCallback_shouldNotCrash() {
        ContentResolver contentResolver = spy(mContext.getContentResolver());
        doReturn(contentResolver).when(mContext).getContentResolver();

        TimeChangeListenerMixin mixinWithNullCallback =
                new TimeChangeListenerMixin(mContext, null);
        mixinWithNullCallback.onResume();

        ArgumentCaptor<ContentObserver> observerCaptor =
                ArgumentCaptor.forClass(ContentObserver.class);
        verify(contentResolver).registerContentObserver(
                any(),
                any(Boolean.class),
                observerCaptor.capture());

        ContentObserver observer = observerCaptor.getValue();
        observer.onChange(false);
    }

    @Test
    public void timezoneDetectorListener_onChange_shouldTriggerCallback() {
        mMixin.onResume();

        verify(mTimeManager).addTimeZoneDetectorListener(
                any(),
                mTimeZoneDetectorListenerCaptor.capture());

        TimeManager.TimeZoneDetectorListener listener =
                mTimeZoneDetectorListenerCaptor.getValue();
        listener.onChange();

        verify(mCallback).updateTimeAndDateDisplay(mContext);
    }

    @Test
    public void timezoneDetectorListener_onChange_withNullCallback_shouldNotCrash() {
        TimeChangeListenerMixin mixinWithNullCallback =
                new TimeChangeListenerMixin(mContext, null);
        mixinWithNullCallback.onResume();

        verify(mTimeManager).addTimeZoneDetectorListener(
                any(),
                mTimeZoneDetectorListenerCaptor.capture());

        TimeManager.TimeZoneDetectorListener listener =
                mTimeZoneDetectorListenerCaptor.getValue();
        listener.onChange();
    }
}
