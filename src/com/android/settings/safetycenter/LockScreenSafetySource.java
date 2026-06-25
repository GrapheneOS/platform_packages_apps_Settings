/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.safetycenter;

import static android.safetycenter.SafetyEvent.SAFETY_EVENT_TYPE_SOURCE_STATE_CHANGED;

import static com.android.settings.password.metrics.LockSettingsOnboardingHelper.EXTRA_KEY_FROM_SAFETY_ISSUE;

import android.app.PendingIntent;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;
import android.os.UserManager;
import android.safetycenter.SafetyEvent;
import android.safetycenter.SafetySourceData;
import android.safetycenter.SafetySourceIssue;
import android.safetycenter.SafetySourceStatus;

import com.android.settings.R;
import com.android.settings.flags.Flags;
import com.android.settings.security.ScreenLockPreferenceDetailsUtils;
import com.android.settingslib.RestrictedLockUtils;
import com.android.settingslib.RestrictedLockUtilsInternal;

/** Lock Screen Safety Source for Safety Center. */
public final class LockScreenSafetySource {

    public static final String SAFETY_SOURCE_ID = "AndroidLockScreen";
    public static final String NO_SCREEN_LOCK_ISSUE_ID = "NoScreenLockIssue";
    public static final String NO_SCREEN_LOCK_ISSUE_TYPE_ID = "NoScreenLockIssueType";
    public static final String SET_SCREEN_LOCK_ACTION_ID = "SetScreenLockAction";

    private static final int REQUEST_CODE_SCREEN_LOCK = 1;
    private static final int REQUEST_CODE_SCREEN_LOCK_ISSUE = 2;

    private LockScreenSafetySource() {}

    /** Sets lock screen safety data for Safety Center. */
    public static void setSafetySourceData(
            Context context,
            ScreenLockPreferenceDetailsUtils screenLockPreferenceDetailsUtils,
            SafetyEvent safetyEvent) {
        if (!SafetyCenterManagerWrapper.get().isEnabled(context)) {
            return;
        }

        UserManager userManager = context.getSystemService(UserManager.class);
        if (userManager != null && userManager.isProfile()) {
            return; // LockScreen source only supports primary profile.
        }

        if (!screenLockPreferenceDetailsUtils.isAvailable()) {
            SafetyCenterManagerWrapper.get()
                    .setSafetySourceData(
                            context, SAFETY_SOURCE_ID, /* safetySourceData= */ null, safetyEvent);
            return;
        }

        final PendingIntent pendingIntent =
                createPendingIntent(
                        context,
                        screenLockPreferenceDetailsUtils.getLaunchChooseLockGenericFragmentIntent(
                                SettingsEnums.SAFETY_CENTER),
                        REQUEST_CODE_SCREEN_LOCK);
        final boolean lockScreenAllowedByAdmin = isLockScreenAllowedByAdmin(context,
                screenLockPreferenceDetailsUtils);
        final boolean isLockPatternSecure = screenLockPreferenceDetailsUtils.isLockPatternSecure();
        final int severityLevel;
        if (!lockScreenAllowedByAdmin) {
            severityLevel = SafetySourceData.SEVERITY_LEVEL_UNSPECIFIED;
        } else if (isLockPatternSecure) {
            severityLevel = SafetySourceData.SEVERITY_LEVEL_INFORMATION;
        } else if (Flags.biometricsNudge()) {
            severityLevel = SafetySourceData.SEVERITY_LEVEL_CRITICAL_WARNING;
        } else {
            severityLevel = SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION;
        }

        final SafetySourceStatus status =
                new SafetySourceStatus.Builder(
                                context.getString(R.string.unlock_set_unlock_launch_picker_title),
                                lockScreenAllowedByAdmin
                                        ? getScreenLockSummary(screenLockPreferenceDetailsUtils)
                                        : context.getString(R.string.disabled_by_policy_title),
                                severityLevel)
                        .setPendingIntent(lockScreenAllowedByAdmin ? pendingIntent : null)
                        .setEnabled(lockScreenAllowedByAdmin)
                        .build();
        final SafetySourceData.Builder safetySourceDataBuilder =
                new SafetySourceData.Builder().setStatus(status);
        if (lockScreenAllowedByAdmin && !isLockPatternSecure) {
            final PendingIntent issuePendingIntent =
                    createPendingIntent(
                            context,
                            screenLockPreferenceDetailsUtils
                                    .getLaunchChooseLockGenericFragmentIntent(
                                            SettingsEnums.SAFETY_CENTER)
                                    .putExtra(EXTRA_KEY_FROM_SAFETY_ISSUE, true),
                            REQUEST_CODE_SCREEN_LOCK_ISSUE);
            safetySourceDataBuilder.addIssue(createNoScreenLockIssue(context, issuePendingIntent));
        }
        final SafetySourceData safetySourceData = safetySourceDataBuilder.build();

        SafetyCenterManagerWrapper.get()
                .setSafetySourceData(context, SAFETY_SOURCE_ID, safetySourceData, safetyEvent);
    }

    private static boolean isLockScreenAllowedByAdmin(Context context,
            ScreenLockPreferenceDetailsUtils screenLockPreferenceDetailsUtils) {
        final int userId = UserHandle.myUserId();
        if (android.app.admin.flags.Flags.policyTransparencyRefactorEnabled()) {
            return screenLockPreferenceDetailsUtils.getPasswordQualityManagedEnforcingAdmin(userId)
                    == null;
        } else {
            final RestrictedLockUtils.EnforcedAdmin admin =
                    RestrictedLockUtilsInternal.checkIfPasswordQualityIsSet(context, userId);
            return !screenLockPreferenceDetailsUtils.isPasswordQualityManaged(userId, admin);
        }
    }

    private static String getScreenLockSummary(
            ScreenLockPreferenceDetailsUtils screenLockPreferenceDetailsUtils) {
        String summary = screenLockPreferenceDetailsUtils.getSummary(UserHandle.myUserId());
        return summary != null ? summary : "";
    }

    /** Notifies Safety Center of a change in lock screen settings. */
    public static void onLockScreenChange(Context context) {
        setSafetySourceData(
                context,
                new ScreenLockPreferenceDetailsUtils(context),
                new SafetyEvent.Builder(SAFETY_EVENT_TYPE_SOURCE_STATE_CHANGED).build());

        // Also send refreshed safety center data for biometrics, since changing lockscreen settings
        // can unset biometrics.
        if (Flags.biometricsOnboardingEducation()) {
            FaceSafetySource.onBiometricsChanged(context);
            FingerprintSafetySource.onBiometricsChanged(context);
            WearSafetySource.onBiometricsChanged(context);
        } else {
            BiometricsSafetySource.onBiometricsChanged(context);
        }
    }

    private static PendingIntent createPendingIntent(
            Context context, Intent intent, int requestCode) {
        return PendingIntent.getActivity(
                context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private static SafetySourceIssue createNoScreenLockIssue(
            Context context, PendingIntent pendingIntent) {
        boolean isPatternSupported = !context.getResources().getBoolean(
                R.bool.config_hide_pattern_security_option);
        final int summaryResId;
        final int notificationTextResId;
        if (Flags.biometricsNudge()) {
            summaryResId = isPatternSupported
                    ? R.string.no_screen_lock_issue_summary_elevated_severity
                    : R.string.no_screen_lock_issue_summary_without_pattern_elevated_severity;
            notificationTextResId = summaryResId;
        } else {
            summaryResId = isPatternSupported
                    ? R.string.no_screen_lock_issue_summary
                    : R.string.no_screen_lock_issue_summary_without_pattern;
            notificationTextResId = isPatternSupported
                    ? R.string.no_screen_lock_issue_notification_text
                    : R.string.no_screen_lock_issue_notification_text_without_pattern;
        }
        String notificationText = context.getString(notificationTextResId);
        String issueSummary = context.getString(summaryResId);

        final SafetySourceIssue.Action action =
                new SafetySourceIssue.Action.Builder(
                                SET_SCREEN_LOCK_ACTION_ID,
                                context.getString(R.string.no_screen_lock_issue_action_label),
                                pendingIntent)
                        .build();
        // Custom notification deliberately has zero actions
        final SafetySourceIssue.Notification customNotification =
                new SafetySourceIssue.Notification.Builder(
                                context.getString(R.string.no_screen_lock_issue_notification_title),
                                notificationText)
                        .build();
        int severity = Flags.biometricsNudge()
                ? SafetySourceData.SEVERITY_LEVEL_CRITICAL_WARNING
                : SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION;
        return new SafetySourceIssue.Builder(
                        NO_SCREEN_LOCK_ISSUE_ID,
                        context.getString(R.string.no_screen_lock_issue_title),
                        issueSummary,
                        severity,
                        NO_SCREEN_LOCK_ISSUE_TYPE_ID)
                .setIssueCategory(SafetySourceIssue.ISSUE_CATEGORY_DEVICE)
                .addAction(action)
                .setIssueActionability(SafetySourceIssue.ISSUE_ACTIONABILITY_MANUAL)
                .setCustomNotification(customNotification)
                .setNotificationBehavior(SafetySourceIssue.NOTIFICATION_BEHAVIOR_DELAYED)
                .build();
    }
}
