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

package com.android.settings.notification.modes;

import android.app.settings.SettingsEnums;
import android.content.Context;

import androidx.preference.Preference;

import com.android.internal.annotations.VisibleForTesting;
import com.android.settings.R;
import com.android.settingslib.notification.modes.ZenMode;
import com.android.settingslib.notification.modes.ZenModesBackend;
import com.android.settingslib.widget.MainSwitchPreference;

/**
 * Controller for the MainSwitchPreference for a single zen mode
 */
public class ZenModeMainSwitchPreferenceController
        extends AbstractZenModePreferenceController {

    public ZenModeMainSwitchPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey, ZenModesBackend.getInstance(context));
    }

    @VisibleForTesting
    ZenModeMainSwitchPreferenceController(Context context, String preferenceKey,
            ZenModesBackend backend) {
        super(context, preferenceKey, backend);
    }

    @Override
    public boolean isAvailable(ZenMode mode) {
        return mode != null && !mode.isManualDnd();
    }

    @Override
    void updateState(Preference preference, ZenMode zenMode) {
        MainSwitchPreference triggerPref = (MainSwitchPreference) preference;
        triggerPref.setTitle(mContext.getString(
                R.string.zen_mode_enable_switch, zenMode.getName()));
        triggerPref.setChecked(zenMode.isEnabled());
        triggerPref.addOnSwitchChangeListener((preference1, o) -> {
            setModeEnabled(o);
        });
    }

    private void setModeEnabled(boolean enabled) {
        saveMode((zenMode) -> {
            if (enabled != zenMode.isEnabled()) {
                zenMode.setEnabled(enabled);
            }
            return zenMode;
        });
        getMetricsFeatureProvider().action(mContext, SettingsEnums.ACTION_ZEN_MODE_ENABLE_TOGGLE,
                enabled);
    }
}
