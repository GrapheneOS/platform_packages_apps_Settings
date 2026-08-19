/*
 * Copyright (C) 2024 The Android Open Source Project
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

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.widget.RadioButton;

import com.android.settings.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
public class TickButtonPreferenceTest {

    private TickButtonPreference mPreference;
    private Context mContext;
    private RadioButton mTickButton;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mPreference = new TickButtonPreference(mContext);

        mTickButton = new RadioButton(mContext);
        mTickButton.setId(R.id.tick_button);
        ReflectionHelpers.setField(mPreference, "mTickButton", mTickButton);
    }

    @Test
    public void setSelected_true_shouldSetChecked() {
        mPreference.setSelected(true);

        assertThat(mPreference.isSelected()).isTrue();
        assertThat(mTickButton.isChecked()).isTrue();
        assertThat(mPreference.isSelectable()).isFalse();
    }

    @Test
    public void setSelected_false_shouldSetUnchecked() {
        mPreference.setSelected(false);

        assertThat(mPreference.isSelected()).isFalse();
        assertThat(mTickButton.isChecked()).isFalse();
        assertThat(mPreference.isSelectable()).isTrue();
    }
}
