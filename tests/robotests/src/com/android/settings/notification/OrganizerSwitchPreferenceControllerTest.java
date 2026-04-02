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
import static android.service.notification.Adjustment.KEY_SUMMARIZATION;
import static android.service.notification.Adjustment.KEY_TYPE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.INotificationManager;
import android.content.Context;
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

@RunWith(RobolectricTestRunner.class)
@EnableFlags(Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
public class OrganizerSwitchPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREFERENCE_KEY = "preference_key";

    private Context mContext;
    OrganizerSwitchPreferenceController mController;
    @Mock
    INotificationManager mInm;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mController = new OrganizerSwitchPreferenceController(mContext, PREFERENCE_KEY);
        mController.mBackend.setNm(mInm);
    }

    @Test
    public void isAvailable_flagEnabled_shouldReturnTrue() {
        assertThat(mController.isAvailable()).isTrue();
    }


    @Test
    public void isChecked_onlyBundles() throws Exception {
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of(KEY_TYPE));
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_onlySystemHighlightRule() throws Exception {
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of(KEY_NOTIFICATION_RULES));
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_none() throws Exception {
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of(KEY_SUMMARIZATION));
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void setChecked() throws Exception {
        mController.setChecked(true);

        verify(mInm).allowAssistantAdjustment(mContext.getUserId(), KEY_TYPE);
        verify(mInm).allowAssistantAdjustment(mContext.getUserId(), KEY_NOTIFICATION_RULES);
    }
}
