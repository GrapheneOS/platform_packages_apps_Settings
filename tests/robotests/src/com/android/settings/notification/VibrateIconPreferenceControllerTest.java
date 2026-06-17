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

package com.android.settings.notification;

import static com.google.common.truth.Truth.assertThat;

import static org.robolectric.Shadows.shadowOf;

import android.app.Flags;
import android.content.Context;
import android.os.Vibrator;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowVibrator;

@RunWith(RobolectricTestRunner.class)
public class VibrateIconPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mContext;
    private VibrateIconPreferenceController mController;
    private ShadowVibrator mShadowVibrator;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        Vibrator vibrator = mContext.getSystemService(Vibrator.class);
        mShadowVibrator = shadowOf(vibrator);
        mShadowVibrator.setHasVibrator(true);

        mController = new VibrateIconPreferenceController(mContext, null, null);
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void isAvailable_flagOff_true() {
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void isAvailable_flagOn_true() {
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void isAvailable_noVibrator_false() {
        mShadowVibrator.setHasVibrator(false);
        VibrateIconPreferenceController controller =
                new VibrateIconPreferenceController(mContext, null, null);
        assertThat(controller.isAvailable()).isFalse();
    }
}
