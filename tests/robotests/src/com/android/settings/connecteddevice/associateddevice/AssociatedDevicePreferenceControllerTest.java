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

package com.android.settings.connecteddevice.associateddevice;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;
import static com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.content.Context;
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
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class AssociatedDevicePreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String KEY = "test_key";
    private Context mContext;
    @Mock
    private CompanionDeviceManager mCompanionDeviceManager;
    private List<AssociationInfo> mAssociations;
    private AssociatedDevicePreferenceController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mAssociations = new ArrayList<>();
        when(mCompanionDeviceManager.getAllAssociations()).thenReturn(mAssociations);
        doReturn(mCompanionDeviceManager).when(mContext).getSystemService(
                CompanionDeviceManager.class);
        mController = new AssociatedDevicePreferenceController(mContext, KEY);
    }

    @Test
    @DisableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_flagDisabled_returnsUnsupported() {
        mAssociations.add(createAssociationInfo(1, /* isTrusted= */ true));
        assertThat(mController.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_flagEnabled_noAssociations_returnsConditionallyUnavailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_flagEnabled_hasUntrustedAssociation() {
        mAssociations.add(createAssociationInfo(1, /* isTrusted= */ false));
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_flagEnabled_hasTrustedAssociation_returnsAvailable() {
        mAssociations.add(createAssociationInfo(1, /* isTrusted= */ true));
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    private AssociationInfo createAssociationInfo(int id, boolean isTrusted) {
        AssociationInfo.Builder builder = new AssociationInfo.Builder(id, 0, "com.android.settings")
                .setDisplayName("Device");
        if (isTrusted) {
            builder.setTrusted(true);
            builder.setTrustTypes(new int[]{CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION});
        }
        return builder.build();
    }
}
