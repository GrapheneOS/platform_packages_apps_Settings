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
package com.android.settings.connecteddevice;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.flags.Flags;
import com.android.settingslib.search.SearchIndexableRaw;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemProperties;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowSystemProperties.class})
public class BluetoothDashboardFragmentTest {
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String SETTINGS_PACKAGE_NAME = "com.android.settings";
    private static final String SYSTEMUI_PACKAGE_NAME = "com.android.systemui";
    private static final String SLICE_ACTION = "com.android.settings.SEARCH_RESULT_TRAMPOLINE";
    private static final String TEST_APP_NAME = "com.testapp.settings";
    private static final String TEST_ACTION = "com.testapp.settings.ACTION_START";

    private BluetoothDashboardFragment mFragment;

    @Before
    public void setUp() {
        mFragment = new BluetoothDashboardFragment();
    }


    @Test
    public void isAlwaysDiscoverable_callingAppIsNotFromSystemApp_returnsFalse() {
        assertThat(mFragment.isAlwaysDiscoverable(TEST_APP_NAME, TEST_ACTION)).isFalse();
    }

    @Test
    public void isAlwaysDiscoverable_callingAppIsFromSettings_returnsTrue() {
        assertThat(mFragment.isAlwaysDiscoverable(SETTINGS_PACKAGE_NAME, TEST_ACTION)).isTrue();
    }

    @Test
    public void isAlwaysDiscoverable_callingAppIsFromSystemUI_returnsTrue() {
        assertThat(mFragment.isAlwaysDiscoverable(SYSTEMUI_PACKAGE_NAME, TEST_ACTION)).isTrue();
    }

    @Test
    public void isAlwaysDiscoverable_actionIsFromSlice_returnsFalse() {
        assertThat(mFragment.isAlwaysDiscoverable(SYSTEMUI_PACKAGE_NAME, SLICE_ACTION)).isFalse();
    }

    @Test
    public void getRawDataToIndex_containsUseBluetooth() {
        final List<SearchIndexableRaw> rawList =
                BluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER.getRawDataToIndex(
                        RuntimeEnvironment.application, true);
        assertThat(
                        rawList.stream()
                                .anyMatch(
                                        raw ->
                                                BluetoothPreference.KEY.equals(raw.key)
                                                        && BluetoothDashboardFragment.class
                                                                .getName()
                                                                .equals(raw.className)))
                .isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    public void isPageSearchEnabled_topLevelBluetoothEnabled_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true");
        final Context context = RuntimeEnvironment.application;

        boolean enabled = (Boolean) ReflectionHelpers.callInstanceMethod(
                BluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER,
                "isPageSearchEnabled",
                ReflectionHelpers.ClassParameter.from(Context.class, context));

        assertThat(enabled).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    public void isPageSearchEnabled_topLevelBluetoothDisabled_returnsTrue() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false");
        final Context context = RuntimeEnvironment.application;

        boolean enabled = (Boolean) ReflectionHelpers.callInstanceMethod(
                BluetoothDashboardFragment.SEARCH_INDEX_DATA_PROVIDER,
                "isPageSearchEnabled",
                ReflectionHelpers.ClassParameter.from(Context.class, context));

        assertThat(enabled).isTrue();
    }
}
