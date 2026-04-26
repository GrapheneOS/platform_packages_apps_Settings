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

package com.android.settings.accessibility

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType.HARDWARE

/** Utilities for accessibility services. */
object AccessibilityServiceUtils {
    /**
     * Writes the default accessibility service shortcut target to secure settings if it's not set.
     *
     * @param context The context.
     * @param name The component name of the accessibility service.
     */
    @JvmStatic
    fun writeConfigDefaultAccessibilityServiceShortcutTargetIfNeeded(
        context: Context,
        name: ComponentName,
    ) {
        // It might be shortened form (with a leading '.'). Need to unflatten back to ComponentName
        // first, or it will encounter errors when getting service from
        // `ACCESSIBILITY_SHORTCUT_TARGET_SERVICE`.
        val defaultService =
            ComponentName.unflattenFromString(
                context.getString(com.android.internal.R.string.config_defaultAccessibilityService)
            )

        if (defaultService == null || name != defaultService) {
            return
        }

        val targetKey = Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_SERVICE
        val targetString = Settings.Secure.getString(context.contentResolver, targetKey)

        // By intentional, we only need to write the config string when the Settings key has never
        // been set (== null). Empty string also means someone already wrote it before, so we need
        // to respect the value.
        if (targetString == null) {
            context.getSystemService(AccessibilityManager::class.java)?.apply {
                enableShortcutsForTargets(
                    /* enable= */ true,
                    HARDWARE,
                    setOf(defaultService.flattenToString()),
                    context.userId,
                )
            }
        }
    }
}
