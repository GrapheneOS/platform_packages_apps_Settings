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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.settings.SettingsEnums
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import com.android.internal.accessibility.AccessibilityShortcutController
import com.android.internal.accessibility.common.ShortcutConstants
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.accessibility.extensions.isDesktop
import com.android.settings.overlay.FeatureFactory
import com.google.common.annotations.VisibleForTesting

/** Handling smooth migration to the new color correction appearance */
class ColorCorrectionMigrationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        when (action) {
            ACTION_OPEN_SETTINGS -> {
                // Close notification drawer before opening the CC setting.
                context.sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))

                val settingsIntent = createColorCorrectionSettingsIntent(context)
                settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settingsIntent)

                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
            ACTION_NOTIFICATION_DISMISSED -> {
                FeatureFactory.featureFactory.metricsFeatureProvider.action(
                    context,
                    SettingsEnums.ACTION_COLOR_CORRECTION_MIGRATION_NOTIFICATION_DISMISSED,
                    context.packageName,
                )
            }
            ACTION_DEBUG -> {
                Log.i(TAG, "debug migration notification")
                showNotification(context)
            }
            ACTION_RESTORED -> {
                if (
                    context.colorCorrectionPromptStatus ==
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
                ) {
                    Log.i(
                        TAG,
                        "restored broadcast received but prompt status is already SHOWN; skipping.",
                    )
                    return
                }

                if (context.isDesktop()) {
                    Log.i(
                        TAG,
                        "restored on PC / desktop device; skipping CC migration" +
                            " for userId: ${context.userId}",
                    )
                    context.colorCorrectionPromptStatus =
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY
                    return
                }

                Log.i(
                    TAG,
                    "restored from backup; showing notification for userId: ${context.userId}",
                )
                context.colorCorrectionPromptStatus =
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
                showNotification(context)
            }
            Intent.ACTION_PRE_BOOT_COMPLETED -> {
                if (
                    context.colorCorrectionPromptStatus !=
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
                ) {
                    Log.i(
                        TAG,
                        "prompt status is already decided (SHOWN or UNNECESSARY);" +
                            " skipping CC migration for userId: ${context.userId}",
                    )
                    return
                }

                if (context.isDesktop()) {
                    Log.i(
                        TAG,
                        "PC / desktop device; skipping CC migration" +
                            " for userId: ${context.userId}",
                    )
                    context.colorCorrectionPromptStatus =
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY
                    return
                }

                val shortcutTypes =
                    AccessibilityUtil.getUserShortcutTypesFromSettings(
                        context,
                        AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME,
                    )
                val hasShortcut = shortcutTypes != ShortcutConstants.UserShortcutType.DEFAULT

                if (context.isColorCorrectionEnabled || hasShortcut) {
                    Log.i(
                        TAG,
                        "enabled or has shortcut before OTA update; notifying user for userId: ${context.userId}",
                    )
                    context.colorCorrectionPromptStatus =
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
                    showNotification(context)
                } else {
                    Log.i(
                        TAG,
                        "not enabled and no shortcut before OTA update; not performing migration for userId: ${context.userId}",
                    )
                    context.colorCorrectionPromptStatus =
                        Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY
                }
            }
        }
    }

    private fun showNotification(context: Context) {
        val notificationBuilder =
            Notification.Builder(context, NOTIFICATION_CHANNEL)
                .setSmallIcon(R.drawable.ic_settings_24dp)
                .setContentTitle(
                    context.getString(R.string.accessibility_notification_color_correction_title)
                )
                .setContentText(
                    context.getString(R.string.accessibility_notification_color_correction_body)
                )

        val settingsIntent = createColorCorrectionSettingsIntent(context)
        if (settingsIntent.resolveActivity(context.packageManager) != null) {
            val settingsPendingIntent =
                PendingIntent.getActivity(
                    context,
                    /* requestCode = */ 0,
                    settingsIntent,
                    PendingIntent.FLAG_IMMUTABLE,
                )

            val actionIntent =
                Intent(context, ColorCorrectionMigrationReceiver::class.java).apply {
                    setAction(ACTION_OPEN_SETTINGS)
                }
            val actionPendingIntent =
                PendingIntent.getBroadcast(context, 0, actionIntent, PendingIntent.FLAG_IMMUTABLE)
            val actionResId = R.string.accessibility_notification_color_correction_action_review
            val settingsAction =
                Notification.Action.Builder(
                        /* icon = */ null,
                        context.getString(actionResId),
                        actionPendingIntent,
                    )
                    .build()

            notificationBuilder
                .setContentIntent(settingsPendingIntent)
                .addAction(settingsAction)
                .setAutoCancel(true)
        }

        val deleteIntent =
            Intent(context, ColorCorrectionMigrationReceiver::class.java).apply {
                setAction(ACTION_NOTIFICATION_DISMISSED)
            }
        val deletePendingIntent =
            PendingIntent.getBroadcast(context, 0, deleteIntent, PendingIntent.FLAG_IMMUTABLE)
        notificationBuilder.setDeleteIntent(deletePendingIntent)

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val notificationChannel =
            NotificationChannel(
                NOTIFICATION_CHANNEL,
                context.getString(R.string.accessibility_settings),
                NotificationManager.IMPORTANCE_LOW,
            )
        notificationManager?.createNotificationChannel(notificationChannel)
        notificationManager?.notify(NOTIFICATION_ID, notificationBuilder.build())
        FeatureFactory.featureFactory.metricsFeatureProvider.action(
            context,
            SettingsEnums.ACTION_COLOR_CORRECTION_MIGRATION_NOTIFICATION_POSTED,
            context.packageName,
        )
    }

    private fun createColorCorrectionSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_COLOR_CORRECTION_SETTINGS).apply {
            setPackage(context.packageName)
            val fragmentArgs =
                Bundle().apply {
                    putInt(
                        ToggleDaltonizerPreferenceFragment.EXTRA_LAUNCHED_FROM,
                        ToggleDaltonizerPreferenceFragment.EntryPoint.COLOR_CORRECTION_NOTIFICATION,
                    )
                }
            putExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS, fragmentArgs)
        }
    }

    private var Context.colorCorrectionPromptStatus: Int
        get() =
            Settings.Secure.getInt(
                contentResolver,
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            )
        set(value) {
            Settings.Secure.putInt(
                contentResolver,
                Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
                value,
            )
        }

    private val Context.isColorCorrectionEnabled: Boolean
        get() =
            Settings.Secure.getInt(
                contentResolver,
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED,
                0,
            ) == 1

    companion object {
        private val TAG = ColorCorrectionMigrationReceiver::class.java.simpleName

        @VisibleForTesting
        internal const val NOTIFICATION_CHANNEL = "accessibility_notification_channel"

        @VisibleForTesting
        internal const val ACTION_RESTORED =
            "com.android.settings.accessibility.ACTION_COLOR_CORRECTION_RESTORED"

        @VisibleForTesting
        internal const val ACTION_DEBUG =
            "com.android.settings.accessibility.ACTION_DEBUG_COLOR_CORRECTION_MIGRATION"

        @VisibleForTesting
        internal const val ACTION_OPEN_SETTINGS =
            "com.android.settings.accessibility.ACTION_OPEN_COLOR_CORRECTION_SETTINGS"

        @VisibleForTesting
        const val ACTION_NOTIFICATION_DISMISSED =
            "com.android.settings.accessibility.ACTION_COLOR_CORRECTION_NOTIFICATION_DISMISSED"

        @VisibleForTesting
        internal val NOTIFICATION_ID = R.string.accessibility_notification_color_correction_title
    }
}
