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

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.truth.Truth.assertThat;

import android.app.Flags;
import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class StatusBarSettingsPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mContext;
    private StatusBarSettingsPreferenceController mController;
    private static final String KEY = "status_bar_settings";

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mController = new StatusBarSettingsPreferenceController(mContext, KEY);
    }

    @Test
    @EnableFlags({Flags.FLAG_STATUS_BAR_SETTINGS, Flags.FLAG_STATUS_BAR_AGENT_ICON})
    public void getAvailabilityStatus_bothFlagsOn_available() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    @DisableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    public void getAvailabilityStatus_settingsFlagOnAgentFlagOff_available() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    public void getAvailabilityStatus_settingsFlagOffAgentFlagOn_available() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @DisableFlags({Flags.FLAG_STATUS_BAR_SETTINGS, Flags.FLAG_STATUS_BAR_AGENT_ICON})
    public void getAvailabilityStatus_bothFlagsOff_conditionallyUnavailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }
}
