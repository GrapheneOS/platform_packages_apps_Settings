/*
 * Copyright (C) 2025 The Android Open Source Project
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

import static android.provider.Settings.Secure.HDR_BRIGHTNESS_ENABLED;

import android.content.Context;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

// LINT.IfChange
public class HdrBrightnessPreferenceController extends TogglePreferenceController {
    public HdrBrightnessPreferenceController(@NonNull Context context, @NonNull String key) {
        super(context, key);
    }

    @Override
    public boolean isChecked() {
        return Settings.Secure.getInt(mContext.getContentResolver(),
                HDR_BRIGHTNESS_ENABLED, /* def= */ 1) == 1;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (isChecked && HdrBrightnessUtils.isHdrBrightnessSliderHidden()) {
            Settings.Secure.putFloat(mContext.getContentResolver(),
                    Settings.Secure.HDR_BRIGHTNESS_BOOST_LEVEL, 1.0f);
        }
        return Settings.Secure.putInt(mContext.getContentResolver(), HDR_BRIGHTNESS_ENABLED,
                isChecked ? 1 : 0);
    }

    @Override
    public int getAvailabilityStatus() {
        return HdrBrightnessUtils.getAvailabilityStatus(mContext);
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_display;
    }
}
// LINT.ThenChange(HdrBrightnessApiScreen.kt)
