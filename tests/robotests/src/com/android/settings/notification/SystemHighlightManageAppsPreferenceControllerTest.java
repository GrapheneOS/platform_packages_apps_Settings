/*
 * Copyright (C) 2025 The Android Open Source Project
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
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.INotificationManager;
import android.app.NotificationRule;
import android.content.Context;
import android.os.RemoteException;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.preference.Preference;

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
public class SystemHighlightManageAppsPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREFERENCE_KEY = "preference_key";

    private Context mContext;
    SystemHighlightManageAppsPreferenceController mController;
    @Mock
    INotificationManager mInm;

    @Before
    public void setUp() throws RemoteException {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mController = new SystemHighlightManageAppsPreferenceController(mContext, PREFERENCE_KEY);
        mController.mBackend.setNm(mInm);
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of(KEY_NOTIFICATION_RULES));
    }

    @Test
    public void isAvailable_flagEnabled_NasSupports_keyEnabled_ruleEnabled()
            throws RemoteException {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(true)
                        .build());
        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_flagEnabled_NasDoesNotSupport_keyEnabled_ruleEnabled()
            throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(true)
                        .build());
        when(mInm.getUnsupportedAdjustmentTypes()).thenReturn(List.of(KEY_NOTIFICATION_RULES));
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void isAvailable_flagEnabled_NasSupports_keyDisabled_ruleEnabled() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(true)
                        .build());
        when(mInm.getAllowedAssistantAdjustmentsForUser(mContext.getUserId()))
                .thenReturn(List.of());
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void isAvailable_flagEnabled_NasSupports_keyEnabled_ruleDisabled() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(false)
                        .build());
        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void updateState_noExemptPackages() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .setEnabled(true)
                        .build());

        Preference pref = new Preference(mContext);
        pref.setKey(PREFERENCE_KEY);
        mController.updateState(pref);

        assertThat(pref.getSummary().toString()).isNotEmpty();
    }

    @Test
    public void updateState_exemptPackages() throws Exception {
        when(mInm.getNotificationRule(anyInt(), anyInt())).thenReturn(
                new NotificationRule.Builder(101, new NotificationRule.Action(
                        NotificationRule.Action.PRIMARY_ACTION_HIGHLIGHT))
                        .addFilter(new NotificationRule.Filter.Builder().
                                addExcludedPackageUid(123)
                                .build())
                        .setEnabled(true)
                        .build());

        Preference pref = new Preference(mContext);
        pref.setKey(PREFERENCE_KEY);
        mController.updateState(pref);

        assertThat(pref.getSummary().toString()).isEmpty();
    }
}
