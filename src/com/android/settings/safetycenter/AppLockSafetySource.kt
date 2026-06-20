/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.safetycenter

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.provider.Settings
import android.safetycenter.SafetyEvent
import android.safetycenter.SafetySourceData
import android.safetycenter.SafetySourceIssue
import android.util.Log
import com.android.internal.annotations.VisibleForTesting
import com.android.internal.widget.LockPatternUtils
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory
import com.android.settings.safetycenter.ui.applock.AppLockAuthHelper
import com.android.settings.safetycenter.ui.applock.AppLockPreferenceController

/** This object sets the safety center issue for [AppLockSafetySource.SAFETY_SOURCE_ID]. */
object AppLockSafetySource {
    private const val TAG = "AppLockSafetySource"
    private val DEBUG: Boolean
        get() = Build.IS_DEBUGGABLE && Log.isLoggable(TAG, Log.DEBUG)

    const val SAFETY_SOURCE_ID = "AndroidAppLock"
    const val ACTION_DISMISS_APP_LOCK_PROMO =
        "com.android.settings.safetycenter.action.DISMISS_APP_LOCK_PROMO"
    private const val APP_LOCK_SETTINGS_PROMO_CARD_ISSUE_ID = "app_lock_promo_card_issue"
    private const val APP_LOCK_SETTINGS_PROMO_CARD_ACTION_ID = "app_lock_promo_card_action"
    private const val APP_LOCK_SETTINGS_PROMO_CARD_ISSUE_TYPE_ID = "app_lock_promo_card_issue_type"

    /** Sets the safety source data with the App Lock Settings info. */
    fun setSafetySourceData(context: Context, safetyEvent: SafetyEvent) {
        setSafetySourceData(
            context,
            safetyEvent,
            context.getSystemService(BiometricManager::class.java),
            FeatureFactory.featureFactory.securityFeatureProvider.getLockPatternUtils(context),
        )
    }

    @VisibleForTesting
    fun setSafetySourceData(
        context: Context,
        safetyEvent: SafetyEvent,
        biometricManager: BiometricManager?,
        lockPatternUtils: LockPatternUtils?,
    ) {
        if (!SafetyCenterManagerWrapper.get().isEnabled(context)) return

        if (!shouldShowPromoCard(context)) {
            if (DEBUG) Log.d(TAG, "Hiding App Lock promo card.")
            SafetyCenterManagerWrapper.get()
                .setSafetySourceData(context, SAFETY_SOURCE_ID, null, safetyEvent)
            return
        }
        val onDismissPendingIntent =
            PendingIntent.getBroadcast(
                context,
                /* requestCode= */ 0,
                Intent(context, AppLockSafetySource.Receiver::class.java).apply {
                    action = ACTION_DISMISS_APP_LOCK_PROMO
                },
                PendingIntent.FLAG_IMMUTABLE,
            )

        val appLockSettingsPendingIntent =
            PendingIntent.getActivity(
                context,
                /* requestCode= */ 0,
                Intent(Settings.ACTION_APP_LOCK_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_IMMUTABLE,
            )

        val action =
            SafetySourceIssue.Action.Builder(
                    APP_LOCK_SETTINGS_PROMO_CARD_ACTION_ID,
                    context.getString(R.string.app_lock_promo_card_action_label),
                    appLockSettingsPendingIntent,
                )
                .build()

        val issue =
            SafetySourceIssue.Builder(
                    APP_LOCK_SETTINGS_PROMO_CARD_ISSUE_ID,
                    context.getString(R.string.app_lock_settings_promo_card_title),
                    getPromoCardDescriptionString(
                        context,
                        context.userId,
                        lockPatternUtils,
                        biometricManager,
                    ),
                    SafetySourceData.SEVERITY_LEVEL_INFORMATION,
                    APP_LOCK_SETTINGS_PROMO_CARD_ISSUE_TYPE_ID,
                )
                .setIssueCategory(SafetySourceIssue.ISSUE_CATEGORY_DEVICE)
                .addAction(action)
                .setOnDismissPendingIntent(onDismissPendingIntent)
                .setIssueActionability(SafetySourceIssue.ISSUE_ACTIONABILITY_TIP)
                .build()

        if (DEBUG) Log.d(TAG, "Surfacing App Lock promo card to Safety Center.")
        SafetyCenterManagerWrapper.get()
            .setSafetySourceData(
                context,
                SAFETY_SOURCE_ID,
                SafetySourceData.Builder().addIssue(issue).build(),
                safetyEvent,
            )
    }

    /** Returns true if the App Lock settings have been discovered by the user. */
    fun isAppLockSettingsDiscovered(context: Context, userId: Int): Boolean {
        return Settings.Secure.getIntForUser(
            context.contentResolver,
            Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
            Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
            userId,
        ) == Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_DISCOVERED
    }

    /** Marks the App Lock settings as discovered, if not already marked. */
    fun setAppLockSettingsDiscovered(context: Context, userId: Int) {
        if (!isAppLockSettingsDiscovered(context, userId)) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
                Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_DISCOVERED,
                userId,
            )
        }
    }

    private fun shouldShowPromoCard(context: Context): Boolean {
        if (!AppLockPreferenceController.isAvailable(context)) return false

        if (isAppLockSettingsDiscovered(context, context.userId)) {
            if (DEBUG) Log.d(TAG, "Promotion skipped: App Lock settings already discovered.")
            return false
        }
        return true
    }

    /** Returns the promo card description string based on biometrics and screen lock. */
    private fun getPromoCardDescriptionString(
        context: Context,
        userId: Int,
        lockPatternUtils: LockPatternUtils?,
        biometricManager: BiometricManager?,
    ): String {
        val credentialType = lockPatternUtils?.getCredentialTypeForUser(userId)

        if (credentialType == null || credentialType == LockPatternUtils.CREDENTIAL_TYPE_NONE) {
            return context.getString(R.string.app_lock_settings_promo_card_description_missing_lock)
        }

        val hasFingerprint =
            AppLockAuthHelper.hasStrongBiometricsEnrolled(
                biometricManager,
                BiometricManager.TYPE_FINGERPRINT,
            )
        val hasFace =
            AppLockAuthHelper.hasStrongBiometricsEnrolled(
                biometricManager,
                BiometricManager.TYPE_FACE,
            )

        val stringRes =
            when (credentialType) {
                LockPatternUtils.CREDENTIAL_TYPE_PATTERN -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_settings_promo_card_description_fp_face_pattern
                    } else if (hasFingerprint) {
                        R.string.app_lock_settings_promo_card_description_fp_pattern
                    } else if (hasFace) {
                        R.string.app_lock_settings_promo_card_description_face_pattern
                    } else {
                        R.string.app_lock_settings_promo_card_description_pattern
                    }
                }
                LockPatternUtils.CREDENTIAL_TYPE_PIN -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_settings_promo_card_description_fp_face_pin
                    } else if (hasFingerprint) {
                        R.string.app_lock_settings_promo_card_description_fp_pin
                    } else if (hasFace) {
                        R.string.app_lock_settings_promo_card_description_face_pin
                    } else {
                        R.string.app_lock_settings_promo_card_description_pin
                    }
                }
                else -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_settings_promo_card_description_fp_face_password
                    } else if (hasFingerprint) {
                        R.string.app_lock_settings_promo_card_description_fp_password
                    } else if (hasFace) {
                        R.string.app_lock_settings_promo_card_description_face_password
                    } else {
                        R.string.app_lock_settings_promo_card_description_password
                    }
                }
            }
        return context.getString(stringRes)
    }

    /** Broadcast receiver for App Lock Safety Center interactions. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!SafetyCenterManagerWrapper.get().isEnabled(context)) return
            if (ACTION_DISMISS_APP_LOCK_PROMO == intent.action) {
                if (DEBUG) Log.d(TAG, "App Lock promo card dismissed by user.")
                setAppLockSettingsDiscovered(context, context.userId)
            }
        }
    }
}
