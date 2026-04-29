/*
 * Copyright (C) 2021 The Android Open Source Project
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

package com.android.settings.network.telephony;

import static com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY;
import static com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS;
import static com.android.settings.Utils.SETTINGS_PACKAGE_NAME;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import com.android.settings.R;

import java.util.List;

public class NetworkChangeNotification extends BroadcastReceiver {
    private static final String TAG = "NetworkChangeNotification";
    public static final int NETWORK_PROTECTION_2G_NOTIFICATION_ID = 987;
    public static final int NETWORK_PROTECTION_2G_OFF = 1;
    public static final int NETWORK_PROTECTION_2G_ON = 2;
    public static final String NETWORK_PROTECTION_2G_NOTIFICATION_ID_KEY =
            "network_protection_2g_notification_id_key";
    public static final String NETWORK_PROTECTION_2G_NOTIFICATION_CHANNEL =
            "network_protection_2g_notification_channel";
    public static final String ENABLE_2G = "enable_2g";
    private static final long BITMASK_2G = TelephonyManager.NETWORK_TYPE_BITMASK_GSM
            | TelephonyManager.NETWORK_TYPE_BITMASK_GPRS
            | TelephonyManager.NETWORK_TYPE_BITMASK_EDGE
            | TelephonyManager.NETWORK_TYPE_BITMASK_CDMA
            | TelephonyManager.NETWORK_TYPE_BITMASK_1xRTT;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) {
            notifyLanguageChange(context);
            return;
        }
        UserManager userManager = context.getSystemService(UserManager.class);
        if (userManager != null && !userManager.isMainUser()) {
            Log.d(TAG, "The userId is not the main user");
            return;
        }
        String action = intent.getAction();
        if (action == null) {
            Log.w(TAG, "Received unexpected intent with null action.");
            return;
        }
        // Getting subId from extra.
        int subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                SubscriptionManager.INVALID_SUBSCRIPTION_ID);
        if (!check2gCompatibility(context, subId)) {
            return;
        }
        switch (action) {
            case TelephonyManager.ACTION_2G_DISABLED_BY_CARRIER -> on2gDisabledByCarrierRequest(
                    context, subId);
            case TelephonyManager.ACTION_2G_ENABLED_FOR_EMERGENCY_CALLING ->
                    onEmergencyCalling2gEnabledRequest(context, subId);
            default -> Log.w(TAG, "Received unexpected intent " + intent.getAction());
        }
    }

    /**
     * Checks for 2G compatibility for a given subscription ID.
     * This method centralizes critical checks for subscription ID validity,
     * device capabilities, and 2G support.
     *
     * @param context The application context.
     * @param subId   The subscription ID.
     * @return {@code true} if the device and subscription are compatible with 2G,
     * {@code false} otherwise.
     */
    private boolean check2gCompatibility(Context context, int subId) {
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            Log.w(TAG, "Did not received or received invalid subscritption id.");
            return false;
        }
        SubscriptionManager subscriptionManager =
                context.getSystemService(SubscriptionManager.class);
        if (!subscriptionManager.isActiveSubscriptionId(subId)) {
            Log.w(TAG, "on2gDisabledByCarrierRequest invalid sub ID " + subId);
            return false;
        }
        TelephonyManager telephonyManager = context.getSystemService(TelephonyManager.class)
                .createForSubscriptionId(subId);
        if ((telephonyManager.getSupportedRadioAccessFamily() & BITMASK_2G) == 0) {
            Log.w(TAG, "2G unsupported");
            return false;
        }
        if (!telephonyManager.isRadioInterfaceCapabilitySupported(
                telephonyManager.CAPABILITY_USES_ALLOWED_NETWORK_TYPES_BITMASK)) {
            Log.w(TAG, "Allowed network types bitmask unsupported");
            return false;
        }
        return true;
    }

    private void onEmergencyCalling2gEnabledRequest(Context context, int subId) {
        CharSequence notificationTitle = context.getResources().getText(
                R.string.network_protection_2g_off_notification_title);
        CharSequence notificationSummary = context.getResources().getString(
                R.string.network_protection_2g_off_notification_summary);
        createNetworkProtection2gNotification(context, notificationTitle, notificationSummary,
                subId, NETWORK_PROTECTION_2G_OFF);
    }

    private void on2gDisabledByCarrierRequest(Context context, int subId) {
        CharSequence notificationTitle = context.getResources()
                .getText(R.string.network_protection_2g_on_notification_title);
        CharSequence notificationSummary = context.getResources()
                .getString(R.string.network_protection_2g_on_notification_summary);
        createNetworkProtection2gNotification(context, notificationTitle, notificationSummary,
                subId, NETWORK_PROTECTION_2G_ON);
    }

    private void createNetworkProtection2gNotification(Context context,
                                                        CharSequence notificationTitle,
                                                        CharSequence notificationSummary,
                                                        int subId, int networkProtection2G) {
        final Resources resources = context.getResources();
        int notificationId = NETWORK_PROTECTION_2G_NOTIFICATION_ID + subId;
        NotificationChannel notificationChannel =
                new NotificationChannel(NETWORK_PROTECTION_2G_NOTIFICATION_CHANNEL,
                        resources.getText(
                                R.string.network_protection_2g_notification_channel_title),
                        NotificationManager.IMPORTANCE_HIGH);
        Intent resultIntent = new Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS);
        resultIntent.setPackage(SETTINGS_PACKAGE_NAME);
        resultIntent.putExtra(Settings.EXTRA_SUB_ID, subId);
        resultIntent.putExtra(NETWORK_PROTECTION_2G_NOTIFICATION_ID_KEY, notificationId);
        resultIntent.putExtra(EXTRA_SHOW_FRAGMENT_ARGUMENTS, ENABLE_2G);
        resultIntent.putExtra(EXTRA_FRAGMENT_ARG_KEY, ENABLE_2G);
        PendingIntent resultPendingIntent = PendingIntent.getActivity(context, 0, resultIntent,
                PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Bundle bundle = new Bundle();
        bundle.putInt(NETWORK_PROTECTION_2G_NOTIFICATION_ID_KEY, networkProtection2G);
        Notification.Builder builder = new Notification.Builder(context,
                NETWORK_PROTECTION_2G_NOTIFICATION_CHANNEL).setSmallIcon(R.drawable.ic_sim_card)
                .setColor(context.getColor(R.color.sim_noitification))
                .setContentTitle(notificationTitle).setContentText(notificationSummary)
                .setStyle(new Notification.BigTextStyle().bigText(notificationSummary)).addAction(
                        new Notification.Action.Builder(R.drawable.ic_sim_card, context.getString(
                                R.string.network_protection_2g_notification_settings_btn),
                                resultPendingIntent).setAuthenticationRequired(true).build())
                .addExtras(bundle)
                .setAutoCancel(true);
        builder.setContentIntent(resultPendingIntent);
        // Notify the notification.
        NotificationManager notificationManager =
                context.getSystemService(NotificationManager.class);
        notificationManager.createNotificationChannel(notificationChannel);
        notificationManager.notify(notificationId, builder.build());
        Log.i(TAG, "Notification sended sussusfully with subId: " + subId + "title: "
                + notificationTitle + " description: " + notificationSummary);
    }

    private void notifyLanguageChange(Context context) {
        SubscriptionManager subscriptionManager = context.getSystemService(
                SubscriptionManager.class);
        List<SubscriptionInfo> activeList = subscriptionManager.getActiveSubscriptionInfoList();
        for (SubscriptionInfo info : activeList) {
            int mSubscriptionId = info.getSubscriptionId();
            NotificationManager mNotificationManager = context.getSystemService(
                    NotificationManager.class);
            StatusBarNotification[] notifications = mNotificationManager.getActiveNotifications();
            for (StatusBarNotification notification : notifications) {
                if (notification.getId()
                        == NETWORK_PROTECTION_2G_NOTIFICATION_ID + mSubscriptionId) {
                    Bundle bundle = notification.getNotification().extras;
                    if (bundle.getInt(NETWORK_PROTECTION_2G_NOTIFICATION_ID_KEY)
                            == NETWORK_PROTECTION_2G_ON) {
                        on2gDisabledByCarrierRequest(context, mSubscriptionId);
                    } else {
                        onEmergencyCalling2gEnabledRequest(context, mSubscriptionId);
                    }
                }
            }
        }
    }
}
