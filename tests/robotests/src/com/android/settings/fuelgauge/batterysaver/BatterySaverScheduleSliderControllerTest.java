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

package com.android.settings.fuelgauge.batterysaver;

import static com.android.settings.fuelgauge.batterysaver.BatterySaverScheduleSliderController.KEY_BATTERY_SAVER_SEEK_BAR;
import static com.android.settings.fuelgauge.batterysaver.BatterySaverScheduleSliderController.LEVEL_UNIT_SCALE;
import static com.android.settings.fuelgauge.batterysaver.BatterySaverScheduleSliderController.MAX_SEEKBAR_VALUE;
import static com.android.settings.fuelgauge.batterysaver.BatterySaverScheduleSliderController.MIN_SEEKBAR_VALUE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import android.content.Context;
import android.os.PowerManager;
import android.provider.Settings;
import android.provider.Settings.Global;

import androidx.preference.PreferenceScreen;

import com.android.settings.testutils.shadow.ShadowInteractionJankMonitor;
import com.android.settingslib.widget.SliderPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowInteractionJankMonitor.class})
public class BatterySaverScheduleSliderControllerTest {

    private Context mContext;
    private BatterySaverScheduleSliderController mController;

    @Mock private PreferenceScreen mScreen;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mController = new BatterySaverScheduleSliderController(mContext);
        mController.mSliderPreference = spy(mController.mSliderPreference);
    }

    @Test
    public void verifyInitValue() {
        assertThat(mController.mSliderPreference.getLayoutResource())
                .isEqualTo(new SliderPreference(mContext).getLayoutResource());
        assertThat(mController.mSliderPreference.getOnPreferenceChangeListener()).isNotNull();
        assertThat(mController.mSliderPreference.getMax()).isEqualTo(MAX_SEEKBAR_VALUE);
        assertThat(mController.mSliderPreference.getMin()).isEqualTo(MIN_SEEKBAR_VALUE);
        assertThat(mController.mSliderPreference.getKey()).isEqualTo(KEY_BATTERY_SAVER_SEEK_BAR);
        assertThat(mController.mSliderPreference.getUpdatesContinuously()).isFalse();
    }

    @Test
    public void onPreferenceChange_invalidValue_noUpdatePreference() {
        final CharSequence expectedTitle = "50%";
        final SliderPreference sliderPreference = new SliderPreference(mContext);
        mController.mSliderPreference.setTitle("");
        setTriggerLevel(5);
        clearInvocations(mController.mSliderPreference);

        mController.onPreferenceChange(sliderPreference, /* newValue= */ 0);

        assertThat(getTriggerLevel()).isEqualTo(5);
        assertThat(mController.mSliderPreference.getTitle()).isNotEqualTo(expectedTitle);
        verify(mController.mSliderPreference, never()).setTitle(anyString());
    }

    @Test
    public void onPreferenceChange_validValue_updatePreference() {
        final CharSequence expectedTitle = "50%";
        final SliderPreference sliderPreference = new SliderPreference(mContext);
        mController.mSliderPreference.setTitle("");
        setTriggerLevel(5);
        clearInvocations(mController.mSliderPreference);

        mController.onPreferenceChange(sliderPreference, /* newValue= */ 50 / LEVEL_UNIT_SCALE);

        assertThat(getTriggerLevel()).isEqualTo(50);
        assertThat(mController.mSliderPreference.getTitle()).isEqualTo(expectedTitle);
        verify(mController.mSliderPreference).setTitle(expectedTitle);
    }

    @Test
    public void onPreferenceChange_sameValue_noUpdatePreference() {
        final CharSequence expectedTitle = "50%";
        final SliderPreference sliderPreference = new SliderPreference(mContext);
        mController.onPreferenceChange(sliderPreference, 50 / LEVEL_UNIT_SCALE);
        clearInvocations(mController.mSliderPreference);

        mController.onPreferenceChange(sliderPreference, 50 / LEVEL_UNIT_SCALE);

        assertThat(getTriggerLevel()).isEqualTo(50);
        assertThat(mController.mSliderPreference.getTitle()).isEqualTo(expectedTitle);
        verify(mController.mSliderPreference, never()).setTitle(expectedTitle);
    }

    @Test
    public void updateSliderPreference_routineMode_setCorrectProperties() {
        Settings.Global.putInt(
                mContext.getContentResolver(),
                Global.AUTOMATIC_POWER_SAVE_MODE,
                PowerManager.POWER_SAVE_MODE_TRIGGER_DYNAMIC);

        mController.updateSliderPreference();

        assertThat(mController.mSliderPreference.isVisible()).isFalse();
        verify(mController.mSliderPreference, never()).setTitle(anyString());
    }

    @Test
    public void updateSliderPreference_percentageMode_setCorrectProperties() {
        final CharSequence expectedTitle = "20%";
        Settings.Global.putInt(
                mContext.getContentResolver(),
                Global.AUTOMATIC_POWER_SAVE_MODE,
                PowerManager.POWER_SAVE_MODE_TRIGGER_PERCENTAGE);
        setTriggerLevel(10);

        mController.updateSliderPreference();

        assertThat(mController.mSliderPreference.isVisible()).isTrue();
        assertThat(mController.mSliderPreference.getTitle()).isEqualTo(expectedTitle);
        verify(mController.mSliderPreference).setTitle(expectedTitle);
    }

    @Test
    public void updateSliderPreference_noneMode_setCorrectProperties() {
        Settings.Global.putInt(
                mContext.getContentResolver(),
                Global.AUTOMATIC_POWER_SAVE_MODE,
                PowerManager.POWER_SAVE_MODE_TRIGGER_PERCENTAGE);
        setTriggerLevel(0);

        mController.updateSliderPreference();

        assertThat(mController.mSliderPreference.isVisible()).isFalse();
        verify(mController.mSliderPreference, never()).setTitle(anyString());
    }

    @Test
    public void addToScreen_addsToCorrectOrder() {
        Settings.Global.putInt(
                mContext.getContentResolver(),
                Global.AUTOMATIC_POWER_SAVE_MODE,
                PowerManager.POWER_SAVE_MODE_TRIGGER_PERCENTAGE);
        setTriggerLevel(15);

        mController.addToScreen(mScreen);

        assertThat(mController.mSliderPreference.getOrder()).isEqualTo(100);
    }

    private void setTriggerLevel(int level) {
        Settings.Global.putInt(mContext.getContentResolver(),
                Global.LOW_POWER_MODE_TRIGGER_LEVEL, level);
    }

    private int getTriggerLevel() {
        return Settings.Global.getInt(mContext.getContentResolver(),
                Global.LOW_POWER_MODE_TRIGGER_LEVEL, /* def= */ -1);
    }
}
