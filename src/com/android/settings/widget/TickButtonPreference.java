/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.settings.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.RadioButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.R;
import com.android.settingslib.widget.TwoTargetPreference;

/** A preference with tick icon. */
public class TickButtonPreference extends TwoTargetPreference {
    private RadioButton mTickButton;
    private boolean mIsSelected = false;

    public TickButtonPreference(Context context) {
        super(context);
    }

    public TickButtonPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View divider =
                holder.findViewById(
                        com.android.settingslib.widget.preference.twotarget.R.id
                                .two_target_divider);
        if (divider != null) {
            divider.setVisibility(View.GONE);
        }
        mTickButton = (RadioButton) holder.findViewById(R.id.tick_button);
        setSelected(mIsSelected);
    }

    /** Set selected state. */
    public void setSelected(boolean isSelected) {
        if (mTickButton != null) {
            mTickButton.setChecked(isSelected);
            mTickButton.setButtonDrawable(isSelected ? R.drawable.ic_check_24dp : 0);
        }
        mIsSelected = isSelected;
        setSelectable(!isSelected);
    }

    /** Return selected state. */
    public boolean isSelected() {
        return mIsSelected;
    }

    @Override
    protected int getSecondTargetResId() {
        return R.layout.preference_tick_button;
    }
}
