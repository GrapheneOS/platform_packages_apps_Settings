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

package com.android.settings.biometrics.fingerprint;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.fingerprint.FingerprintSensorProperties;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settings.R;
import com.android.systemui.biometrics.UdfpsUtils;
import com.android.systemui.biometrics.shared.model.UdfpsOverlayParams;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.util.ReflectionHelpers;

@RunWith(AndroidJUnit4.class)
public class UdfpsCheckEnrolledViewTest {

    private Context mContext;
    private UdfpsCheckEnrolledView mUdfpsCheckEnrolledView;

    @Mock
    private UdfpsUtils mUdfpsUtils;
    @Mock
    private AccessibilityManager mAccessibilityManager;
    @Mock
    private ImageView mFingerprintView;
    @Mock
    private TextView mAccessibilityAnnouncer;
    @Mock
    private UdfpsFingerprintDrawable mFingerprintDrawable;

    private UdfpsOverlayParams mOverlayParams;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(ApplicationProvider.getApplicationContext());
        when(mContext.getSystemService(AccessibilityManager.class))
                .thenReturn(mAccessibilityManager);

        mOverlayParams = new UdfpsOverlayParams(
                new Rect(0, 0, 100, 100),
                new Rect(0, 0, 1000, 1000),
                1000, 1000, 1f, Surface.ROTATION_0,
                FingerprintSensorProperties.TYPE_UDFPS_OPTICAL);

        mUdfpsCheckEnrolledView = spy(new UdfpsCheckEnrolledView(mContext, null));
        doReturn(mFingerprintView).when(mUdfpsCheckEnrolledView)
                .findViewById(R.id.udfps_fingerprint_sensor_view);
        doReturn(mAccessibilityAnnouncer).when(mUdfpsCheckEnrolledView)
                .findViewById(R.id.udfps_check_enrolled_accessibility_announcer);

        ReflectionHelpers.setField(mUdfpsCheckEnrolledView, "mUdfpsUtils", mUdfpsUtils);
        ReflectionHelpers.setField(mUdfpsCheckEnrolledView, "mOverlayParams", mOverlayParams);
        ReflectionHelpers.setField(mUdfpsCheckEnrolledView, "mFingerprintView", mFingerprintView);
        ReflectionHelpers.setField(mUdfpsCheckEnrolledView, "mAccessibilityAnnouncer",
                mAccessibilityAnnouncer);
        ReflectionHelpers.setField(mUdfpsCheckEnrolledView, "mFingerprintDrawable",
                mFingerprintDrawable);
    }

    private View.OnHoverListener getOnHoverListener(View view) {
        Object listenerInfo = ReflectionHelpers.getField(view, "mListenerInfo");
        if (listenerInfo == null) {
            return null;
        }
        return ReflectionHelpers.getField(listenerInfo, "mOnHoverListener");
    }

    @Test
    public void testOnHover_accessibilityEnabled_announcesTouchOutsideSensorArea() {
        when(mAccessibilityManager.isEnabled()).thenReturn(true);
        when(mAccessibilityManager.isTouchExplorationEnabled()).thenReturn(true);

        mUdfpsCheckEnrolledView.onFinishInflate();

        View.OnHoverListener hoverListener = getOnHoverListener(mUdfpsCheckEnrolledView);
        assertThat(hoverListener).isNotNull();

        MotionEvent event = mock(MotionEvent.class);
        when(event.getActionMasked()).thenReturn(MotionEvent.ACTION_HOVER_MOVE);
        when(event.getPointerId(0)).thenReturn(0);

        Point scaledTouch = new Point(100, 100);
        when(mUdfpsUtils.getTouchInNativeCoordinates(anyInt(), any(), any()))
                .thenReturn(scaledTouch);
        when(mUdfpsUtils.isWithinSensorArea(anyInt(), any(), any())).thenReturn(false);

        String announcement = "Touch outside sensor area";
        when(mUdfpsUtils.onTouchOutsideOfSensorArea(anyBoolean(), any(), anyInt(), anyInt(), any()))
                .thenReturn(announcement);

        hoverListener.onHover(mUdfpsCheckEnrolledView, event);

        verify(mAccessibilityAnnouncer).setText(announcement);
    }

    @Test
    public void testOnHover_accessibilityEnabled_withinSensorArea_doesNotAnnounce() {
        when(mAccessibilityManager.isEnabled()).thenReturn(true);

        mUdfpsCheckEnrolledView.onFinishInflate();

        View.OnHoverListener hoverListener = getOnHoverListener(mUdfpsCheckEnrolledView);

        MotionEvent event = mock(MotionEvent.class);
        when(event.getActionMasked()).thenReturn(MotionEvent.ACTION_HOVER_MOVE);
        when(event.getPointerId(0)).thenReturn(0);

        Point scaledTouch = new Point(100, 100);
        when(mUdfpsUtils.getTouchInNativeCoordinates(anyInt(), any(), any()))
                .thenReturn(scaledTouch);
        when(mUdfpsUtils.isWithinSensorArea(anyInt(), any(), any())).thenReturn(true);

        hoverListener.onHover(mUdfpsCheckEnrolledView, event);

        verify(mAccessibilityAnnouncer, never()).setText(any());
    }

    @Test
    public void testAccessibilityStateChange_enabled_setsHoverListener() {
        ArgumentCaptor<AccessibilityManager.AccessibilityStateChangeListener> captor =
                ArgumentCaptor.forClass(
                        AccessibilityManager.AccessibilityStateChangeListener.class);
        mUdfpsCheckEnrolledView.onFinishInflate();
        verify(mAccessibilityManager).addAccessibilityStateChangeListener(captor.capture());
        AccessibilityManager.AccessibilityStateChangeListener listener = captor.getValue();

        listener.onAccessibilityStateChanged(true);

        View.OnHoverListener hoverListener = getOnHoverListener(mUdfpsCheckEnrolledView);
        assertThat(hoverListener).isNotNull();
    }

    @Test
    public void testAccessibilityStateChange_disabled_removesHoverListener() {
        ArgumentCaptor<AccessibilityManager.AccessibilityStateChangeListener> captor =
                ArgumentCaptor.forClass(
                        AccessibilityManager.AccessibilityStateChangeListener.class);
        mUdfpsCheckEnrolledView.onFinishInflate();
        verify(mAccessibilityManager).addAccessibilityStateChangeListener(captor.capture());
        AccessibilityManager.AccessibilityStateChangeListener listener = captor.getValue();

        listener.onAccessibilityStateChanged(false);

        View.OnHoverListener hoverListener = getOnHoverListener(mUdfpsCheckEnrolledView);
        assertThat(hoverListener).isNull();
    }
}
