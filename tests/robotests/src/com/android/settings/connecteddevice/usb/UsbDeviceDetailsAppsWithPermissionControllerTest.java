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

package com.android.settings.connecteddevice.usb;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.view.View;
import android.widget.TextView;

import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.R;
import com.android.settings.testutils.PreferenceExtKt;
import com.android.settingslib.applications.AppUtils;
import com.android.settingslib.applications.ApplicationsState;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.widget.LayoutPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {UsbDeviceDetailsAppsWithPermissionControllerTest.ShadowAppUtils.class})
public class UsbDeviceDetailsAppsWithPermissionControllerTest {
    @Mock private ApplicationsState mApplicationsState;
    @Mock private ApplicationsState.Session mApplicationsStateSession;
    @Mock private UsbBackend mUsbBackend;
    @Mock private UsbDeviceDetailsFragment mFragment;
    @Mock private Lifecycle mLifecycle;
    @Mock private LifecycleOwner mLifecycleOwner;
    @Mock private UsbDevice mUsbDevice;

    private AutoCloseable mOpenMocks;
    private Context mContext;
    private PreferenceScreen mScreen;
    private UsbDeviceDetailsAppsWithPermissionController
            mUsbDeviceDetailsAppsWithPermissionController;

    @Implements(AppUtils.class)
    public static class ShadowAppUtils {
        @Implementation
        protected static void preloadTopIcons(
                Context context, ArrayList<ApplicationsState.AppEntry> appEntries, int number) {}

        @Implementation
        protected static Drawable getIconFromCache(ApplicationsState.AppEntry appEntry) {
            return appEntry != null ? appEntry.icon : null;
        }
    }

    private ApplicationsState.AppEntry mockAppEntry(
            String packageName, String label, Drawable icon, int uid) {
        final ApplicationInfo applicationInfo = new ApplicationInfo();
        applicationInfo.packageName = packageName;
        applicationInfo.uid = uid;

        final ApplicationsState.AppEntry appEntry = mock(ApplicationsState.AppEntry.class);
        appEntry.info = applicationInfo;
        appEntry.label = label;
        appEntry.icon = icon;
        appEntry.mounted = true;

        return appEntry;
    }

    private void emptyPreferenceCategoryCheck(PreferenceCategory preferenceCategory) {
        assertThat(preferenceCategory.getTitle()).isNull();
        assertThat(preferenceCategory.getPreferenceCount()).isEqualTo(1);

        final LayoutPreference emptyPreference =
                (LayoutPreference) preferenceCategory.getPreference(0);
        final TextView titleView = emptyPreference.findViewById(android.R.id.title);
        assertThat(titleView).isNotNull();

        final CharSequence title = titleView.getText();
        assertThat(title).isNotNull();
        assertThat(title.toString())
                .isEqualTo(mContext.getString(R.string.usb_device_details_no_apps_with_permission));
    }

    private void preferenceCategoryCheck(
            PreferenceCategory preferenceCategory, int expectedPackageCount) {
        final CharSequence preferenceCategoryTitle = preferenceCategory.getTitle();
        assertThat(preferenceCategoryTitle).isNotNull();
        assertThat(preferenceCategoryTitle.toString())
                .isEqualTo(mContext.getString(R.string.usb_device_details_apps_with_permission));
        assertThat(preferenceCategory.getPreferenceCount()).isEqualTo(expectedPackageCount);
    }

    private String getAppPreferenceKey(ApplicationInfo appInfo) {
        return UsbDeviceDetailsAppsWithPermissionController.createUsbDeviceDetailsAppPreferenceKey(
                appInfo.packageName, appInfo.uid);
    }

    private void appPreferenceCheck(Preference preference, ApplicationsState.AppEntry appEntry) {
        final Drawable preferenceIcon = preference.getIcon();
        assertThat(preferenceIcon).isNotNull();
        assertThat(preferenceIcon).isEqualTo(appEntry.icon);

        final CharSequence preferenceTitle = preference.getTitle();
        assertThat(preferenceTitle).isNotNull();
        assertThat(preferenceTitle.toString()).isEqualTo(appEntry.label);
    }

    @Before
    public void setUp() {
        mOpenMocks = MockitoAnnotations.openMocks(this);

        mContext = RuntimeEnvironment.getApplication();
        mScreen = new PreferenceManager(mContext).createPreferenceScreen(mContext);

        ReflectionHelpers.setStaticField(ApplicationsState.class, "sInstance", mApplicationsState);
        when(mApplicationsState.newSession(any(), any())).thenReturn(mApplicationsStateSession);

        when(mFragment.getSettingsLifecycle()).thenReturn(mLifecycle);

        mUsbDeviceDetailsAppsWithPermissionController =
                new UsbDeviceDetailsAppsWithPermissionController(
                        mContext, mFragment, mUsbBackend, mUsbDevice);

        mUsbDeviceDetailsAppsWithPermissionController.onStart(mLifecycleOwner);

        final PreferenceCategory preference = new PreferenceCategory(mContext);
        preference.setKey(mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        mScreen.addPreference(preference);
    }

    @After
    public void tearDown() throws Exception {
        mUsbDeviceDetailsAppsWithPermissionController.onStop(mLifecycleOwner);
        ReflectionHelpers.setStaticField(ApplicationsState.class, "sInstance", null);
        mOpenMocks.close();
    }

    @Test
    public void displayPreferences_noAppsWithPermission_showsEmptyListPreference() {
        when(mUsbBackend.getPackagesWithPermission(mUsbDevice)).thenReturn(Collections.emptyList());

        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);
        mUsbDeviceDetailsAppsWithPermissionController.onLoadEntriesCompleted();

        final PreferenceCategory preferenceCategory =
                mScreen.findPreference(
                        mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        assertThat(preferenceCategory).isNotNull();
        emptyPreferenceCategoryCheck(preferenceCategory);
    }

    @Test
    public void onRebuildComplete_noFilteredApps_showsEmptyListPreference() {
        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);
        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(new ArrayList<>());

        final PreferenceCategory preferenceCategory =
                mScreen.findPreference(
                        mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        assertThat(preferenceCategory).isNotNull();
        emptyPreferenceCategoryCheck(preferenceCategory);
    }

    @Test
    public void displayPreference_hasApps_showsAppsList() {
        final ApplicationsState.AppEntry firstAppEntry =
                mockAppEntry(
                        /* packageName= */ "com.first.app",
                        /* label= */ "First App Label",
                        /* icon= */ new ColorDrawable(0xFFFFFFFF),
                        /* uid= */ 1);
        final ApplicationsState.AppEntry secondAppEntry =
                mockAppEntry(
                        /* packageName= */ "com.second.app",
                        /* label= */ "Second App Label",
                        /* icon= */ new ColorDrawable(0x00000000),
                        /* uid= */ 2);

        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);
        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(
                new ArrayList<>(List.of(firstAppEntry, secondAppEntry)));

        final PreferenceCategory preferenceCategory =
                mScreen.findPreference(
                        mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        assertThat(preferenceCategory).isNotNull();
        preferenceCategoryCheck(preferenceCategory, /* expectedPackageCount= */ 2);

        final Preference firstAppPreference =
                preferenceCategory.findPreference(getAppPreferenceKey(firstAppEntry.info));
        assertThat(firstAppPreference).isNotNull();
        appPreferenceCheck(firstAppPreference, firstAppEntry);

        final Preference secondAppPreference =
                preferenceCategory.findPreference(getAppPreferenceKey(secondAppEntry.info));
        assertThat(secondAppPreference).isNotNull();
        appPreferenceCheck(secondAppPreference, secondAppEntry);
    }

    @Test
    public void appPreferenceClick_revokesPermission() {
        final ApplicationsState.AppEntry appEntry =
                mockAppEntry(
                        /* packageName= */ "com.test.app",
                        /* label= */ "Test App Label",
                        /* icon= */ new ColorDrawable(0xFFFFFFFF),
                        /* uid= */ 1);

        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);
        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(
                new ArrayList<>(List.of(appEntry)));

        final PreferenceCategory preferenceCategory =
                mScreen.findPreference(
                        mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        assertThat(preferenceCategory).isNotNull();
        preferenceCategoryCheck(preferenceCategory, /* expectedPackageCount= */ 1);

        final Preference appPreference = preferenceCategory.getPreference(0);
        appPreferenceCheck(appPreference, appEntry);

        final PreferenceViewHolder holder = PreferenceExtKt.inflateViewHolder(appPreference);
        appPreference.onBindViewHolder(holder);

        final View removeButton =
                holder.findViewById(R.id.usb_device_details_remove_permission_button);
        assertThat(removeButton).isNotNull();
        removeButton.performClick();

        verify(mUsbBackend).revokeDevicePermission(mUsbDevice, appEntry.info.packageName);
    }

    @Test
    public void permissionChanged_schedulesRebuild() {
        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);

        when(mUsbBackend.getPackagesWithPermission(mUsbDevice)).thenReturn(List.of("com.test.app"));

        final Intent intent = new Intent(UsbManager.ACTION_USB_PERMISSION_CHANGED);
        intent.putExtra(UsbManager.EXTRA_DEVICE, mUsbDevice);
        mContext.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        verify(mApplicationsStateSession).rebuild(any(), eq(ApplicationsState.ALPHA_COMPARATOR));
    }

    @Test
    public void onRebuildComplete_stateChanges() {
        final ApplicationsState.AppEntry appEntry =
                mockAppEntry(
                        /* packageName= */ "com.test.app",
                        /* label= */ "Test App Label",
                        /* icon= */ new ColorDrawable(0xFFFFFFFF),
                        /* uid= */ 1);

        mUsbDeviceDetailsAppsWithPermissionController.displayPreference(mScreen);
        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(new ArrayList<>());

        final PreferenceCategory preferenceCategory =
                mScreen.findPreference(
                        mUsbDeviceDetailsAppsWithPermissionController.getPreferenceKey());
        assertThat(preferenceCategory).isNotNull();
        emptyPreferenceCategoryCheck(preferenceCategory);

        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(
                new ArrayList<>(List.of(appEntry)));
        preferenceCategoryCheck(preferenceCategory, /* expectedPackageCount= */ 1);

        final Preference appPreference = preferenceCategory.getPreference(0);
        assertThat(appPreference).isNotNull();
        appPreferenceCheck(appPreference, appEntry);

        mUsbDeviceDetailsAppsWithPermissionController.onRebuildComplete(new ArrayList<>());
        emptyPreferenceCategoryCheck(preferenceCategory);
    }
}
