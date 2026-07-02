/*
 * Copyright (C) 2019 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.settings.wallpaper;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.when;

import android.app.ThemeManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Resources;
import android.content.theming.ThemeSettings;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import com.android.settings.testutils.shadow.ShadowSecureSettings;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
public class StyleSuggestionActivityTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private Context mContext;
    @Mock
    private Resources mResources;
    @Mock
    private ContentResolver mContentResolver;
    @Mock
    private ThemeManager mThemeManager;
    @Mock
    private ThemeSettings mThemeSettings;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        when(mContext.getResources()).thenReturn(mResources);
        when(mContext.getContentResolver()).thenReturn(mContentResolver);
        when(mContext.getSystemService(ThemeManager.class)).thenReturn(mThemeManager);
    }

    @Test
    public void wallpaperServiceEnabled_no_shouldReturnTrue() {
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(false);
        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isTrue();
    }

    @Test
    public void isSuggestionComplete_flagEnabled_themeManagerNull_shouldReturnTrue() {
        mSetFlagsRule.enableFlags(android.content.res.Flags.FLAG_MIGRATE_TO_THEME_SERVICE);
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(true);
        when(mContext.getSystemService(ThemeManager.class)).thenReturn(null);

        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isTrue();
    }

    @Test
    public void isSuggestionComplete_flagEnabled_themeSettingsNull_shouldReturnFalse() {
        mSetFlagsRule.enableFlags(android.content.res.Flags.FLAG_MIGRATE_TO_THEME_SERVICE);
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(true);
        when(mThemeManager.getThemeSettings()).thenReturn(null);

        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isFalse();
    }

    @Test
    public void isSuggestionComplete_flagEnabled_themeSettingsNonNull_shouldReturnTrue() {
        mSetFlagsRule.enableFlags(android.content.res.Flags.FLAG_MIGRATE_TO_THEME_SERVICE);
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(true);
        when(mThemeManager.getThemeSettings()).thenReturn(mThemeSettings);

        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isTrue();
    }

    @Test
    @Config(shadows = ShadowSecureSettings.class)
    public void isSuggestionComplete_flagDisabled_hasStyleSet_shouldReturnTrue() {
        mSetFlagsRule.disableFlags(android.content.res.Flags.FLAG_MIGRATE_TO_THEME_SERVICE);
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(true);

        Settings.Secure.putString(mContentResolver,
                Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, "test");
        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isTrue();
    }

    @Test
    @Config(shadows = ShadowSecureSettings.class)
    public void isSuggestionComplete_flagDisabled_noStyleSet_shouldReturnFalse() {
        mSetFlagsRule.disableFlags(android.content.res.Flags.FLAG_MIGRATE_TO_THEME_SERVICE);
        when(mResources.getBoolean(com.android.internal.R.bool.config_enableWallpaperService))
                .thenReturn(true);

        Settings.Secure.putString(mContentResolver,
                Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, null);
        assertThat(StyleSuggestionActivity.isSuggestionComplete(mContext)).isFalse();
    }
}
