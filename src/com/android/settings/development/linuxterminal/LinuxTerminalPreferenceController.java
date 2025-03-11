/*
 * Copyright 2024 The Android Open Source Project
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

package com.android.settings.development.linuxterminal;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.android.settings.core.PreferenceControllerMixin;
import com.android.settingslib.development.DeveloperOptionsPreferenceController;

/** Preference controller for Linux terminal option in developers option */
public class LinuxTerminalPreferenceController extends DeveloperOptionsPreferenceController
        implements PreferenceControllerMixin {
    private static final String LINUX_TERMINAL_KEY = "linux_terminal";

    private final LinuxTerminalPreferenceUtils mPreferenceUtils;

    public LinuxTerminalPreferenceController(@NonNull Context context) {
        this(context, LinuxTerminalPreferenceUtils.getInstance());
    }

    @VisibleForTesting
    LinuxTerminalPreferenceController(
            @NonNull Context context, @NonNull LinuxTerminalPreferenceUtils preferenceUtils) {
        super(context);
        mPreferenceUtils = preferenceUtils;
    }

    public boolean mIsInSystemSettings;

    @Override
    public boolean isAvailable() {
        boolean res =  mPreferenceUtils.isAvailable(mContext);
        if (res && mIsInSystemSettings) {
            ContentResolver cr = mContext.getContentResolver();
            String key = Settings.Global.DEVELOPMENT_SETTINGS_ENABLED;
            res = Settings.Global.getInt(cr, key, 0) == 1;
        }
        return res;
    }

    @Override
    @NonNull
    public String getPreferenceKey() {
        return LINUX_TERMINAL_KEY;
    }
}
