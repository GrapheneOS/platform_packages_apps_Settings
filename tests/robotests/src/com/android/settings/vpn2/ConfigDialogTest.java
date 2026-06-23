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

package com.android.settings.vpn2;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.net.platform.flags.Flags;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;
import android.widget.Spinner;
import android.widget.TextView;

import com.android.internal.net.VpnProfile;
import com.android.settings.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Unit tests for {@link ConfigDialog}. */
@RunWith(RobolectricTestRunner.class)
public class ConfigDialogTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String TEST_KEY = "test_key";
    private static final String TEST_EAP_IDENTITY = "test_eap_id";

    private Context mContext;
    private ConfigDialog mDialog;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mContext.setTheme(androidx.appcompat.R.style.Theme_AppCompat);
    }

    @After
    public void tearDown() {
        if (mDialog != null) {
            mDialog.dismiss();
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagEnabled_editing_userPassType_isVisible() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.VISIBLE);
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagEnabled_editing_pskType_isGone() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_PSK;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagEnabled_editing_rsaType_isGone() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_RSA;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagEnabled_notEditing_userPassType_isGone() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, false /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagDisabled_editing_userPassType_isGone() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.GONE);
        assertThat(mDialog.getProfile().eapIdentity).isEqualTo("");
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityVisibility_flagEnabled_editing_dynamicTypeSwitching() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final View eapIdentityLayout = mDialog.findViewById(R.id.eap_identity_layout);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.VISIBLE);

        // Switch to PSK (position 1)
        final Spinner typeSpinner = (Spinner) mDialog.findViewById(R.id.type);
        typeSpinner.setSelection(1);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.GONE);
        assertThat(mDialog.getProfile().eapIdentity).isEqualTo("");

        // Switch back to USER_PASS (position 0)
        typeSpinner.setSelection(0);
        assertThat(eapIdentityLayout.getVisibility()).isEqualTo(View.VISIBLE);
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityPersistence_flagEnabled_userPassType_savesEapIdentity() {
        final VpnProfile profile = new VpnProfile(TEST_KEY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final TextView eapIdentityView = (TextView) mDialog.findViewById(R.id.eap_identity);
        eapIdentityView.setText(TEST_EAP_IDENTITY);

        final VpnProfile savedProfile = mDialog.getProfile();
        assertThat(savedProfile.eapIdentity).isEqualTo(TEST_EAP_IDENTITY);
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_VPN_EAP_IDENTITY)
    public void testEapIdentityRestoration_flagEnabled_userPassType_displaysEapIdentity() {
        final VpnProfile profile = new VpnProfile(TEST_KEY, false, false, false, null, false, false,
                TEST_EAP_IDENTITY);
        profile.type = VpnProfile.TYPE_IKEV2_IPSEC_USER_PASS;

        mDialog = new ConfigDialog(mContext, null, profile, true /* editing */, true /* exists */);
        mDialog.create();

        final TextView eapIdentityView = (TextView) mDialog.findViewById(R.id.eap_identity);
        assertThat(eapIdentityView.getText().toString()).isEqualTo(TEST_EAP_IDENTITY);
    }
}
