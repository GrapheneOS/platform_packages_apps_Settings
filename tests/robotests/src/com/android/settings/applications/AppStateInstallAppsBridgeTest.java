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

package com.android.settings.applications;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.IPackageManager;
import android.content.pm.PackageManager;
import android.os.RemoteException;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class AppStateInstallAppsBridgeTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PACKAGE_NAME = "com.example.app";
    private static final int UID = 10001;

    @Mock
    private Context mContext;
    @Mock
    private PackageManager mPackageManager;
    @Mock
    private IPackageManager mIpm;
    @Mock
    private AppOpsManager mAppOpsManager;

    private AppStateInstallAppsBridge mBridge;

    @Before
    public void setUp() throws RemoteException {
        MockitoAnnotations.initMocks(this);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        when(mContext.getSystemService(Context.APP_OPS_SERVICE)).thenReturn(mAppOpsManager);
        mBridge = new AppStateInstallAppsBridge(mContext, null, null, mIpm, mAppOpsManager);
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void createInstallAppsStateFor_qualifiedRasApp_isNotPotentialAppSource()
            throws RemoteException {
        when(mPackageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true);
        when(mIpm.getAppOpPermissionPackages(
                eq(Manifest.permission.REQUEST_INSTALL_PACKAGES), anyInt()))
                .thenReturn(new String[] {PACKAGE_NAME});
        when(mAppOpsManager.checkOpNoThrow(
                eq(AppOpsManager.OP_REQUEST_INSTALL_PACKAGES), eq(UID), eq(PACKAGE_NAME)))
                .thenReturn(AppOpsManager.MODE_ALLOWED);

        AppStateInstallAppsBridge.InstallAppsState state =
                mBridge.createInstallAppsStateFor(PACKAGE_NAME, UID);

        assertThat(state.isPotentialAppSource()).isFalse();
        assertThat(state.canInstallApps()).isFalse();
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void createInstallAppsStateFor_notRasApp_isPotentialAppSource()
            throws RemoteException {
        when(mPackageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(false);
        when(mIpm.getAppOpPermissionPackages(
                eq(Manifest.permission.REQUEST_INSTALL_PACKAGES), anyInt()))
                .thenReturn(new String[] {PACKAGE_NAME});
        when(mAppOpsManager.checkOpNoThrow(
                eq(AppOpsManager.OP_REQUEST_INSTALL_PACKAGES), eq(UID), eq(PACKAGE_NAME)))
                .thenReturn(AppOpsManager.MODE_ALLOWED);

        AppStateInstallAppsBridge.InstallAppsState state =
                mBridge.createInstallAppsStateFor(PACKAGE_NAME, UID);

        assertThat(state.isPotentialAppSource()).isTrue();
        assertThat(state.canInstallApps()).isTrue();
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void createInstallAppsStateFor_flagDisabled_isPotentialAppSource()
            throws RemoteException {
        when(mPackageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true);
        when(mIpm.getAppOpPermissionPackages(
                eq(Manifest.permission.REQUEST_INSTALL_PACKAGES), anyInt()))
                .thenReturn(new String[] {PACKAGE_NAME});
        when(mAppOpsManager.checkOpNoThrow(
                eq(AppOpsManager.OP_REQUEST_INSTALL_PACKAGES), eq(UID), eq(PACKAGE_NAME)))
                .thenReturn(AppOpsManager.MODE_DEFAULT);

        AppStateInstallAppsBridge.InstallAppsState state =
                mBridge.createInstallAppsStateFor(PACKAGE_NAME, UID);

        assertThat(state.isPotentialAppSource()).isTrue();
    }

    @Test
    public void constructor_nullContext_doesNotCrash() {
        AppStateInstallAppsBridge bridge = new AppStateInstallAppsBridge(
                null /* context */, null /* appState */, null /* callback */);

        assertThat(bridge).isNotNull();
    }

    @Test
    public void createInstallAppsStateFor_nullContext_doesNotCrashAndReturnsDefault() {
        AppStateInstallAppsBridge bridge = new AppStateInstallAppsBridge(
                null /* context */, null /* appState */, null /* callback */,
                mIpm, null /* appOpsManager */);

        AppStateInstallAppsBridge.InstallAppsState state =
                bridge.createInstallAppsStateFor(PACKAGE_NAME, UID);

        assertThat(state).isNotNull();
        assertThat(state.canInstallApps()).isFalse();
        assertThat(state.isPotentialAppSource()).isFalse();
    }

    @Test
    public void createInstallAppsStateFor_nullPackageName_returnsDefault() {
        AppStateInstallAppsBridge.InstallAppsState state =
                mBridge.createInstallAppsStateFor(null, UID);

        assertThat(state).isNotNull();
        assertThat(state.canInstallApps()).isFalse();
        assertThat(state.isPotentialAppSource()).isFalse();
    }
}
