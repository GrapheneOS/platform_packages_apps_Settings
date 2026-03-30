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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.INotificationManager;
import android.app.NotificationRule;
import android.content.Context;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@EnableFlags(Flags.FLAG_NM_CONTEXTUAL_DISPLAY_LAUNCH)
public class SystemHighlightPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREFERENCE_KEY = "preference_key";

    private Context mContext;
    SystemHighlightPreferenceController mController;
    @Mock
    INotificationManager mInm;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mController = new SystemHighlightPreferenceController(mContext, PREFERENCE_KEY);
        mController.mBackend.setNm(mInm);
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of(KEY_NOTIFICATION_RULES));
    }

    @Test
    public void isAvailable_flagEnabled_nasSupports_keyEnabled() throws Exception {
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_flagEnabled_nasDoesNotSupport_keyEnabled() throws Exception {
        when(mInm.getUnsupportedAdjustmentTypes()).thenReturn(List.of(KEY_NOTIFICATION_RULES));
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void isAvailable_flagEnabled_nasSupports_keyDisabled() throws Exception {
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of());
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void isChecked_ruleEnabled() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT)).build());
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_ruleDisabled() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(false)
                        .build());
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void setChecked() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(false)
                        .build());
        mController.setChecked(true);

        ArgumentCaptor<NotificationRule> captor = ArgumentCaptor.forClass(NotificationRule.class);
        verify(mInm).updateNotificationRule(anyInt(), captor.capture());

        assertThat(captor.getValue().isEnabled()).isTrue();

    }
}
