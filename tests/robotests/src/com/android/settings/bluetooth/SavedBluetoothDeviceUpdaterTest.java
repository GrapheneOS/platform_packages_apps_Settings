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
package com.android.settings.bluetooth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.Pair;

import com.android.settings.connecteddevice.DevicePreferenceCallback;
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager;
import com.android.settingslib.bluetooth.LocalBluetoothManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowBluetoothAdapter.class})
public class SavedBluetoothDeviceUpdaterTest {

    private static final String MAC_ADDRESS = "04:52:C7:0B:D8:3C";
    private static final String TEST_EXCLUSIVE_MANAGER = "com.test.manager";

    @Mock private DevicePreferenceCallback mDevicePreferenceCallback;
    @Mock private CachedBluetoothDevice mCachedBluetoothDevice;
    @Mock private BluetoothDevice mBluetoothDevice;
    @Mock private BluetoothAdapter mBluetoothAdapter;
    @Mock private CachedBluetoothDeviceManager mDeviceManager;
    @Mock private LocalBluetoothManager mBluetoothManager;
    @Mock private Drawable mDrawable;
    @Mock private PackageManager mPackageManager;

    private Context mContext;
    private SavedBluetoothDeviceUpdater mBluetoothDeviceUpdater;
    private BluetoothDevicePreference mPreference;
    private List<CachedBluetoothDevice> mCachedDevices = new ArrayList<>();

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        Pair<Drawable, String> pairs = new Pair<>(mDrawable, "fake_device");
        mContext = spy(RuntimeEnvironment.application);
        when(mCachedBluetoothDevice.getDevice()).thenReturn(mBluetoothDevice);
        when(mCachedBluetoothDevice.getAddress()).thenReturn(MAC_ADDRESS);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mCachedBluetoothDevice.getDrawableWithDescription()).thenReturn(pairs);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);

        mCachedDevices.add(mCachedBluetoothDevice);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(mCachedDevices);
    }

    @Test
    public void onProfileConnectionStateChanged_deviceConnected_removePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        when(mBluetoothDevice.isConnected()).thenReturn(true);

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice, BluetoothProfile.STATE_CONNECTED, BluetoothProfile.A2DP);

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void
            onProfileConnectionStateChanged_showConnectedDevice_inDeviceList_notRemovePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ true);
        when(mBluetoothDevice.isConnected()).thenReturn(true);

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice, BluetoothProfile.STATE_CONNECTED, BluetoothProfile.A2DP);

        verify(mBluetoothDeviceUpdater, never()).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void
            onProfileConnectionStateChanged_showConnectedDevice_notInDeviceList_removePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ true);
        when(mBluetoothDevice.isConnected()).thenReturn(true);
        mCachedDevices.clear();

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice, BluetoothProfile.STATE_CONNECTED, BluetoothProfile.A2DP);

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void onProfileConnectionStateChanged_deviceDisconnected_addPreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        when(mBluetoothDevice.isConnected()).thenReturn(false);

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice, BluetoothProfile.STATE_DISCONNECTED, BluetoothProfile.A2DP);

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void onProfileConnectionStateChanged_leDeviceDisconnected_inDeviceList_addPreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        when(mBluetoothDevice.isConnected()).thenReturn(false);

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice,
                BluetoothProfile.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO);

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void
            onProfileConnectionStateChanged_deviceDisconnected_notInDeviceList_removePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        mCachedDevices.clear();

        mBluetoothDeviceUpdater.onProfileConnectionStateChanged(
                mCachedBluetoothDevice,
                BluetoothProfile.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO);

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void onClick_Preference_setConnect() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        mBluetoothDeviceUpdater.onPreferenceClick(mPreference);

        verify(mCachedBluetoothDevice).connect();
    }

    @Test
    public void onClick_Preference_connected_setActive() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        when(mCachedBluetoothDevice.isConnected()).thenReturn(true);

        mBluetoothDeviceUpdater.onPreferenceClick(mPreference);

        verify(mCachedBluetoothDevice).setActive();
    }

    @Test
    public void forceUpdate_findCachedBluetoothDeviceIsMatched_addPreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedBluetoothDevice);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void forceUpdate_findCachedBluetoothDeviceNotMatched_removePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedBluetoothDevice);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(true);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void forceUpdate_showConnectedDevice_findConnectedDevice_notRemovePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ true);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedBluetoothDevice);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(true);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater, never()).removePreference(mCachedBluetoothDevice);
    }

    @Test
    public void forceUpdate_notFindCachedBluetoothDevice_doNothing() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(null);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater, never()).removePreference(mCachedBluetoothDevice);
        verify(mBluetoothDeviceUpdater, never())
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void forceUpdate_bluetoothAdapterNotEnable_removeAllDevicesFromPreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        cachedDevices.add(mCachedBluetoothDevice);

        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothAdapter.isEnabled()).thenReturn(false);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater).removeAllDevicesFromPreference();
    }

    @Test
    public void forceUpdate_deviceNotContain_removePreference() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);
        final BluetoothDevice device2 = mock(BluetoothDevice.class);
        final CachedBluetoothDevice cachedDevice2 = mock(CachedBluetoothDevice.class);

        mBluetoothDeviceUpdater.mPreferenceMap.put(device2, mPreference);

        when(cachedDevice2.getDevice()).thenReturn(device2);
        when(cachedDevice2.getAddress()).thenReturn("04:52:C7:0B:D8:3S");
        when(mDeviceManager.findDevice(device2)).thenReturn(cachedDevice2);
        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedBluetoothDevice);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater).removePreference(cachedDevice2);
        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void forceUpdate_deviceIsSubDevice_doesNothing() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Set<BluetoothDevice> bluetoothDevices = new HashSet<>();
        bluetoothDevices.add(mBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bluetoothDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(new ArrayList<>(bluetoothDevices));
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedBluetoothDevice);
        when(mDeviceManager.isSubDevice(mBluetoothDevice)).thenReturn(true);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater, never()).removePreference(mCachedBluetoothDevice);
        verify(mBluetoothDeviceUpdater, never())
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void forceUpdate_combinesBondedAndMostRecentlyConnectedDevices() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final BluetoothDevice device1 = mock(BluetoothDevice.class);
        final BluetoothDevice device2 = mock(BluetoothDevice.class);
        final CachedBluetoothDevice cachedDevice1 = mock(CachedBluetoothDevice.class);
        final CachedBluetoothDevice cachedDevice2 = mock(CachedBluetoothDevice.class);

        when(device1.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(device2.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(device1.isConnected()).thenReturn(false);
        when(device2.isConnected()).thenReturn(false);

        when(cachedDevice1.getDevice()).thenReturn(device1);
        when(cachedDevice2.getDevice()).thenReturn(device2);
        when(cachedDevice1.getAddress()).thenReturn("04:52:C7:0B:D8:31");
        when(cachedDevice2.getAddress()).thenReturn("04:52:C7:0B:D8:32");
        Pair<Drawable, String> pairs = new Pair<>(mDrawable, "fake_device");
        when(cachedDevice1.getDrawableWithDescription()).thenReturn(pairs);
        when(cachedDevice2.getDrawableWithDescription()).thenReturn(pairs);

        mCachedDevices.add(cachedDevice1);
        mCachedDevices.add(cachedDevice2);

        final Set<BluetoothDevice> bondedDevices = new HashSet<>();
        bondedDevices.add(device1);
        final List<BluetoothDevice> mostRecentlyConnectedDevices = new ArrayList<>();
        mostRecentlyConnectedDevices.add(device2);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothAdapter.getBondedDevices()).thenReturn(bondedDevices);
        when(mBluetoothAdapter.getMostRecentlyConnectedDevices())
                .thenReturn(mostRecentlyConnectedDevices);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.findDevice(device1)).thenReturn(cachedDevice1);
        when(mDeviceManager.findDevice(device2)).thenReturn(cachedDevice2);

        mBluetoothDeviceUpdater.forceUpdate();

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        cachedDevice1, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        cachedDevice2, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void update_notExclusivelyManagedDevice_addDevice() {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        cachedDevices.add(mCachedBluetoothDevice);

        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        when(mBluetoothDevice.getMetadata(BluetoothDevice.METADATA_EXCLUSIVE_MANAGER))
                .thenReturn(null);

        mBluetoothDeviceUpdater.update(mCachedBluetoothDevice);

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void update_existingExclusivelyManagedDevice_packageEnabled_removePreference()
            throws Exception {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        when(mBluetoothDevice.getMetadata(BluetoothDevice.METADATA_EXCLUSIVE_MANAGER))
                .thenReturn(TEST_EXCLUSIVE_MANAGER.getBytes());
        doReturn(new ApplicationInfo())
                .when(mPackageManager)
                .getApplicationInfo(TEST_EXCLUSIVE_MANAGER, 0);
        mBluetoothDeviceUpdater.mPreferenceMap.put(mBluetoothDevice, mPreference);

        mBluetoothDeviceUpdater.update(mCachedBluetoothDevice);

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
        verify(mBluetoothDeviceUpdater, never())
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void update_newExclusivelyManagedDevice_packageEnabled_doNotAddPreference()
            throws Exception {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        cachedDevices.add(mCachedBluetoothDevice);
        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        when(mBluetoothDevice.getMetadata(BluetoothDevice.METADATA_EXCLUSIVE_MANAGER))
                .thenReturn(TEST_EXCLUSIVE_MANAGER.getBytes());
        doReturn(new ApplicationInfo())
                .when(mPackageManager)
                .getApplicationInfo(TEST_EXCLUSIVE_MANAGER, 0);

        mBluetoothDeviceUpdater.update(mCachedBluetoothDevice);

        verify(mBluetoothDeviceUpdater).removePreference(mCachedBluetoothDevice);
        verify(mBluetoothDeviceUpdater, never())
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void update_exclusivelyManagedDevice_packageNotInstalled_addDevice() throws Exception {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        cachedDevices.add(mCachedBluetoothDevice);
        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        when(mBluetoothDevice.getMetadata(BluetoothDevice.METADATA_EXCLUSIVE_MANAGER))
                .thenReturn(TEST_EXCLUSIVE_MANAGER.getBytes());
        doThrow(new PackageManager.NameNotFoundException())
                .when(mPackageManager)
                .getApplicationInfo(TEST_EXCLUSIVE_MANAGER, 0);

        mBluetoothDeviceUpdater.update(mCachedBluetoothDevice);

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    @Test
    public void update_exclusivelyManagedDevice_packageNotEnabled_addDevice() throws Exception {
        setUpSavedBluetoothDeviceUpdaterUnderTest(/* showConnectedDevice */ false);
        final Collection<CachedBluetoothDevice> cachedDevices = new ArrayList<>();
        cachedDevices.add(mCachedBluetoothDevice);
        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.enabled = false;
        when(mBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mBluetoothManager.getCachedDeviceManager()).thenReturn(mDeviceManager);
        when(mDeviceManager.getCachedDevicesCopy()).thenReturn(cachedDevices);
        when(mBluetoothDevice.getBondState()).thenReturn(BluetoothDevice.BOND_BONDED);
        when(mBluetoothDevice.isConnected()).thenReturn(false);
        when(mBluetoothDevice.getMetadata(BluetoothDevice.METADATA_EXCLUSIVE_MANAGER))
                .thenReturn(TEST_EXCLUSIVE_MANAGER.getBytes());
        doReturn(appInfo).when(mPackageManager).getApplicationInfo(TEST_EXCLUSIVE_MANAGER, 0);

        mBluetoothDeviceUpdater.update(mCachedBluetoothDevice);

        verify(mBluetoothDeviceUpdater)
                .addPreference(
                        mCachedBluetoothDevice, BluetoothDevicePreference.SortType.TYPE_NO_SORT);
    }

    private void setUpSavedBluetoothDeviceUpdaterUnderTest(boolean showConnectedDevice) {
        mBluetoothDeviceUpdater =
                spy(
                        new SavedBluetoothDeviceUpdater(
                                mContext,
                                mDevicePreferenceCallback,
                                showConnectedDevice,
                                /* metricsCategory= */ 0));
        mBluetoothDeviceUpdater.setPrefContext(mContext);
        mBluetoothDeviceUpdater.mBluetoothAdapter = mBluetoothAdapter;
        mBluetoothDeviceUpdater.mLocalManager = mBluetoothManager;
        mPreference =
                new BluetoothDevicePreference(
                        mContext,
                        mCachedBluetoothDevice,
                        false,
                        BluetoothDevicePreference.SortType.TYPE_DEFAULT);
        doNothing().when(mBluetoothDeviceUpdater).addPreference(any());
        doNothing()
                .when(mBluetoothDeviceUpdater)
                .removePreference(any(CachedBluetoothDevice.class));
    }
}
