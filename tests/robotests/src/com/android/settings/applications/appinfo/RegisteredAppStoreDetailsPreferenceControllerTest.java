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

package com.android.settings.applications.appinfo;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.preference.Preference;

import com.android.settings.core.BasePreferenceController;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class RegisteredAppStoreDetailsPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private PackageManager mPackageManager;
    @Mock
    private PackageInstaller mPackageInstaller;

    private Context mContext;
    private RegisteredAppStoreDetailsPreferenceController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        when(mPackageManager.getPackageInstaller()).thenReturn(mPackageInstaller);
        mController = new RegisteredAppStoreDetailsPreferenceController(mContext, "test_key");
        mController.setPackageName("Package1");
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagEnabled_isRas_shouldReturnAvailable() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(true);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.AVAILABLE);
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagEnabled_notRas_shouldReturnDisabled() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(false);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.DISABLED_FOR_USER);
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagDisabled_isRas_shouldReturnDisabled() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(true);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.DISABLED_FOR_USER);
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_nullPackageName_shouldNotCrashAndReturnDisabled() {
        RegisteredAppStoreDetailsPreferenceController controller =
                new RegisteredAppStoreDetailsPreferenceController(mContext, "test_key");

        assertThat(controller.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.DISABLED_FOR_USER);
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void updateState_hasStoreInfo_setsIntentWithDeveloperUri() throws Exception {
        PackageInfo packageInfo = new PackageInfo();
        packageInfo.packageName = "Package1";
        when(mPackageManager.getPackageInfo(
                eq("Package1"), any(PackageManager.PackageInfoFlags.class)))
                .thenReturn(packageInfo);

        Uri uri = Uri.parse("https://example.com/store");
        PackageInstaller.RegisteredAppStoreInfo storeInfo =
                new PackageInstaller.RegisteredAppStoreInfo("Store Dev", uri);
        when(mPackageInstaller.getRegisteredAppStoreInfo(packageInfo)).thenReturn(storeInfo);

        mController.setPackageName("Package1");
        Preference preference = new Preference(mContext);
        mController.updateState(preference);

        assertThat(preference.isEnabled()).isTrue();
        Intent intent = preference.getIntent();
        assertThat(intent).isNotNull();
        assertThat(intent.getAction()).isEqualTo(Intent.ACTION_VIEW);
        assertThat(intent.getData()).isEqualTo(uri);
    }

    @Test
    public void updateState_nullPackageName_disablesPreference() {
        RegisteredAppStoreDetailsPreferenceController controller =
                new RegisteredAppStoreDetailsPreferenceController(mContext, "test_key");
        Preference preference = new Preference(mContext);
        controller.updateState(preference);

        assertThat(preference.isEnabled()).isFalse();
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void fetchStoreInfo_packageManagerThrows_disablesPreference()
            throws Exception {
        when(mPackageManager.getPackageInfo(
                eq("Package1"), any(PackageManager.PackageInfoFlags.class)))
                .thenThrow(new PackageManager.NameNotFoundException());

        mController.setPackageName("Package1");
        Preference preference = new Preference(mContext);
        mController.updateState(preference);

        assertThat(mController.getStoreInfo()).isNull();
        assertThat(preference.isEnabled()).isFalse();
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void updateState_nullStoreInfo_disablesPreference() throws Exception {
        PackageInfo packageInfo = new PackageInfo();
        packageInfo.packageName = "Package1";
        when(mPackageManager.getPackageInfo(
                eq("Package1"), any(PackageManager.PackageInfoFlags.class)))
                .thenReturn(packageInfo);

        when(mPackageInstaller.getRegisteredAppStoreInfo(packageInfo)).thenReturn(null);

        mController.setPackageName("Package1");
        Preference preference = new Preference(mContext);
        mController.updateState(preference);

        assertThat(preference.isEnabled()).isFalse();
    }
}


