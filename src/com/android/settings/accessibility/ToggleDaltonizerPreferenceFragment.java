/*
 * Copyright (C) 2013 The Android Open Source Project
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

import android.annotation.IntDef;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;
import com.android.settings.accessibility.colorcorrection.ui.ColorCorrectionScreen;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.overlay.FeatureFactory;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Settings for daltonizer. */
public class ToggleDaltonizerPreferenceFragment extends DashboardFragment {

    private static final String TAG = "ToggleDaltonizerPreferenceFragment";

    public static final String EXTRA_LAUNCHED_FROM = "extra_launched_from";

    /**
     * The entry point which launches the {@link ToggleDaltonizerPreferenceFragment}.
     */
    @Retention(RetentionPolicy.SOURCE)
    @IntDef({
            EntryPoint.UNKNOWN_ENTRY,
            EntryPoint.COLOR_CORRECTION_NOTIFICATION,
    })
    public @interface EntryPoint {
        int UNKNOWN_ENTRY = 0;
        int COLOR_CORRECTION_NOTIFICATION = 1;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        final View rootView = getActivity().getWindow().peekDecorView();
        if (rootView != null) {
            rootView.setAccessibilityPaneTitle(getString(com.android.settingslib.R
                    .string.accessibility_display_daltonizer_preference_title));
        }
        final Bundle arguments = getArguments();
        if (arguments != null
                && arguments.getInt(EXTRA_LAUNCHED_FROM, EntryPoint.UNKNOWN_ENTRY)
                        == EntryPoint.COLOR_CORRECTION_NOTIFICATION
                && savedInstanceState == null) {
            FeatureFactory.getFeatureFactory().getMetricsFeatureProvider().action(
                    getContext(),
                    SettingsEnums.ACTION_COLOR_CORRECTION_MIGRATION_NOTIFICATION_OPENED_SETTINGS,
                    getContext().getPackageName());
        }
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ACCESSIBILITY_TOGGLE_DALTONIZER;
    }

    @Override
    public int getHelpResource() {
        return R.string.help_url_color_correction;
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
    public @Nullable String getPreferenceScreenBindingKey(
            @NonNull Context context) {
        return ColorCorrectionScreen.KEY;
    }
}
