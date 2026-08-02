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
import android.content.Context;
import android.view.InputDevice;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.testutils.shadow.ShadowInputDevice;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowInputDevice.class})
public class MouseSettingFragmentTest {

    private MouseSettingFragment mFragment;
    private Context mContext;

    @Before
    public void setUp() {
        mFragment = new MouseSettingFragment();
        mContext = ApplicationProvider.getApplicationContext();
        ShadowInputDevice.reset();
    }

    @Test
    public void getPreferenceScreenResId_isMouseSettings() {
        assertThat(mFragment.getPreferenceScreenResId()).isEqualTo(R.xml.mouse_settings);
    }

    @Test
    public void getMetricsCategory_returnsCorrectCategory() {
        assertThat(mFragment.getMetricsCategory()).isEqualTo(
                SettingsEnums.SETTINGS_KEYBOARD_MOUSE);
    }

    @Test
    public void searchIndexProvider_mouseConnected_doesNotSuppressMouseKeys() {
        int deviceId = 1;
        InputDevice device = ShadowInputDevice.makeInputDevicebyIdWithSources(
                deviceId, InputDevice.SOURCE_MOUSE);
        ShadowInputDevice.addDevice(deviceId, device);

        List<String> nonIndexableKeys =
                MouseSettingFragment.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(mContext);

        assertThat(nonIndexableKeys).containsNoneOf(
                "mouse_pointer_acceleration",
                "pointer_speed",
                "mouse_swap_primary_button",
                "accessibility_pointer_and_touchpad",
                "mouse_reverse_vertical_scrolling",
                "mouse_scrolling_acceleration",
                "mouse_scrolling_speed",
                "action_corners");
    }

    @Test
    public void searchIndexProvider_mouseNotConnected_suppressesMouseKeys() {
        List<String> nonIndexableKeys =
                MouseSettingFragment.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(mContext);

        assertThat(nonIndexableKeys).containsAtLeast(
                "mouse_pointer_acceleration",
                "pointer_speed",
                "mouse_swap_primary_button",
                "accessibility_pointer_and_touchpad",
                "mouse_reverse_vertical_scrolling",
                "mouse_scrolling_acceleration",
                "mouse_scrolling_speed",
                "action_corners");
    }
}
