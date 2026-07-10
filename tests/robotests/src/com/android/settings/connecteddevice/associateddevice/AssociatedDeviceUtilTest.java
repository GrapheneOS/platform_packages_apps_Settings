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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.companion.AssociationRequest;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.R;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
@EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
public class AssociatedDeviceUtilTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Mock
    private PackageManager mPackageManager;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
    }

    @Test
    public void getIcon_nullProfile_returnsOtherDeviceIcon() {
        assertThat(AssociatedDeviceUtil.getIcon(null))
                .isEqualTo(R.drawable.ic_devices_other);
    }

    @Test
    public void getIcon_watchProfile_returnsWatchIcon() {
        assertThat(AssociatedDeviceUtil.getIcon(AssociationRequest.DEVICE_PROFILE_WATCH))
                .isEqualTo(R.drawable.ic_watch);
    }

    @Test
    public void getIcon_glassesProfile_returnsGlassesIcon() {
        assertThat(AssociatedDeviceUtil.getIcon(AssociationRequest.DEVICE_PROFILE_GLASSES))
                .isEqualTo(R.drawable.ic_glasses);
    }

    @Test
    public void getIcon_fitnessTrackerProfile_returnsFitnessTrackerIcon() {
        assertThat(AssociatedDeviceUtil.getIcon(
                AssociationRequest.DEVICE_PROFILE_FITNESS_TRACKER))
                .isEqualTo(R.drawable.ic_fitness_tracker);
    }

    @Test
    public void getIcon_medicalProfile_returnsMedicalIcon() {
        assertThat(AssociatedDeviceUtil.getIcon(AssociationRequest.DEVICE_PROFILE_MEDICAL))
                .isEqualTo(R.drawable.ic_medical);
    }

    @Test
    public void getIcon_unknownProfile_returnsOtherDeviceIcon() {
        assertThat(AssociatedDeviceUtil.getIcon("unknown_profile"))
                .isEqualTo(R.drawable.ic_devices_other);
    }

    @Test
    public void getAppLabel_packageFound_returnsLabel() throws Exception {
        String packageName = "com.test.app";
        String label = "Test App";
        ApplicationInfo appInfo = mock(ApplicationInfo.class);
        when(appInfo.loadSafeLabel(any(), anyFloat(), anyInt())).thenReturn(label);
        when(mPackageManager.getApplicationInfo(eq(packageName), anyInt())).thenReturn(appInfo);

        assertThat(AssociatedDeviceUtil.getAppLabel(mPackageManager, packageName).toString())
                .isEqualTo(label);
    }

    @Test
    public void getAppLabel_packageNotFound_returnsEmptyString() throws Exception {
        String packageName = "com.test.app";
        when(mPackageManager.getApplicationInfo(eq(packageName), anyInt()))
                .thenThrow(new PackageManager.NameNotFoundException());

        assertThat(AssociatedDeviceUtil.getAppLabel(mPackageManager, packageName).toString())
                .isEqualTo("");
    }

    @Test
    public void addTrustType_nullCurrent_returnsArrayWithNewType() {
        int[] result = AssociatedDeviceUtil.addTrustType(null, 1);
        assertThat(result).isEqualTo(new int[]{1});
    }

    @Test
    public void addTrustType_typeAlreadyPresent_returnsSameArray() {
        int[] current = new int[]{1, 2};
        int[] result = AssociatedDeviceUtil.addTrustType(current, 1);
        assertThat(result).isSameInstanceAs(current);
    }

    @Test
    public void addTrustType_typeNotPresent_returnsNewArrayWithAddedType() {
        int[] current = new int[]{1, 2};
        int[] result = AssociatedDeviceUtil.addTrustType(current, 3);
        assertThat(result).isEqualTo(new int[]{1, 2, 3});
    }

    @Test
    public void removeTrustType_nullCurrent_returnsEmptyArray() {
        int[] result = AssociatedDeviceUtil.removeTrustType(null, 1);
        assertThat(result).isEmpty();
    }

    @Test
    public void removeTrustType_typeNotPresent_returnsSameArray() {
        int[] current = new int[]{1, 2};
        int[] result = AssociatedDeviceUtil.removeTrustType(current, 3);
        assertThat(result).isSameInstanceAs(current);
    }

    @Test
    public void removeTrustType_typePresent_returnsArrayWithoutType() {
        int[] current = new int[]{1, 2, 3};
        int[] result = AssociatedDeviceUtil.removeTrustType(current, 2);
        assertThat(result).isEqualTo(new int[]{1, 3});
    }

    @Test
    public void removeTrustType_multipleSameTypesPresent_removesAll() {
        int[] current = new int[]{1, 2, 2, 3};
        int[] result = AssociatedDeviceUtil.removeTrustType(current, 2);
        assertThat(result).isEqualTo(new int[]{1, 3});
    }
}
