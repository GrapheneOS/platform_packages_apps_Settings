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

import android.app.Application
import android.app.NotificationManager
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN
import android.provider.Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
import android.provider.Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import com.android.internal.accessibility.AccessibilityShortcutController
import com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.shadow.ShadowAccessibilityManager
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.shadows.ShadowPackageManager

/** Tests for [ColorCorrectionMigrationReceiver]. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAccessibilityManager::class])
class ColorCorrectionMigrationReceiverTest {

    @get:Rule val expect: Expect = Expect.create()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var receiver: ColorCorrectionMigrationReceiver
    private lateinit var featureFactory: FakeFeatureFactory
    private lateinit var shadowApplication: ShadowApplication
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var shadowAccessibilityManager: ShadowAccessibilityManager
    private lateinit var shadowPackageManager: ShadowPackageManager

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        shadowNotificationManager = Shadows.shadowOf(notificationManager)
        shadowApplication = Shadows.shadowOf(context as Application)
        shadowAccessibilityManager =
            Shadow.extract(context.getSystemService(AccessibilityManager::class.java))
        shadowPackageManager = Shadows.shadowOf(context.packageManager)
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_PC, false)
        receiver = ColorCorrectionMigrationReceiver()
    }

    @Test
    fun onRestored_showsNotification() {
        // System server (SettingsHelper/AMS) guards the broadcast and only sends it if
        // the user had Color Correction configured on their old device. Thus, the receiver
        // doesn't need to double-check the local state on restore and immediately shows
        // the notification even if locally disabled.
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = false,
            hasShortcut = false,
        )

        receiver.onReceive(context, Intent(ColorCorrectionMigrationReceiver.ACTION_RESTORED))

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN)
        verifyNotificationSent()
    }

    @Test
    fun onRestored_pcDevice_promptUnnecessary() {
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_PC, true)
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = false,
            hasShortcut = false,
        )

        receiver.onReceive(context, Intent(ColorCorrectionMigrationReceiver.ACTION_RESTORED))

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY)
        verifyNotificationNotSent()
    }

    @Test
    fun onRestored_promptAlreadyShown_doesNotShowNotification() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN,
            isEnabled = false,
            hasShortcut = false,
        )

        receiver.onReceive(context, Intent(ColorCorrectionMigrationReceiver.ACTION_RESTORED))

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN)
        verifyNotificationNotSent()
    }

    @Test
    fun onPreBootCompleted_promptStateUnknown_ccEnabled_showsNotification() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = true,
            hasShortcut = false,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN)
        verifyNotificationSent()
    }

    @Test
    fun onPreBootCompleted_pcDevice_promptUnnecessary() {
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_PC, true)
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = true,
            hasShortcut = true,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY)
        verifyNotificationNotSent()
    }

    @Test
    fun onPreBootCompleted_promptStateUnknown_hasShortcut_showsNotification() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = false,
            hasShortcut = true,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN)
        verifyNotificationSent()
    }

    @Test
    fun onPreBootCompleted_promptStateUnknown_ccDisabledAndNoShortcut_promptUnnecessary() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
            isEnabled = false,
            hasShortcut = false,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY)
        verifyNotificationNotSent()
    }

    @Test
    fun onPreBootCompleted_promptStateAlreadyShown_ccEnabled_doesNotShowNotification() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN,
            isEnabled = true,
            hasShortcut = false,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_SHOWN)
        verifyNotificationNotSent()
    }

    @Test
    fun onPreBootCompleted_promptStateUnnecessary_ccEnabled_doesNotShowNotification() {
        setPromptStateAndColorCorrectionState(
            ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY,
            isEnabled = true,
            hasShortcut = false,
        )

        val intent = Intent(Intent.ACTION_PRE_BOOT_COMPLETED)
        receiver.onReceive(context, intent)

        assertPromptState(ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY)
        verifyNotificationNotSent()
    }

    @Test
    fun onReceive_openSettingsIntent_launchesColorCorrectionSettings() {
        val intent = Intent(ColorCorrectionMigrationReceiver.ACTION_OPEN_SETTINGS)
        receiver.onReceive(context, intent)

        val broadcastIntents = shadowApplication.broadcastIntents
        assertThat(broadcastIntents.size).isEqualTo(1)
        assertThat(broadcastIntents[0].action).isEqualTo(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)

        val startedActivity = shadowApplication.nextStartedActivity
        assertThat(startedActivity).isNotNull()
        assertThat(startedActivity.action).isEqualTo(Settings.ACTION_COLOR_CORRECTION_SETTINGS)
        assertThat(startedActivity.getPackage()).isEqualTo(context.packageName)

        verifyNotificationNotSent()
    }

    private fun verifyNotificationNotSent() {
        val notification =
            shadowNotificationManager.getNotification(
                ColorCorrectionMigrationReceiver.NOTIFICATION_ID
            )
        assertThat(notification).isNull()
    }

    private fun verifyNotificationSent() {
        // Verify channel created
        assertThat(
                shadowNotificationManager.notificationChannels.stream().anyMatch { channel ->
                    channel.id == ColorCorrectionMigrationReceiver.NOTIFICATION_CHANNEL
                }
            )
            .isTrue()

        // Verify notification content
        val notification =
            shadowNotificationManager.getNotification(
                ColorCorrectionMigrationReceiver.NOTIFICATION_ID
            )
        assertThat(notification).isNotNull()

        val shadowNotification = Shadows.shadowOf(notification)
        expect.that(shadowNotification.contentTitle).isEqualTo("Color correction has been updated")
        expect
            .that(shadowNotification.contentText)
            .isEqualTo("Review your color correction settings")

        expect.that(notification.actions.size).isEqualTo(1)
        expect.that(notification.actions[0].title.toString()).isEqualTo("Review")

        verify(featureFactory.metricsFeatureProvider)
            .action(
                any(Context::class.java),
                eq(SettingsEnums.ACTION_COLOR_CORRECTION_MIGRATION_NOTIFICATION_POSTED),
                eq(context.packageName),
            )
    }

    @Test
    fun onNotificationDismissed_logsMetric() {
        receiver.onReceive(
            context,
            Intent(ColorCorrectionMigrationReceiver.ACTION_NOTIFICATION_DISMISSED),
        )

        verify(featureFactory.metricsFeatureProvider)
            .action(
                any(Context::class.java),
                eq(SettingsEnums.ACTION_COLOR_CORRECTION_MIGRATION_NOTIFICATION_DISMISSED),
                eq(context.packageName),
            )
    }

    private fun assertPromptState(promptState: Int) {
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
                    ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
                )
            )
            .isEqualTo(promptState)
    }

    private fun setPromptStateAndColorCorrectionState(
        promptState: Int,
        isEnabled: Boolean,
        hasShortcut: Boolean,
    ) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
            promptState,
        )
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED,
            if (isEnabled) 1 else 0,
        )

        val daltonizerComponent =
            AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME.flattenToString()
        if (hasShortcut) {
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGETS,
                daltonizerComponent,
            )
            shadowAccessibilityManager.setAccessibilityShortcutTargets(
                UserShortcutType.SOFTWARE,
                listOf(daltonizerComponent),
            )
        } else {
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGETS,
                "",
            )
            shadowAccessibilityManager.setAccessibilityShortcutTargets(
                UserShortcutType.SOFTWARE,
                emptyList(),
            )
        }
    }
}
