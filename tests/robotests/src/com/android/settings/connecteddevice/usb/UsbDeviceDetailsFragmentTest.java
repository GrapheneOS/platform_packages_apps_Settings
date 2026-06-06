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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

import androidx.fragment.app.FragmentActivity;
import androidx.test.core.app.ApplicationProvider;

import com.android.settingslib.core.AbstractPreferenceController;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.androidx.fragment.FragmentController;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class UsbDeviceDetailsFragmentTest {
    private static final String USB_DEVICE_NAME = "USB DEVICE NAME";

    public static class TestUsbDeviceDetailsFragment extends UsbDeviceDetailsFragment {
        @SuppressLint("StaticFieldLeak")
        private static UsbBackend sUsbBackend;

        @Override
        UsbBackend createUsbBackend(Context context) {
            return sUsbBackend;
        }

        @Override
        protected List<AbstractPreferenceController> createPreferenceControllers(Context context) {
            return new ArrayList<>();
        }
    }

    @Mock private UsbBackend mUsbBackend;
    @Mock private UsbDevice mUsbDevice;

    private AutoCloseable mOpenMocks;
    private UsbDeviceDetailsFragment mFragment;

    @Before
    public void setUp() {
        mOpenMocks = MockitoAnnotations.openMocks(this);

        when(mUsbDevice.getDeviceName()).thenReturn(USB_DEVICE_NAME);

        TestUsbDeviceDetailsFragment.sUsbBackend = mUsbBackend;

        mFragment = new TestUsbDeviceDetailsFragment();
    }

    @After
    public void tearDown() throws Exception {
        TestUsbDeviceDetailsFragment.sUsbBackend = null;

        mOpenMocks.close();
    }

    @Test
    public void prepareFields_nullArguments_finishesActivity() {
        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, (Bundle) null)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void prepareFields_missingUsbDevice_finishesActivity() {
        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, new Bundle())
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void prepareFields_nullUsbDevice_finishesActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, null);

        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, bundle)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void prepareFields_usbDeviceAlreadyDisconnected_finishesActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(false);

        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, bundle)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void usbDeviceDetailsFragment_validArguments_doesNotFinishActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(true);

        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, bundle)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isFalse();
    }

    @Test
    public void usbDeviceDetailsFragment_usbReceiverManagement() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(true);

        final ShadowApplication shadowApplication =
                Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext());
        final Intent intent = new Intent(UsbManager.ACTION_USB_DEVICE_DETACHED);
        final FragmentController<UsbDeviceDetailsFragment> fragmentController =
                FragmentController.of(mFragment, bundle).create().start();

        assertThat(shadowApplication.hasReceiverForIntent(intent)).isFalse();

        fragmentController.resume();
        assertThat(shadowApplication.hasReceiverForIntent(intent)).isTrue();

        fragmentController.pause();
        assertThat(shadowApplication.hasReceiverForIntent(intent)).isFalse();
    }

    @Test
    public void onResume_deviceDisconnectedBeforeReceiverConnected_finishesActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(true);

        final FragmentController<UsbDeviceDetailsFragment> fragmentController =
                FragmentController.of(mFragment, bundle).create().start();
        final FragmentActivity fragmentActivity = fragmentController.get().getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isFalse();

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(false);

        fragmentController.resume();

        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void onReceive_detachedUsbDeviceMatches_finishesActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(true);

        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, bundle)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isFalse();

        final Intent intent = new Intent(UsbManager.ACTION_USB_DEVICE_DETACHED);
        intent.putExtra(UsbManager.EXTRA_DEVICE, mUsbDevice);
        fragmentActivity.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        assertThat(fragmentActivity.isFinishing()).isTrue();
    }

    @Test
    public void onReceive_detachedUsbDeviceDoesNotMatch_doesNotFinishActivity() {
        final Bundle bundle = new Bundle();
        bundle.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, mUsbDevice);

        when(mUsbBackend.isUsbDeviceConnected(mUsbDevice)).thenReturn(true);

        final FragmentActivity fragmentActivity =
                FragmentController.of(mFragment, bundle)
                        .create()
                        .start()
                        .resume()
                        .get()
                        .getActivity();

        assertThat(fragmentActivity).isNotNull();
        assertThat(fragmentActivity.isFinishing()).isFalse();

        final Intent intent = new Intent(UsbManager.ACTION_USB_DEVICE_DETACHED);
        final UsbDevice anotherUsbDevice = mock(UsbDevice.class);
        intent.putExtra(UsbManager.EXTRA_DEVICE, anotherUsbDevice);
        fragmentActivity.sendBroadcast(intent);
        ShadowLooper.idleMainLooper();

        assertThat(fragmentActivity.isFinishing()).isFalse();
    }
}
