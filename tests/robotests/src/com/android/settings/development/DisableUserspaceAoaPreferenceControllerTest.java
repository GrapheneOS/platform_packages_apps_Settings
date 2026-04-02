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

package com.android.settings.development;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import android.content.Context;
import android.hardware.usb.flags.Flags;
import android.os.SystemProperties;
import android.platform.test.annotations.RequiresFlagsDisabled;
import android.platform.test.annotations.RequiresFlagsEnabled;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;

import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        org.robolectric.shadows.ShadowSystemProperties.class,
        com.android.settings.testutils.shadow.ShadowFragment.class,
})
public class DisableUserspaceAoaPreferenceControllerTest {

    private static final String PROPERTY_FORCE_DISABLE_USERSPACE_AOA =
            "persist.sys.usb.force_disable_userspace_aoa";

    @Rule
    public final CheckFlagsRule mCheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Mock
    private DevelopmentSettingsDashboardFragment mFragment;
    @Mock
    private FragmentManager mFragmentManager;
    @Mock
    private FragmentTransaction mTransaction;

    private Context mContext;
    private DisableUserspaceAoaPreferenceController mController;
    private AutoCloseable mCloseable;

    @Before
    public void setup() {
        mCloseable = MockitoAnnotations.openMocks(this);
        mContext = ApplicationProvider.getApplicationContext();
        FragmentActivity activity = spy(Robolectric.buildActivity(
                FragmentActivity.class).create().get());
        doReturn(mTransaction).when(mFragmentManager).beginTransaction();
        doReturn(mFragmentManager).when(activity).getSupportFragmentManager();
        doReturn(activity).when(mFragment).requireActivity();

        mController = new DisableUserspaceAoaPreferenceController(mContext, mFragment);
    }

    @After
    public void tearDown() throws Exception {
        if (mCloseable != null) {
            mCloseable.close();
        }
        SystemProperties.set(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, "");
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_ENABLE_AOA_USERSPACE_IMPLEMENTATION)
    public void getAvailabilityStatus_flagEnabled_shouldReturnAvailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @RequiresFlagsDisabled(Flags.FLAG_ENABLE_AOA_USERSPACE_IMPLEMENTATION)
    public void getAvailabilityStatus_flagDisabled_shouldReturnUnsupported() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }

    @Test
    public void isChecked_propertyTrue_shouldReturnTrue() {
        SystemProperties.set(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, "true");

        assertTrue(mController.isChecked());
    }

    @Test
    public void isChecked_propertyFalse_shouldReturnFalse() {
        SystemProperties.set(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, "false");

        assertFalse(mController.isChecked());
    }

    @Test
    public void isChecked_propertyEmpty_shouldReturnFalse() {
        SystemProperties.set(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, "");

        assertFalse(mController.isChecked());
    }

    @Test
    public void setChecked_true_shouldSetPropertyAndShowDialog() {
        assertTrue(mController.setChecked(true));
        assertTrue(SystemProperties.getBoolean(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, false));
        verify(mTransaction).add(any(RebootConfirmationDialogFragment.class), any());
        verify(mTransaction).commit();
    }

    @Test
    public void setChecked_false_shouldSetPropertyAndShowDialog() {
        assertTrue(mController.setChecked(false));
        assertFalse(SystemProperties.getBoolean(PROPERTY_FORCE_DISABLE_USERSPACE_AOA, true));
        verify(mTransaction).add(any(RebootConfirmationDialogFragment.class), any());
        verify(mTransaction).commit();
    }

    @Test
    public void getSliceHighlightMenuRes_shouldReturnMenuKeySystem() {
        assertThat(mController.getSliceHighlightMenuRes()).isEqualTo(R.string.menu_key_system);
    }
}
