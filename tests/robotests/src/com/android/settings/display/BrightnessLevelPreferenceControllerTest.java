/*
 * Copyright (C) 2017 The Android Open Source Project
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

package com.android.settings.display;

import static android.content.Context.POWER_SERVICE;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.DisplayManagerGlobal;
import android.os.PowerManager;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings.System;
import android.view.Display;
import android.view.DisplayInfo;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.core.SettingsBaseActivity;
import com.android.settings.testutils.shadow.ShadowDisplayManager;
import com.android.settingslib.transition.SettingsTransitionHelper;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowContentResolver;

/**
 * Tests for {@link BrightnessLevelPreferenceController}.
 */
// LINT.IfChange
@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowDisplayManager.class})
public class BrightnessLevelPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private PowerManager mPowerManager;
    @Mock
    private PreferenceScreen mScreen;
    @Mock
    private Preference mPreference;

    private DisplayManager mDisplayManager;

    private Context mContext;

    private ContentResolver mContentResolver;

    private BrightnessLevelPreferenceController mController;

    private Display mDisplay;
    private final DisplayInfo mDisplayInfo = new DisplayInfo();

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mContentResolver = mContext.getContentResolver();
        when(mPowerManager.getBrightnessConstraint(
                PowerManager.BRIGHTNESS_CONSTRAINT_TYPE_MINIMUM)).thenReturn(0.0f);
        when(mPowerManager.getBrightnessConstraint(
                PowerManager.BRIGHTNESS_CONSTRAINT_TYPE_MAXIMUM)).thenReturn(1.0f);
        shadowOf((Application) ApplicationProvider.getApplicationContext())
                .setSystemService(POWER_SERVICE, mPowerManager);
        when(mScreen.findPreference(anyString())).thenReturn(mPreference);
        mDisplay = spy(
                new Display(mock(DisplayManagerGlobal.class), Display.DEFAULT_DISPLAY, mDisplayInfo,
                        mContext.getResources()));
        doReturn(mDisplay).when(mContext).getDisplay();
        mDisplayInfo.type = Display.TYPE_INTERNAL;
        mDisplayManager = mContext.getSystemService(DisplayManager.class);
        mController = spy(new BrightnessLevelPreferenceController(mContext, /* lifecycle= */ null));
    }

    @Test
    public void isAvailable_internalDisplay() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_externalDisplay() {
        mDisplayInfo.type = Display.TYPE_EXTERNAL;

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void onStart_shouldRegisterObserver() {
        BrightnessLevelPreferenceController controller =
                new BrightnessLevelPreferenceController(mContext, null);
        ShadowContentResolver shadowContentResolver = Shadow.extract(mContentResolver);

        controller.onStart();

        assertThat(shadowContentResolver.getContentObservers(
                System.getUriFor(System.SCREEN_AUTO_BRIGHTNESS_ADJ))).isNotEmpty();
    }

    @Test
    public void onStop_shouldUnregisterObserver() {
        BrightnessLevelPreferenceController controller =
                new BrightnessLevelPreferenceController(mContext, null);
        ShadowContentResolver shadowContentResolver = Shadow.extract(mContext.getContentResolver());

        controller.displayPreference(mScreen);
        controller.onStart();
        controller.onStop();

        assertThat(shadowContentResolver.getContentObservers(
                System.getUriFor(System.SCREEN_AUTO_BRIGHTNESS_ADJ))).isEmpty();
    }

    @Test
    public void onStart_shouldSetSummary() {
        BrightnessLevelPreferenceController controller =
                new BrightnessLevelPreferenceController(mContext, null);
        controller.displayPreference(mScreen);

        controller.onStop();
        mDisplayManager.setBrightness(
                Display.DEFAULT_DISPLAY,
                87.0f,
                DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE
        );
        controller.onStart();

        verify(mPreference).setSummary("87%");
    }

    @Test
    public void updateState_autoBrightness_shouldSetSummaryToAutoBrightness() {
        System.putInt(mContentResolver, System.SCREEN_BRIGHTNESS_MODE,
                System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);

        mDisplayManager.setBrightness(
                Display.DEFAULT_DISPLAY,
                54.0f,
                DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE
        );

        mController.updateState(mPreference);

        verify(mPreference).setSummary("54%");
    }

    @Test
    public void updateState_manualBrightness_shouldSetSummaryToScreenBrightness() {
        System.putInt(mContentResolver, System.SCREEN_BRIGHTNESS_MODE,
                System.SCREEN_BRIGHTNESS_MODE_MANUAL);

        mDisplayManager.setBrightness(
                Display.DEFAULT_DISPLAY,
                87.0f,
                DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE
        );

        mController.updateState(mPreference);

        verify(mPreference).setSummary("87%");
    }

    @Test
    @DisableFlags(com.android.systemui.shared.Flags.FLAG_BRIGHTNESS_SYSTEM_UI_DIALOG)
    public void handlePreferenceTreeClick_flagDisabled_shouldStartActivityAsUser() {
        final Activity activity = spy(Robolectric.setupActivity(Activity.class));
        final BrightnessLevelPreferenceController controller =
                new BrightnessLevelPreferenceController(activity, null);

        String preferenceKey = mContext.getString(R.string.preference_key_brightness_level);
        when(mPreference.getKey()).thenReturn(preferenceKey);

        controller.handlePreferenceTreeClick(mPreference);

        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(activity).startActivityAsUser(intentCaptor.capture(), any(), eq(UserHandle.SYSTEM));
        assertThat(intentCaptor.getValue().getIntExtra(
                SettingsBaseActivity.EXTRA_PAGE_TRANSITION_TYPE, 0))
                .isEqualTo(SettingsTransitionHelper.TransitionType.TRANSITION_NONE);
    }

    @Test
    @EnableFlags(com.android.systemui.shared.Flags.FLAG_BRIGHTNESS_SYSTEM_UI_DIALOG)
    public void handlePreferenceTreeClick_flagEnabled_shouldSendBroadcast() {
        final Activity activity = spy(Robolectric.setupActivity(Activity.class));
        final BrightnessLevelPreferenceController controller =
                new BrightnessLevelPreferenceController(activity, null);

        String preferenceKey = mContext.getString(R.string.preference_key_brightness_level);
        when(mPreference.getKey()).thenReturn(preferenceKey);

        controller.handlePreferenceTreeClick(mPreference);

        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(activity).sendBroadcastAsUser(intentCaptor.capture(), eq(UserHandle.SYSTEM));
        assertThat(intentCaptor.getValue().getAction())
                .isEqualTo(Intent.ACTION_SHOW_BRIGHTNESS_DIALOG);
        assertThat(intentCaptor.getValue().getIntExtra(
                SettingsBaseActivity.EXTRA_PAGE_TRANSITION_TYPE, 0))
                .isEqualTo(SettingsTransitionHelper.TransitionType.TRANSITION_NONE);
    }
}
// LINT.ThenChange(BrightnessLevelPreferenceTest.kt, DisplayApiScreenTest.kt)
