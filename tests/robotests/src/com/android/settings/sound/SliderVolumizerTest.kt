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

package com.android.settings.sound

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.android.settings.testutils.shadow.ShadowAudioManager
import com.google.android.material.slider.Slider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAudioManager::class])
class SliderVolumizerTest {

    @get:Rule val mMockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mAudioManager: AudioManager

    @Mock private lateinit var mNotificationManager: NotificationManager

    @Mock private lateinit var mCallback: SliderVolumizer.Callback

    @Mock private lateinit var mSlider: Slider

    private lateinit var mContext: Context
    private var mVolumizer: SliderVolumizer? = null

    @Before
    fun setUp() {
        mContext = spy(ApplicationProvider.getApplicationContext<Context>())
        `when`(mNotificationManager.consolidatedNotificationPolicy)
            .thenReturn(NotificationManager.Policy(0, 0, 0))
        `when`(mNotificationManager.zenMode).thenReturn(Settings.Global.ZEN_MODE_OFF)
        doReturn(mAudioManager).`when`(mContext).getSystemService(AudioManager::class.java)
        doReturn(mNotificationManager)
            .`when`(mContext)
            .getSystemService(NotificationManager::class.java)
        doReturn(mAudioManager).`when`(mContext).getSystemService(Context.AUDIO_SERVICE)
        doReturn(mNotificationManager)
            .`when`(mContext)
            .getSystemService(Context.NOTIFICATION_SERVICE)
        `when`(mAudioManager.getStreamMaxVolume(anyInt())).thenReturn(15)
        `when`(mAudioManager.getStreamVolume(anyInt())).thenReturn(5)
        `when`(mAudioManager.getLastAudibleStreamVolume(anyInt())).thenReturn(5)
        `when`(mAudioManager.isStreamMute(anyInt())).thenReturn(false)
        `when`(mAudioManager.isStreamAffectedByRingerMode(anyInt())).thenReturn(false)

        mVolumizer = SliderVolumizer(mContext, AudioManager.STREAM_MUSIC, mCallback)
    }

    @After
    fun tearDown() {
        mVolumizer?.stop()
    }

    @Test
    fun setSlider_registersOnTouchListener() {
        val volumizer = mVolumizer!!
        volumizer.setSlider(mSlider)

        verify(mSlider).setOnTouchListener(volumizer)
        verify(mSlider).addOnSliderTouchListener(volumizer)
        verify(mSlider).addOnChangeListener(volumizer)
    }

    @Test
    fun setSlider_clearsPreviousListeners() {
        val volumizer = mVolumizer!!
        val firstSlider = mock(Slider::class.java)
        volumizer.setSlider(firstSlider)
        clearInvocations(firstSlider)

        volumizer.setSlider(mSlider)

        verify(firstSlider).setOnTouchListener(null)
        verify(firstSlider).clearOnSliderTouchListeners()
        verify(firstSlider).clearOnChangeListeners()
    }

    @Test
    fun stop_clearsOnTouchListener() {
        val volumizer = mVolumizer!!
        volumizer.start()
        volumizer.setSlider(mSlider)
        clearInvocations(mSlider)

        volumizer.stop()

        verify(mSlider).setOnTouchListener(null)
        verify(mSlider).clearOnSliderTouchListeners()
        verify(mSlider).clearOnChangeListeners()
    }

    @Test
    fun onTouch_actionDown_resetsTouchCancelled() {
        val volumizer = mVolumizer!!
        val downEvent =
            MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_DOWN,
                0f,
                0f,
                0,
            )

        val consumed = volumizer.onTouch(mSlider, downEvent)

        assertThat(consumed).isFalse()
        assertThat(volumizer.isTouchCancelled).isFalse()
    }

    @Test
    fun onTouch_actionCancel_setsTouchCancelled() {
        val volumizer = mVolumizer!!
        val cancelEvent =
            MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_CANCEL,
                0f,
                0f,
                0,
            )

        val consumed = volumizer.onTouch(mSlider, cancelEvent)

        assertThat(consumed).isFalse()
        assertThat(volumizer.isTouchCancelled).isTrue()
    }

    @Test
    fun onStartTrackingTouch_resetsTouchCancelled() {
        val volumizer = mVolumizer!!
        val cancelEvent =
            MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_CANCEL,
                0f,
                0f,
                0,
            )
        volumizer.onTouch(mSlider, cancelEvent)
        assertThat(volumizer.isTouchCancelled).isTrue()

        volumizer.onStartTrackingTouch(mSlider)

        assertThat(volumizer.isTouchCancelled).isFalse()
        verify(mCallback).onStartTrackingTouch(volumizer)
    }

    @Test
    fun onStopTrackingTouch_whenCancelled_doesNotPlaySample() {
        val volumizer = mVolumizer!!
        volumizer.start()
        volumizer.setSlider(mSlider)

        // Simulate touch down then touch cancel (e.g. user scrolled screen)
        val cancelEvent =
            MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_CANCEL,
                0f,
                0f,
                0,
            )
        volumizer.onTouch(mSlider, cancelEvent)
        assertThat(volumizer.isTouchCancelled).isTrue()

        volumizer.onStopTrackingTouch(mSlider)

        assertThat(volumizer.isTouchCancelled).isFalse()
        verify(mCallback, never()).onSampleStarting(any())
        verify(mCallback).onStopTrackingTouch(volumizer)
    }

    @Test
    fun onStopTrackingTouch_whenNotCancelled_notifiesCallback() {
        val volumizer = mVolumizer!!
        volumizer.start()
        volumizer.setSlider(mSlider)

        val downEvent =
            MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_DOWN,
                0f,
                0f,
                0,
            )
        volumizer.onTouch(mSlider, downEvent)
        volumizer.onStartTrackingTouch(mSlider)

        volumizer.onStopTrackingTouch(mSlider)

        assertThat(volumizer.isTouchCancelled).isFalse()
        verify(mCallback).onStopTrackingTouch(volumizer)
    }
}
