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

import static android.service.notification.Adjustment.KEY_NOTIFICATION_RULES;
import static android.service.notification.Adjustment.KEY_TYPE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.INotificationManager;
import android.content.ComponentName;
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

import java.util.List;

@EnableFlags(Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
@RunWith(RobolectricTestRunner.class)
public class OrganizerLinkPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREFERENCE_KEY = "preference_key";

    private OrganizerLinkPreferenceController mController;
    @Mock
    INotificationManager mInm;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);
        mController = new OrganizerLinkPreferenceController(RuntimeEnvironment.application,
                PREFERENCE_KEY);
        mController.mBackend.setNm(mInm);
        when(mInm.getAllowedNotificationAssistant()).thenReturn(new ComponentName("a", "b"));
    }

    @Test
    public void isAvailable_flagEnabled_shouldReturnTrue() {
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_noNas_shouldReturnFalse() throws Exception {
        when(mInm.getAllowedNotificationAssistant()).thenReturn(null);
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void isAvailable_nasDoesNotSupportType_shouldReturnTrue() throws Exception {
        when(mInm.getUnsupportedAdjustmentTypes()).thenReturn(
                List.of(KEY_TYPE));
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_nasDoesNotSupportRules_shouldReturnTrue() throws Exception {
        when(mInm.getUnsupportedAdjustmentTypes()).thenReturn(
                List.of(KEY_NOTIFICATION_RULES));
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_nasDoesNotSupport_shouldReturnFalse() throws Exception {
        when(mInm.getUnsupportedAdjustmentTypes()).thenReturn(
                List.of(KEY_TYPE, KEY_NOTIFICATION_RULES));
        assertThat(mController.isAvailable()).isFalse();
    }
}
