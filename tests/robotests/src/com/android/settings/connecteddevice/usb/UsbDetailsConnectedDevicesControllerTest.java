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

import static android.hardware.usb.flags.Flags.FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS;

import static com.android.settings.connecteddevice.usb.UsbDetailsConnectedDevicesController.createDevicePreferenceKey;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import static java.util.Objects.requireNonNull;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Bundle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.core.graphics.drawable.IconCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.SubSettings;
import com.android.settings.Utils;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.utils.StringUtil;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
public class UsbDetailsConnectedDevicesControllerTest {
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock private UsbBackend mUsbBackend;
    @Mock private UsbDetailsFragment mFragment;
    @Mock private Lifecycle mLifecycle;
    @Mock private LifecycleOwner mLifecycleOwner;

    private AutoCloseable mOpenMocks;
    private Context mContext;
    private Bitmap mExpectedPreferenceIcon;
    private PreferenceScreen mScreen;
    private UsbDetailsConnectedDevicesController mUsbDetailsConnectedDevicesController;

    private void checkEmptyPreferenceCategory(PreferenceCategory preferenceCategory) {
        assertThat(preferenceCategory.isVisible()).isFalse();
        assertThat(preferenceCategory.getPreferenceCount()).isEqualTo(0);
    }

    private void checkPreferenceCategory(
            PreferenceCategory preferenceCategory, int expectedPreferenceCount) {
        assertThat(preferenceCategory.isVisible()).isTrue();
        assertThat(preferenceCategory.getPreferenceCount()).isEqualTo(expectedPreferenceCount);
    }

    private void checkPreference(
            Preference preference, String expectedTitle, int expectedPackageCount) {
        final Bitmap preferenceIcon =
                Utils.createIconWithDrawable(preference.getIcon()).getBitmap();
        assertThat(preferenceIcon).isNotNull();
        assertThat(preferenceIcon.sameAs(mExpectedPreferenceIcon)).isTrue();

        final CharSequence preferenceTitle = preference.getTitle();
        assertThat(preferenceTitle).isNotNull();
        assertThat(preferenceTitle.toString()).isEqualTo(expectedTitle);

        final String expectedSummary =
                StringUtil.getIcuPluralsString(
                        mContext, expectedPackageCount, R.string.usb_connected_device_summary);
        final CharSequence preferenceSummary = preference.getSummary();
        assertThat(preferenceSummary).isNotNull();
        assertThat(preferenceSummary.toString()).isEqualTo(expectedSummary);
    }

    @Before
    public void setUp() {
        mOpenMocks = MockitoAnnotations.openMocks(this);

        mContext = Robolectric.setupActivity(FragmentActivity.class);
        mExpectedPreferenceIcon =
                Utils.createIconWithDrawable(
                                IconCompat.createWithResource(mContext, R.drawable.ic_usb)
                                        .loadDrawable(mContext))
                        .getBitmap();

        when(mFragment.getContext()).thenReturn(mContext);
        when(mFragment.getSettingsLifecycle()).thenReturn(mLifecycle);

        mScreen = new PreferenceManager(mContext).createPreferenceScreen(mContext);

        mUsbDetailsConnectedDevicesController =
                new UsbDetailsConnectedDevicesController(mContext, mFragment, mUsbBackend);

        PreferenceCategory preference = new PreferenceCategory(mContext);
        preference.setKey(mUsbDetailsConnectedDevicesController.getPreferenceKey());
        mScreen.addPreference(preference);
    }

    @After
    public void tearDown() throws Exception {
        mOpenMocks.close();
    }

    @Test
    @DisableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicesPreferences_featureDisabled() {
        final Map<String, UsbDevice> usbDevices = Map.of("usbDeviceName", mock(UsbDevice.class));
        when(mUsbBackend.getUsbDevices()).thenReturn(usbDevices);

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkEmptyPreferenceCategory(preferenceCategory);
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicesPreferences_NoDevices() {
        when(mUsbBackend.getUsbDevices()).thenReturn(Map.of());

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkEmptyPreferenceCategory(preferenceCategory);
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicesPreferences() {
        final UsbDevice firstUsbDevice = mock(UsbDevice.class);
        final UsbDevice secondUsbDevice = mock(UsbDevice.class);
        final UsbDevice thirdUsbDevice = mock(UsbDevice.class);

        final String firstUsbDeviceName = "firstDeviceName";
        final String secondUsbDeviceName = "secondDeviceName";
        final String thirdUsbDeviceName = "thirdDeviceName";

        final List<String> firstPackages = List.of();
        final List<String> secondPackages = List.of("firstPackage");
        final List<String> thirdPackages = List.of("firstPackage", "secondPackage");

        final Map<String, UsbDevice> usbDevices =
                Map.of(
                        firstUsbDeviceName,
                        firstUsbDevice,
                        secondUsbDeviceName,
                        secondUsbDevice,
                        thirdUsbDeviceName,
                        thirdUsbDevice);
        final Map<String, String> expectedTitles =
                Map.of(
                        createDevicePreferenceKey(firstUsbDevice),
                        firstUsbDeviceName,
                        createDevicePreferenceKey(secondUsbDevice),
                        secondUsbDeviceName,
                        createDevicePreferenceKey(thirdUsbDevice),
                        thirdUsbDeviceName);
        final Map<String, Integer> expectedPackageCount =
                Map.of(
                        createDevicePreferenceKey(firstUsbDevice),
                        firstPackages.size(),
                        createDevicePreferenceKey(secondUsbDevice),
                        secondPackages.size(),
                        createDevicePreferenceKey(thirdUsbDevice),
                        thirdPackages.size());

        when(mUsbBackend.getUsbDevices()).thenReturn(usbDevices);
        when(mUsbBackend.getDeviceName(firstUsbDevice)).thenReturn(firstUsbDeviceName);
        when(mUsbBackend.getDeviceName(secondUsbDevice)).thenReturn(secondUsbDeviceName);
        when(mUsbBackend.getDeviceName(thirdUsbDevice)).thenReturn(thirdUsbDeviceName);
        when(mUsbBackend.getPackagesWithPermission(firstUsbDevice)).thenReturn(firstPackages);
        when(mUsbBackend.getPackagesWithPermission(secondUsbDevice)).thenReturn(secondPackages);
        when(mUsbBackend.getPackagesWithPermission(thirdUsbDevice)).thenReturn(thirdPackages);

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkPreferenceCategory(preferenceCategory, expectedTitles.size());

        for (int i = 0; i < preferenceCategory.getPreferenceCount(); ++i) {
            final Preference preference = preferenceCategory.getPreference(i);
            checkPreference(
                    preference,
                    expectedTitles.get(preference.getKey()),
                    expectedPackageCount.get(preference.getKey()));
        }
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicePreferences_usbPermissionChanged_addDevice() {
        when(mUsbBackend.getUsbDevices()).thenReturn(Map.of());

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkEmptyPreferenceCategory(preferenceCategory);

        mUsbDetailsConnectedDevicesController.onStart(mLifecycleOwner);

        final UsbDevice usbDevice = mock(UsbDevice.class);
        final String usbDeviceName = "usbDeviceName";
        final List<String> packagesWithPermission = List.of("package");

        when(mUsbBackend.getDeviceName(usbDevice)).thenReturn(usbDeviceName);
        when(mUsbBackend.getPackagesWithPermission(usbDevice)).thenReturn(packagesWithPermission);

        final Intent intent = new Intent(UsbManager.ACTION_USB_PERMISSION_CHANGED);
        intent.putExtra(UsbManager.EXTRA_DEVICE, usbDevice);
        intent.setPackage(mContext.getPackageName());
        mContext.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 1);

        final Preference preference = preferenceCategory.getPreference(0);
        checkPreference(preference, usbDeviceName, packagesWithPermission.size());
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicePreferences_usbPermissionChanged_updateDevice() {
        final UsbDevice usbDevice = mock(UsbDevice.class);
        final String usbDeviceName = "usbDeviceName";
        final List<String> packagesWithPermission = new ArrayList<>(List.of("first_package"));

        when(mUsbBackend.getUsbDevices()).thenReturn(Map.of(usbDeviceName, usbDevice));
        when(mUsbBackend.getDeviceName(usbDevice)).thenReturn(usbDeviceName);
        when(mUsbBackend.getPackagesWithPermission(usbDevice)).thenReturn(packagesWithPermission);

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 1);

        final Preference preference = preferenceCategory.getPreference(0);
        checkPreference(preference, usbDeviceName, packagesWithPermission.size());

        mUsbDetailsConnectedDevicesController.onStart(mLifecycleOwner);

        packagesWithPermission.add("second_package");
        when(mUsbBackend.getPackagesWithPermission(usbDevice)).thenReturn(packagesWithPermission);

        final Intent intent = new Intent(UsbManager.ACTION_USB_PERMISSION_CHANGED);
        intent.putExtra(UsbManager.EXTRA_DEVICE, usbDevice);
        mContext.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 1);
        checkPreference(preference, usbDeviceName, packagesWithPermission.size());
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicePreferences_onPackageRemoved_updateDevices() {
        final UsbDevice firstUsbDevice = mock(UsbDevice.class);
        final String firstUsbDeviceName = "firstUsbDeviceName";
        final List<String> firstPackagesWithPermission =
                new ArrayList<>(List.of("package_to_remove"));

        final UsbDevice secondUsbDevice = mock(UsbDevice.class);
        final String secondUsbDeviceName = "secondUsbDeviceName";
        final List<String> secondPackagesWithPermission =
                new ArrayList<>(List.of("package_not_to_remove", "package_to_remove"));

        when(mUsbBackend.getUsbDevices())
                .thenReturn(
                        Map.of(
                                firstUsbDeviceName,
                                firstUsbDevice,
                                secondUsbDeviceName,
                                secondUsbDevice));
        when(mUsbBackend.getDeviceName(firstUsbDevice)).thenReturn(firstUsbDeviceName);
        when(mUsbBackend.getDeviceName(secondUsbDevice)).thenReturn(secondUsbDeviceName);
        when(mUsbBackend.getPackagesWithPermission(firstUsbDevice))
                .thenReturn(firstPackagesWithPermission);
        when(mUsbBackend.getPackagesWithPermission(secondUsbDevice))
                .thenReturn(secondPackagesWithPermission);

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 2);

        final Preference firstPreference =
                requireNonNull(
                        preferenceCategory.findPreference(
                                createDevicePreferenceKey(firstUsbDevice)));
        checkPreference(firstPreference, firstUsbDeviceName, /* expectedPackageCount= */ 1);

        final Preference secondPreference =
                requireNonNull(
                        preferenceCategory.findPreference(
                                createDevicePreferenceKey(secondUsbDevice)));
        checkPreference(secondPreference, secondUsbDeviceName, /* expectedPackageCount= */ 2);

        mUsbDetailsConnectedDevicesController.onStart(mLifecycleOwner);

        firstPackagesWithPermission.remove("package_to_remove");
        when(mUsbBackend.getPackagesWithPermission(firstUsbDevice))
                .thenReturn(firstPackagesWithPermission);

        final Intent intent = new Intent(Intent.ACTION_PACKAGE_FULLY_REMOVED);
        intent.setData(Uri.parse("package:package_to_remove"));
        mContext.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 2);

        checkPreference(firstPreference, firstUsbDeviceName, /* expectedPackageCount= */ 0);
        checkPreference(secondPreference, secondUsbDeviceName, /* expectedPackageCount= */ 1);
    }

    @Test
    @EnableFlags(FLAG_ENABLE_PERSISTENT_USB_DEVICE_PERMISSIONS)
    public void connectedUsbDevicesPreferences_onClick_launchesFragment() {
        final UsbDevice usbDevice = mock(UsbDevice.class);
        final String usbDeviceName = "usbDeviceName";

        when(mUsbBackend.getDeviceName(usbDevice)).thenReturn(usbDeviceName);
        when(mUsbBackend.getUsbDevices()).thenReturn(Map.of(usbDeviceName, usbDevice));

        mUsbDetailsConnectedDevicesController.displayPreference(mScreen);
        final PreferenceCategory preferenceCategory =
                requireNonNull(
                        mScreen.findPreference(
                                mUsbDetailsConnectedDevicesController.getPreferenceKey()));
        checkPreferenceCategory(preferenceCategory, /* expectedPreferenceCount= */ 1);

        final Preference preference = preferenceCategory.getPreference(0);
        preference.performClick();

        final Intent intent = shadowOf((Activity) mContext).getNextStartedActivity();
        assertThat(intent).isNotNull();
        assertThat(intent.getComponent()).isNotNull();
        assertThat(intent.getComponent().getClassName()).isEqualTo(SubSettings.class.getName());
        assertThat(intent.getStringExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT))
                .isEqualTo(UsbDeviceDetailsFragment.class.getName());

        final Bundle bundle = intent.getBundleExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS);
        assertThat(bundle).isNotNull();
        assertThat(bundle.getParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, UsbDevice.class))
                .isEqualTo(usbDevice);
    }
}
