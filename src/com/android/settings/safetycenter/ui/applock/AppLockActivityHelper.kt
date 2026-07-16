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

package com.android.settings.safetycenter.ui.applock

import android.app.Activity
import android.app.ActivityManager
import com.android.settingslib.Utils.getColorAttrDefaultColor

/**
 * Helper class for managing operations for App Lock at the activity level, e.g. Recents screen
 * privacy.
 */
object AppLockActivityHelper {

    /**
     * A near-transparent non-zero status bar color (0x01000000).
     *
     * We use this to force overwrite the custom status bar color in TaskDescription. Since the
     * system's merging logic ignores 0 (transparent) values, passing 0 leaves the custom color
     * unchanged. A value of 0x01000000 (alpha=1) is virtually invisible but triggers the overwrite
     * logic.
     */
    const val NEAR_TRANSPARENT_STATUS_BAR_COLOR = 0x01000000

    /**
     * Configures the host activity's privacy settings for the Recents screen.
     *
     * Disables screenshot capture to secure sensitive information and customizes the background
     * color of the Recents task snapshot.
     *
     * **Note:**
     * * Make sure to restore the Recents screen settings by calling [restoreRecentsPrivacy] when
     *   leaving this activity/fragment, e.g. in [Activity.onStop].
     * * This modifies the Activity's TaskDescription. Since SettingsActivity is the primary host
     *   and overrides setTaskDescription, any mandatory configuration will be merged with our
     *   custom TaskDescription before actually being applied.
     *
     * @param activity The host activity to configure.
     */
    @JvmStatic
    fun setupRecentsPrivacy(activity: Activity) {
        activity.setRecentsScreenshotEnabled(false)

        val backgroundColor = getColorAttrDefaultColor(activity, android.R.attr.colorBackground)
        val taskDescription =
            ActivityManager.TaskDescription.Builder()
                .setBackgroundColor(backgroundColor)
                .setStatusBarColor(backgroundColor)
                .build()
        activity.setTaskDescription(taskDescription)
    }

    /**
     * Restores the host activity's Recents screen settings to their default values.
     *
     * Enables screenshot capture and resets the task description to prevent custom colors from
     * leaking into other pages of the host activity.
     *
     * **Note:**
     * * This restores the privacy settings set by [setupRecentsPrivacy].
     * * Ideally, screenshot capability would be restored to its original value, but the Activity
     *   API does not provide a getter to read the current state. We assume the default state is
     *   true (framework default), and that any other shared fragment requiring this capability to
     *   be disabled will manage it in its own lifecycle.
     * * We explicitly configure the TaskDescription builder with the original background and status
     *   bar colors to overwrite the custom privacy colors and restore the original theme colors.
     *
     * @param activity The host activity to restore.
     */
    @JvmStatic
    fun restoreRecentsPrivacy(activity: Activity) {
        activity.setRecentsScreenshotEnabled(true)

        val backgroundColor = getColorAttrDefaultColor(activity, android.R.attr.colorBackground)

        // Since TaskDescription's merging logic ignores 0 values, we must explicitly pass a
        // near-transparent non-zero color (NEAR_TRANSPARENT_STATUS_BAR_COLOR) to force overwrite
        // and reset the status bar to transparent.
        val taskDescription =
            ActivityManager.TaskDescription.Builder()
                .setBackgroundColor(backgroundColor)
                .setStatusBarColor(NEAR_TRANSPARENT_STATUS_BAR_COLOR)
                .build()
        activity.setTaskDescription(taskDescription)
    }
}
