/*
 * Copyright (C) 2021 The Android Open Source Project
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

package com.android.settings.accessibility;

import android.app.settings.SettingsEnums;
import android.content.Context;

import com.android.settings.accessibility.shortcutssettings.ui.ShortcutsSettingsScreen;
import com.android.settings.dashboard.DashboardFragment;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// TODO(b/445978289): Use CatalystFragment
/** Accessibility settings for accessibility shortcuts. */
public class ShortcutsSettingsFragment extends DashboardFragment {

    private static final String TAG = "ShortcutsSettingsFragment";

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ACCESSIBILITY_SHORTCUTS_SETTINGS;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return 0;
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NotNull Context context) {
        return ShortcutsSettingsScreen.KEY;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }
}
