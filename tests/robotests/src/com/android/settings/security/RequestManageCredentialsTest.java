/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.settings.security;

import static android.content.pm.PackageItemInfo.DEFAULT_MAX_LABEL_SIZE_PX;
import static android.text.TextUtils.SAFE_STRING_FLAG_FIRST_LINE;
import static android.text.TextUtils.SAFE_STRING_FLAG_TRIM;
import static com.google.common.truth.Truth.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.UserHandle;
import android.security.AppUriAuthenticationPolicy;
import android.security.Credentials;
import android.security.IKeyChainService;
import android.security.KeyChain;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.android.settings.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
public class RequestManageCredentialsTest {

    private static final AppUriAuthenticationPolicy AUTHENTICATION_POLICY =
            new AppUriAuthenticationPolicy.Builder()
                    .addAppAndUriMapping("com.android.test", Uri.parse("test.com"), "testAlias")
                    .build();

    private RequestManageCredentials mActivity;

    @Mock
    private DevicePolicyManager mDevicePolicyManager;

    @Mock
    private KeyChain.KeyChainConnection mKeyChainConnection;

    @Mock
    private IKeyChainService mKeyChainService;

    @Mock
    private PackageManager mPackageManager;

    @Mock
    private ApplicationInfo mApplicationInfo;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
    }

    @Test
    public void onCreate_intentActionNotManageCredentials_finishActivity()
            throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS + "_bad");
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, AUTHENTICATION_POLICY);
        setupActivityWithAction(intent);
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreate_noAuthenticationPolicy_finishActivity()
            throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        setupActivityWithAction(intent);
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreate_invalidAuthenticationPolicy_finishActivity()
            throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, "Invalid policy");

        setupActivityWithAction(intent);
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreate_runOnManagedProfile_finishActivity()
            throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, AUTHENTICATION_POLICY);

        setupActivityWithAction(intent);
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(new ComponentName("pkg", "cls"));
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreate_runOnManagedDevice_finishActivity()
            throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, AUTHENTICATION_POLICY);

        setupActivityWithAction(intent);
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(UserHandle.SYSTEM);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreate_authenticationPolicyProvided_startActivity() throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, AUTHENTICATION_POLICY);
        setupActivityWithAction(intent);

        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn("com.example.credapp");

        mActivity.onCreate(null);

        assertThat(mActivity).isNotNull();
        assertThat(mActivity.isFinishing()).isFalse();
        assertThat((RecyclerView) mActivity.findViewById(R.id.apps_list)).isNotNull();
        assertThat((LinearLayout) mActivity.findViewById(R.id.button_panel)).isNotNull();
        assertThat((Button) mActivity.findViewById(R.id.allow_button)).isNotNull();
        assertThat((Button) mActivity.findViewById(R.id.dont_allow_button)).isNotNull();
    }

    @Config(qualifiers = "land")
    @Test
    public void onCreate_inLandscape_loadsHeaderWithSafeLabel() throws Exception {
        final String packageName = "com.example.credapp";
        final CharSequence appLabel = "My Credential App";
        setupActivityForManageCredentials(packageName);

        when(mPackageManager.getApplicationInfo(packageName, 0)).thenReturn(mApplicationInfo);
        when(mApplicationInfo.loadSafeLabel(
                mPackageManager,
                DEFAULT_MAX_LABEL_SIZE_PX,
                SAFE_STRING_FLAG_TRIM | SAFE_STRING_FLAG_FIRST_LINE))
                .thenReturn(appLabel);

        mActivity.onCreate(null);

        // Verify that the title text is set correctly with the safe label.
        final TextView titleView = mActivity.findViewById(R.id.credential_management_app_title);
        final CharSequence expectedTitle = TextUtils.expandTemplate(
                mActivity.getText(R.string.request_manage_credentials_title),
                appLabel);
        assertThat(titleView.getText()).isEqualTo(expectedTitle);
    }

    @Config(qualifiers = "land")
    @Test
    public void onCreate_inLandscape_packageManagerNameNotFound_setsPackageNameInTitle()
            throws Exception {
        final String packageName = "com.example.credapp";
        setupActivityForManageCredentials(packageName);

        when(mPackageManager.getApplicationInfo(packageName, 0))
                .thenThrow(new PackageManager.NameNotFoundException());

        mActivity.onCreate(null);

        // Verify that the title text is set with the package name as a fallback.
        final TextView titleView = mActivity.findViewById(R.id.credential_management_app_title);
        final CharSequence expectedTitle = TextUtils.expandTemplate(
                mActivity.getText(R.string.request_manage_credentials_title),
                packageName);
        assertThat(titleView.getText()).isEqualTo(expectedTitle);
    }

    private void setupActivityForManageCredentials(String packageName) throws Exception {
        final Intent intent = new Intent(Credentials.ACTION_MANAGE_CREDENTIALS);
        intent.putExtra(KeyChain.EXTRA_AUTHENTICATION_POLICY, AUTHENTICATION_POLICY);
        setupActivityWithAction(intent);

        // Mock package manager
        doReturn(mPackageManager).when(mActivity).getPackageManager();

        // Mock other dependencies for onCreate to succeed.
        when(mDevicePolicyManager.getDeviceOwnerUser()).thenReturn(null);
        when(mDevicePolicyManager.getProfileOwner()).thenReturn(null);
        when(mActivity.getLaunchedFromPackage()).thenReturn(packageName);
    }

    private void setupActivityWithAction(Intent intent) throws Exception {
        mActivity = spy(Robolectric.buildActivity(RequestManageCredentials.class, intent).get());
        doReturn(mKeyChainConnection).when(mActivity).getKeyChainConnection(eq(mActivity), any());
        doReturn(mDevicePolicyManager).when(mActivity).getSystemService(DevicePolicyManager.class);
        when(mKeyChainConnection.getService()).thenReturn(mKeyChainService);
    }
}
