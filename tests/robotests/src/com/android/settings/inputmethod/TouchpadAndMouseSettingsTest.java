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

package com.android.settings.inputmethod;

import static com.google.common.truth.Truth.assertThat;

import android.app.settings.SettingsEnums;

import com.android.settings.R;
import com.android.settingslib.search.SearchIndexable;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;

/** Tests for {@link TouchpadAndMouseSettings}. */
@RunWith(RobolectricTestRunner.class)
public class TouchpadAndMouseSettingsTest {

    private TouchpadAndMouseSettings mFragment;

    @Before
    public void setUp() {
        mFragment = new TouchpadAndMouseSettings();
    }

    @Test
    public void getPreferenceScreenResId_isTouchpadAndMouseSettings() {
        assertThat(mFragment.getPreferenceScreenResId())
                .isEqualTo(R.xml.touchpad_and_mouse_settings);
    }

    @Test
    public void getMetricsCategory_returnsCorrectCategory() {
        assertThat(mFragment.getMetricsCategory())
                .isEqualTo(SettingsEnums.SETTINGS_KEYBOARDS_TOUCHPAD);
    }

    @Test
    public void searchIndexProvider_isNotPresentOnLegacyFragment() {
        boolean hasSearchProvider =
                Arrays.stream(TouchpadAndMouseSettings.class.getDeclaredFields())
                        .anyMatch(field -> field.getName().equals("SEARCH_INDEX_DATA_PROVIDER"));
        assertThat(hasSearchProvider).isFalse();
        assertThat(TouchpadAndMouseSettings.class.isAnnotationPresent(SearchIndexable.class))
                .isFalse();
    }

}
