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

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.R;
import com.android.settingslib.widget.ButtonPreference;

/**
 * A {@link ButtonPreference} for Zen mode toggle buttons that manages the button text,
 * accessibility state description ("On"/"Off"), and custom click action labels for the
 * mode's active state.
 */
public class ZenModeButtonPreference extends ButtonPreference {

    @Nullable private Boolean mIsModeActive = null;

    public ZenModeButtonPreference(@NonNull Context context, @Nullable AttributeSet attrs,
            int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public ZenModeButtonPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public ZenModeButtonPreference(@NonNull Context context) {
        super(context);
    }

    /**
     * Updates the button text and accessibility information based on whether the Zen mode
     * is active.
     */
    public void setModeActive(boolean isModeActive) {
        mIsModeActive = isModeActive;
        setTitle(isModeActive
                ? R.string.zen_mode_action_deactivate
                : R.string.zen_mode_action_activate);
        Button button = getButton();
        if (button != null) {
            setupAccessibility(button, isModeActive);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        Button button = getButton();
        if (button != null && mIsModeActive != null) {
            setupAccessibility(button, mIsModeActive);
        }
    }

    private void setupAccessibility(@NonNull Button button, boolean isModeActive) {
        ViewCompat.setStateDescription(
                button,
                getContext().getString(isModeActive
                        ? com.android.internal.R.string.capital_on
                        : com.android.internal.R.string.capital_off));

        ViewCompat.setAccessibilityDelegate(button, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                    @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                CharSequence actionLabel = getContext().getString(
                        isModeActive
                                ? R.string.zen_mode_action_deactivate
                                : R.string.zen_mode_action_activate);
                info.addAction(new AccessibilityActionCompat(
                        AccessibilityNodeInfoCompat.ACTION_CLICK, actionLabel));
            }
        });
    }
}
