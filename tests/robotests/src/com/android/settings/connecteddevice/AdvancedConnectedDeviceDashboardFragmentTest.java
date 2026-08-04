/*
 * Copyright (C) 2017 The Android Open Source Project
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
 * limitations under the License
 */
package com.android.settings.connecteddevice;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.spy;

import android.content.Context;
import android.nfc.NfcAdapter;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.SearchIndexableResource;

import com.android.settings.SettingsActivity;
import com.android.settings.flags.Flags;
import com.android.settings.print.PrintSettingPreferenceController;
import com.android.settings.testutils.shadow.ShadowConnectivityManager;
import com.android.settings.testutils.shadow.ShadowNfcAdapter;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settingslib.drawer.CategoryKey;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowSystemProperties;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowUserManager.class,
        ShadowConnectivityManager.class, ShadowNfcAdapter.class, ShadowSystemProperties.class})
public class AdvancedConnectedDeviceDashboardFragmentTest {

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private AdvancedConnectedDeviceDashboardFragment mFragment;

    private Context mContext;
    private ShadowNfcAdapter mShadowNfcAdapter;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mContext = spy(RuntimeEnvironment.application);
        mFragment = new AdvancedConnectedDeviceDashboardFragment();
        mShadowNfcAdapter = Shadow.extract(NfcAdapter.getDefaultAdapter(mContext));
    }

    @Test
    public void testCategory_isConnectedDevice() {
        assertThat(mFragment.getCategoryKey()).isEqualTo(CategoryKey.CATEGORY_DEVICE);
    }

    @Test
    public void testSearchIndexProvider_shouldIndexResource() {
        final List<SearchIndexableResource> indexRes =
                AdvancedConnectedDeviceDashboardFragment.SEARCH_INDEX_DATA_PROVIDER
                        .getXmlResourcesToIndex(RuntimeEnvironment.application, true /* enabled */);

        assertThat(indexRes).isNotNull();
        assertThat(indexRes.get(0).xmlResId).isEqualTo(mFragment.getPreferenceScreenResId());
    }

    @Test
    public void testGetCategoryKey_returnCategoryDevice() {
        assertThat(mFragment.getCategoryKey()).isEqualTo(CategoryKey.CATEGORY_DEVICE);
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    public void isPageSearchEnabled_topLevelBluetoothEnabled_returnsFalse() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true");

        boolean enabled = (Boolean) ReflectionHelpers.callInstanceMethod(
                AdvancedConnectedDeviceDashboardFragment.SEARCH_INDEX_DATA_PROVIDER,
                "isPageSearchEnabled",
                ReflectionHelpers.ClassParameter.from(Context.class, mContext));

        assertThat(enabled).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    public void isPageSearchEnabled_topLevelBluetoothDisabled_returnsTrue() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false");

        boolean enabled = (Boolean) ReflectionHelpers.callInstanceMethod(
                AdvancedConnectedDeviceDashboardFragment.SEARCH_INDEX_DATA_PROVIDER,
                "isPageSearchEnabled",
                ReflectionHelpers.ClassParameter.from(Context.class, mContext));

        assertThat(enabled).isTrue();
    }

    @Test
    public void onAttach_initializesPrintSettingPreferenceController() {
        SettingsActivity activity =
                Robolectric.buildActivity(SettingsActivity.class).create().get();
        AdvancedConnectedDeviceDashboardFragment fragment =
                new AdvancedConnectedDeviceDashboardFragment();
        activity.getSupportFragmentManager().beginTransaction().add(fragment, "test").commitNow();

        assertThat(hasController(fragment, PrintSettingPreferenceController.class)).isTrue();
    }

    private boolean hasController(
            AdvancedConnectedDeviceDashboardFragment fragment, Class<?> clazz) {
        try {
            Field field = com.android.settings.dashboard.DashboardFragment.class
                    .getDeclaredField("mPreferenceControllers");
            field.setAccessible(true);
            Map<Class, List<?>> map = (Map<Class, List<?>>) field.get(fragment);
            return map != null && map.containsKey(clazz) && !map.get(clazz).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }
}
