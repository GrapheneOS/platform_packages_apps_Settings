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

import static com.android.settingslib.fuelgauge.BatterySaverUtils.KEY_PERCENTAGE;
import static com.android.settingslib.widget.SliderPreference.HAPTIC_FEEDBACK_MODE_ON_TICKS;

import android.content.Context;
import android.provider.Settings;
import android.provider.Settings.Global;

import androidx.preference.Preference;
import androidx.preference.Preference.OnPreferenceChangeListener;
import androidx.preference.PreferenceScreen;

import com.android.internal.annotations.VisibleForTesting;
import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settingslib.fuelgauge.BatterySaverUtils;
import com.android.settingslib.widget.SliderPreference;

/**
 * Responds to user actions in the Settings > Battery > Set a Schedule Screen for the slider. Note
 * that this slider is only visible when the radio button selected is "Percentage".
 *
 * <p>Note that this is not a preference controller since that screen does not inherit from
 * DashboardFragment.
 *
 * <p>Will call the appropriate power manager APIs and modify the correct settings to enable users
 * to control their automatic battery saver toggling preferences. See {@link
 * Settings.Global#AUTOMATIC_POWER_SAVE_MODE} for more details.
 */
public class BatterySaverScheduleSliderController implements OnPreferenceChangeListener {

    public static final int MAX_SEEKBAR_VALUE = 15;
    public static final int MIN_SEEKBAR_VALUE = 4;
    public static final int LEVEL_UNIT_SCALE = 5;
    public static final String KEY_BATTERY_SAVER_SEEK_BAR = "battery_saver_seek_bar";

    @VisibleForTesting public SliderPreference mSliderPreference;
    @VisibleForTesting int mPercentage;

    private final Context mContext;

    public BatterySaverScheduleSliderController(Context context) {
        mContext = context;
        mSliderPreference = new SliderPreference(context);
        mSliderPreference.setMax(MAX_SEEKBAR_VALUE);
        mSliderPreference.setMin(MIN_SEEKBAR_VALUE);
        mSliderPreference.setKey(KEY_BATTERY_SAVER_SEEK_BAR);
        mSliderPreference.setSliderIncrement(1);
        mSliderPreference.setTickVisible(false);
        mSliderPreference.setHapticFeedbackMode(HAPTIC_FEEDBACK_MODE_ON_TICKS);
        mSliderPreference.setUpdatesContinuously(false);
        mSliderPreference.setOnPreferenceChangeListener(this);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        final int newPercentage = ((Integer) newValue) * LEVEL_UNIT_SCALE;
        if (newPercentage > 0 && newPercentage != mPercentage) {
            mPercentage = newPercentage;
            Settings.Global.putInt(
                    mContext.getContentResolver(),
                    Global.LOW_POWER_MODE_TRIGGER_LEVEL,
                    mPercentage);
            mSliderPreference.setTitle(formatStateDescription());
        }
        return true;
    }

    void updateSliderPreference() {
        final String mode = BatterySaverUtils.getBatterySaverScheduleKey(mContext);
        if (KEY_PERCENTAGE.equals(mode)) {
            final int currentSliderValue = Math.max(getTriggerLevel(mContext) / LEVEL_UNIT_SCALE,
                    MIN_SEEKBAR_VALUE);
            mSliderPreference.setVisible(true);
            mSliderPreference.setValue(currentSliderValue);
            mPercentage = mSliderPreference.getValue() * LEVEL_UNIT_SCALE;
            mSliderPreference.setTitle(formatStateDescription());
        } else {
            mSliderPreference.setVisible(false);
        }
    }

    /**
     * Adds the slider to the end of the provided preference screen
     *
     * @param screen The preference screen to add the slider to
     */
    public void addToScreen(PreferenceScreen screen) {
        // makes sure it gets added after the preferences if called due to first time battery
        // saver message
        mSliderPreference.setOrder(100);
        screen.addPreference(mSliderPreference);
    }

    private CharSequence formatStateDescription() {
        return mContext.getString(
                R.string.battery_saver_seekbar_title, Utils.formatPercentage(mPercentage));
    }

    private int getTriggerLevel(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.LOW_POWER_MODE_TRIGGER_LEVEL, /* def= */ -1);
    }
}
