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

import com.android.settings.accessibility.timingcontrols.ui.TimingControlsScreen;
import com.android.settings.dashboard.DashboardFragment;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Accessibility settings for tap assistance. */
// TODO(b/445978289): Use CatalystFragment
public class TapAssistanceFragment extends DashboardFragment {

    private static final String TAG = "TapAssistanceFragment";

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ACCESSIBILITY_TAP_ASSISTANCE;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return 0;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NotNull Context context) {
        return TimingControlsScreen.KEY;
    }
}
