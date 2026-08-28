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
import static com.android.settings.core.BasePreferenceController.DISABLED_FOR_USER;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.preference.SwitchPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class AssociatedDeviceScreenAutomationControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    private static final String KEY = "test_key";
    private Context mContext;
    @Mock
    private CompanionDeviceManager mCompanionDeviceManager;
    private AssociatedDeviceScreenAutomationController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        doReturn(mCompanionDeviceManager).when(mContext).getSystemService(
                CompanionDeviceManager.class);
        mController = new AssociatedDeviceScreenAutomationController(mContext, KEY);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_nullAssociation_returnsConditionallyUnavailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @DisableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_flagDisabled_returnsDisabledForUser() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_FOR_USER);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_nonNullAssociation_hasRequestedTrustType_returnsAvailable() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[0], new int[]{
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION
        });
        mController.init(associationInfo);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    public void getAvailabilityStatus_nonNullAssociation_noRequestedTrustType_returnsUnavailable() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[0], new int[]{
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        });
        mController.init(associationInfo);
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void isChecked_nullAssociation_returnsFalse() {
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void isChecked_noScreenAutomationTrustType_returnsFalse() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[]{
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        });
        mController.init(associationInfo);
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void isChecked_hasScreenAutomationTrustType_returnsTrue() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[]{
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION
        });
        mController.init(associationInfo);
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void setChecked_nullAssociation_returnsFalse() {
        assertThat(mController.setChecked(true)).isFalse();
        verify(mCompanionDeviceManager, never()).updateAssociation(any());
    }

    @Test
    public void setChecked_true_addsTrustTypeAndUpdates() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[]{
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        });
        mController.init(associationInfo);

        assertThat(mController.setChecked(true)).isTrue();

        ArgumentCaptor<AssociationInfo> captor = ArgumentCaptor.forClass(AssociationInfo.class);
        verify(mCompanionDeviceManager).updateAssociation(captor.capture());
        AssociationInfo updatedAssociation = captor.getValue();
        assertThat(updatedAssociation.getTrustTypes()).asList().containsExactly(
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE,
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION
        );
    }

    @Test
    public void setChecked_false_removesTrustTypeAndUpdates() {
        AssociationInfo associationInfo = createAssociationInfo(1, new int[]{
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE,
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION
        });
        mController.init(associationInfo);

        assertThat(mController.setChecked(false)).isTrue();

        ArgumentCaptor<AssociationInfo> captor = ArgumentCaptor.forClass(AssociationInfo.class);
        verify(mCompanionDeviceManager).updateAssociation(captor.capture());
        AssociationInfo updatedAssociation = captor.getValue();
        assertThat(updatedAssociation.getTrustTypes()).asList().containsExactly(
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        );
    }

    @Test
    public void getSummary_returnsFormattedSummary() {
        Settings.Global.putString(
                mContext.getContentResolver(), Settings.Global.DEVICE_NAME, "My Phone");
        AssociationInfo associationInfo = new AssociationInfo.Builder(
                1, 0, "com.android.settings")
                .setDisplayName("My Watch")
                .build();
        mController.init(associationInfo);

        assertThat(mController.getSummary().toString()).isEqualTo(
                "Allow AI assistants on your My Watch to complete tasks on your locked My Phone");
    }

    @Test
    public void updateState_updatesSummary() {
        Settings.Global.putString(
                mContext.getContentResolver(), Settings.Global.DEVICE_NAME, "My Phone");
        AssociationInfo associationInfo = new AssociationInfo.Builder(1, 0,
                "com.android.settings")
                .setDisplayName("My Watch")
                .build();
        mController.init(associationInfo);
        SwitchPreference preference = new SwitchPreference(mContext);

        mController.updateState(preference);

        assertThat(preference.getSummary().toString()).isEqualTo(
                "Allow AI assistants on your My"
                        + " Watch to complete tasks on your locked My Phone");
    }

    private AssociationInfo createAssociationInfo(int id, int[] trustTypes) {
        return createAssociationInfo(id, trustTypes, new int[]{
                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        });
    }

    private AssociationInfo createAssociationInfo(
        int id,int[] trustTypes, int[] requestedTrustTypes) {
        return new AssociationInfo.Builder(id, 0, "com.android.settings")
                .setDisplayName("Device")
                .setTrustTypes(trustTypes)
                .setRequestedTrustTypes(requestedTrustTypes)
                .build();
    }
}
