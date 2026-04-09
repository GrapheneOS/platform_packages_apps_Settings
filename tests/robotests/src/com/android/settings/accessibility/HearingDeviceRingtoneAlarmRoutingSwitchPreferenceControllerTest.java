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

package com.android.settings.accessibility;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.android.settingslib.bluetooth.HearingAidAudioRoutingConstants;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Tests for {@link HearingDeviceRingtoneAlarmRoutingSwitchPreferenceController}. */
@RunWith(RobolectricTestRunner.class)
public class HearingDeviceRingtoneAlarmRoutingSwitchPreferenceControllerTest {

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private HearingDeviceRingtoneAlarmRoutingSwitchPreferenceController mController;

    @Before
    public void setUp() {
        mController = new HearingDeviceRingtoneAlarmRoutingSwitchPreferenceController(mContext,
                "test_key");
    }

    @Test
    public void getAudioAttributeUsages_shouldReturnRingtoneRoutingAttributes() {
        assertThat(mController.getAudioAttributeUsages()).isEqualTo(
                HearingAidAudioRoutingConstants.RINGTONE_ROUTING_ATTRIBUTES);
    }

    @Test
    public void setRoutingValue_getTheSameRoutingValue() {
        mController.setRoutingValue(mContext,
                HearingAidAudioRoutingConstants.RoutingValue.HEARING_DEVICE);

        assertThat(mController.getRoutingValue(mContext)).isEqualTo(
                HearingAidAudioRoutingConstants.RoutingValue.HEARING_DEVICE);
    }
}
