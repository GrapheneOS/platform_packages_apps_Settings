/*
 * Copyright (C) 2022 The Android Open Source Project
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

import static com.google.common.truth.Truth.assertThat;

import android.app.settings.SettingsEnums;
import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.accessibility.captionpreferences.ui.CaptioningMoreOptionsScreen;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Tests for {@link CaptioningMoreOptionsFragment}. */
@RunWith(RobolectricTestRunner.class)
public class CaptioningMoreOptionsFragmentTest {
    // Language/locale preference key, from captioning_more_options.xml
    private static final String CAPTIONING_LOCALE_KEY = "captioning_locale";

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private CaptioningMoreOptionsFragment mFragment;

    @Before
    public void setUp() {
        mFragment = new CaptioningMoreOptionsFragment();
    }

    @Test
    public void getMetricsCategory_returnsCorrectCategory() {
        assertThat(mFragment.getMetricsCategory()).isEqualTo(
                SettingsEnums.ACCESSIBILITY_CAPTION_MORE_OPTIONS);
    }

    @Test
    public void getPreferenceScreenResId_returnsZero() {
        assertThat(mFragment.getPreferenceScreenResId()).isEqualTo(0);
    }

    @Test
    public void getLogTag_returnsCorrectTag() {
        assertThat(mFragment.getLogTag()).isEqualTo("CaptioningMoreOptionsFragment");
    }

    @Test
    public void getPreferenceScreenBindingKey_returnsCaptioningMoreOptionsScreenKey() {
        assertThat(mFragment.getPreferenceScreenBindingKey(mContext))
                .isEqualTo(CaptioningMoreOptionsScreen.KEY);
    }
}
