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

import android.app.ThemeManager;
import android.content.Context;
import android.content.res.Flags;
import android.content.theming.ThemeSettings;
import android.provider.Settings;
import android.text.TextUtils;

import com.android.internal.annotations.VisibleForTesting;

public class StyleSuggestionActivity extends StyleSuggestionActivityBase {

    @VisibleForTesting
    public static boolean isSuggestionComplete(Context context) {
        if (!isWallpaperServiceEnabled(context)) {
            return true;
        }

        if (Flags.migrateToThemeService()) {
            ThemeManager themeManager = context.getSystemService(ThemeManager.class);
            if (themeManager != null) {
                ThemeSettings settings = themeManager.getThemeSettings();
                if (settings == null) {
                    // Null means no theme settings have been set yet
                    return false;
                }
                return true;
            }
            return true;
        } else {
            final String currentTheme = Settings.Secure.getStringForUser(
                    context.getContentResolver(),
                    Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES,
                    context.getUserId());
            if (TextUtils.isEmpty(currentTheme)) {
                // Empty value means the user has not visited the styles tab yet
                return false;
            }
            return true;
        }
    }
}
