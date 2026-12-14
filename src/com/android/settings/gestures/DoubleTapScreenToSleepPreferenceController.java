/**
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
package com.android.settings.gestures;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;

/**
 * Preference controller for controlling whether double tap screen to sleep preferences are
 * shown.
 */
// LINT.IfChange
public class DoubleTapScreenToSleepPreferenceController extends GesturePreferenceController {

    private static final int ON = 1;
    private static final int OFF = 0;
    private static final String PREF_KEY_VIDEO = "gesture_double_tap_screen_video";
    private static final String PREF_KEY_SLICEABLE = "gesture_double_tap_screen_to_sleep";

    public DoubleTapScreenToSleepPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!mContext.getResources().getBoolean(
                com.android.internal.R.bool.config_supportDoubleTapSleep)
                || (isSliceable() && !com.android.systemui.Flags.doubleTapToSleep())) {
            return UNSUPPORTED_ON_DEVICE;
        }
        return AVAILABLE;
    }

    @Override
    public boolean isSliceable() {
        return TextUtils.equals(getPreferenceKey(), PREF_KEY_SLICEABLE);
    }

    @Override
    public boolean isPublicSlice() {
        return isSliceable();
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        String key = getPreferenceKey();
        if (isSurfaceKey(key)) {
            return Settings.Secure.putInt(mContext.getContentResolver(), key, isChecked ? ON : OFF);
        }
        return PREF_KEY_SLICEABLE.equals(key) && setCombined(mContext, isChecked);
    }

    @Override
    protected String getVideoPrefKey() {
        return PREF_KEY_VIDEO;
    }

    @Override
    public boolean isChecked() {
        ContentResolver resolver = mContext.getContentResolver();
        boolean legacy = com.android.systemui.Flags.doubleTapToSleep()
                && Settings.Secure.getInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP, OFF) == ON;
        String key = getPreferenceKey();
        if (isSurfaceKey(key)) {
            return isEnabled(resolver, key, legacy);
        }
        if (PREF_KEY_SLICEABLE.equals(key)) {
            return isCombinedEnabled(resolver, legacy);
        }
        return isEnabled(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN, legacy)
                || isEnabled(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN, legacy)
                || isEnabled(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR, false);
    }

    private static boolean isSurfaceKey(String key) {
        return Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN.equals(key)
                || Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN.equals(key)
                || Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR.equals(key);
    }

    private static boolean isEnabled(ContentResolver resolver, String key, boolean legacy) {
        int fallback = legacy && !Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR.equals(key)
                ? ON : OFF;
        return Settings.Secure.getInt(resolver, key, fallback) == ON;
    }

    static boolean isCombinedEnabled(ContentResolver resolver, boolean legacy) {
        return isEnabled(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN, legacy)
                && isEnabled(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN, legacy);
    }

    static boolean setCombined(Context context, boolean enabled) {
        ContentResolver resolver = context.getContentResolver();
        int value = enabled ? ON : OFF;
        return Settings.Secure.putInt(resolver, Settings.Secure.DOUBLE_TAP_TO_SLEEP, value)
                && Settings.Secure.putInt(resolver,
                        Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN,
                        value)
                && Settings.Secure.putInt(resolver,
                        Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN,
                        value);
    }
}
// LINT.ThenChange(DoubleTapScreenToSleepApiScreen.kt)
