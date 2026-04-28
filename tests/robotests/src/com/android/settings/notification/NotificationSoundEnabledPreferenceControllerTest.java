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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.res.Resources;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.SettingsPreferenceFragment;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.systemui.shared.Flags;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class NotificationSoundEnabledPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private SettingsPreferenceFragment mFragment;
    @Mock
    private Lifecycle mLifecycle;

    private Context mContext;
    private NotificationSoundEnabledPreferenceController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = ApplicationProvider.getApplicationContext();
        mController = new NotificationSoundEnabledPreferenceController(
                mContext, mFragment, mLifecycle);
    }

    @Test
    @EnableFlags(Flags.FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    public void isAvailable_flagEnabled_configEnabled_shouldReturnTrue() {
        Context mockContext = mock(Context.class);
        Resources mockResources = mock(Resources.class);
        when(mockContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(
                com.android.internal.R.bool.config_showNotificationSoundPreference))
                .thenReturn(true);

        NotificationSoundEnabledPreferenceController controller =
                new NotificationSoundEnabledPreferenceController(
                        mockContext, mFragment, mLifecycle);

        assertThat(controller.isAvailable()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    public void isAvailable_flagEnabled_configDisabled_shouldReturnFalse() {
        Context mockContext = mock(Context.class);
        Resources mockResources = mock(Resources.class);
        when(mockContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(
                com.android.internal.R.bool.config_showNotificationSoundPreference))
                .thenReturn(false);

        NotificationSoundEnabledPreferenceController controller =
                new NotificationSoundEnabledPreferenceController(
                        mockContext, mFragment, mLifecycle);

        assertThat(controller.isAvailable()).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    public void isAvailable_flagDisabled_shouldReturnFalse() {
        assertThat(mController.isAvailable()).isFalse();
    }
}
