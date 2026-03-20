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

import static org.mockito.Mockito.when;

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.widget.LayoutPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class UsbDeviceDetailsHeaderControllerTest {
    @Mock private UsbBackend mUsbBackend;
    @Mock private UsbDeviceDetailsFragment mFragment;
    @Mock private UsbDevice mUsbDevice;

    private AutoCloseable mOpenMocks;
    private Context mContext;
    private PreferenceScreen mScreen;
    private UsbDeviceDetailsHeaderController mUsbDeviceDetailsHeaderController;

    @Before
    public void setUp() {
        mOpenMocks = MockitoAnnotations.openMocks(this);

        mContext = RuntimeEnvironment.getApplication();
        mScreen = new PreferenceManager(mContext).createPreferenceScreen(mContext);

        mUsbDeviceDetailsHeaderController =
                new UsbDeviceDetailsHeaderController(mContext, mFragment, mUsbBackend, mUsbDevice);

        final LayoutPreference preference =
                new LayoutPreference(mContext, R.layout.usb_device_entity_header);
        preference.setKey(mUsbDeviceDetailsHeaderController.getPreferenceKey());
        mScreen.addPreference(preference);
    }

    @After
    public void tearDown() throws Exception {
        mOpenMocks.close();
    }

    @Test
    public void displayPreference_setsTitleView() {
        final String usbDeviceName = "Usb Device Name";

        when(mUsbBackend.getDeviceName(mUsbDevice)).thenReturn(usbDeviceName);

        mUsbDeviceDetailsHeaderController.displayPreference(mScreen);

        final LayoutPreference preference =
                mScreen.findPreference(mUsbDeviceDetailsHeaderController.getPreferenceKey());
        assertThat(preference).isNotNull();

        final TextView titleView = preference.findViewById(R.id.usb_device_header_title);
        assertThat(titleView).isNotNull();

        final CharSequence title = titleView.getText();
        assertThat(title).isNotNull();
        assertThat(title.toString()).isEqualTo(usbDeviceName);
    }
}
