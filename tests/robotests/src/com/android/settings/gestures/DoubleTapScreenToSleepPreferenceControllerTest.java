/**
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
package com.android.settings.gestures;

import static com.android.systemui.Flags.FLAG_DOUBLE_TAP_TO_SLEEP;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import com.android.internal.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.testutils.shadow.SettingsShadowResources;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {SettingsShadowResources.class})
public class DoubleTapScreenToSleepPreferenceControllerTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mContext;

    private static final String KEY = Settings.Secure.DOUBLE_TAP_TO_SLEEP_LOCK_SCREEN;

    private DoubleTapScreenToSleepPreferenceController mController;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mController = new DoubleTapScreenToSleepPreferenceController(mContext, KEY);
        Settings.Secure.clearProviderForTest();
        SettingsShadowResources.reset();
    }

    @Test
    public void switchesAreIndependentAndOffByDefault() {
        var home = new DoubleTapScreenToSleepPreferenceController(mContext,
                Settings.Secure.DOUBLE_TAP_TO_SLEEP_HOME_SCREEN);
        var bar = new DoubleTapScreenToSleepPreferenceController(mContext,
                Settings.Secure.DOUBLE_TAP_TO_SLEEP_STATUS_BAR);
        assertThat(home.isChecked()).isFalse();
        assertThat(mController.isChecked()).isFalse();
        assertThat(bar.isChecked()).isFalse();
        for (int mask = 0; mask < 8; mask++) {
            boolean homeEnabled = (mask & 1) != 0;
            boolean lockEnabled = (mask & 2) != 0;
            boolean barEnabled = (mask & 4) != 0;
            home.setChecked(homeEnabled);
            mController.setChecked(lockEnabled);
            bar.setChecked(barEnabled);
            assertThat(home.isChecked()).isEqualTo(homeEnabled);
            assertThat(mController.isChecked()).isEqualTo(lockEnabled);
            assertThat(bar.isChecked()).isEqualTo(barEnabled);
        }
    }

    @Test
    @EnableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    public void explicitLockScreenChoiceOverridesCombinedSetting() {
        Settings.Secure.putInt(mContext.getContentResolver(), Settings.Secure.DOUBLE_TAP_TO_SLEEP,
                1);
        assertThat(mController.isChecked()).isTrue();
        mController.setChecked(false);
        assertThat(mController.isChecked()).isFalse();
        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.DOUBLE_TAP_TO_SLEEP, 0)).isEqualTo(1);
    }

    @Test
    public void isChecked_settingEnabled_returnsTrue() {
        Settings.Secure.putInt(mContext.getContentResolver(), KEY,
                1);

        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_settingDisabled_returnsFalse() {
        Settings.Secure.putInt(mContext.getContentResolver(), KEY,
                0);

        assertThat(mController.isChecked()).isFalse();

    }

    @Test
    public void setCheckedTrue_updatesSettingToTrue() {
        mController.setChecked(true);

        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                KEY, 0)).isEqualTo(1);
    }

    @Test
    public void setCheckedFalse_updatesSettingsToFalse() {
        mController.setChecked(false);

        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                KEY, 0)).isEqualTo(0);

    }

    @Test
    @EnableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    public void getAvailability_gestureSupported_flagEnabled_isAvailable() {
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(
                BasePreferenceController.AVAILABLE);
    }

    @Test
    @DisableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    public void getAvailability_gestureSupported_flagDisabled_onlySurfaceControlsAvailable() {
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, true);
        var legacySlice = new DoubleTapScreenToSleepPreferenceController(mContext,
                "gesture_double_tap_screen_to_sleep");

        assertThat(mController.getAvailabilityStatus()).isEqualTo(
                BasePreferenceController.AVAILABLE);
        assertThat(legacySlice.getAvailabilityStatus()).isEqualTo(
                BasePreferenceController.UNSUPPORTED_ON_DEVICE);
    }

    @Test
    @EnableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    public void getAvailability_gestureNotSupported_flagEnabled_isUnsupported() {
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(
                BasePreferenceController.UNSUPPORTED_ON_DEVICE);

    }

    @Test
    @DisableFlags(FLAG_DOUBLE_TAP_TO_SLEEP)
    public void getAvailability_gestureNotSupported_flagDisabled_isUnsupported() {
        SettingsShadowResources.overrideResource(R.bool.config_supportDoubleTapSleep, false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(
                BasePreferenceController.UNSUPPORTED_ON_DEVICE);
    }
}
