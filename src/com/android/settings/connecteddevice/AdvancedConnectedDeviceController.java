/*
 * Copyright 2018 The Android Open Source Project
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
package com.android.settings.connecteddevice;

import static com.android.settingslib.drawer.TileUtils.IA_SETTINGS_ACTION;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.companion.Flags;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.android.settings.R;
import com.android.settings.connecteddevice.associateddevice.AssociatedDeviceUtil;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.nfc.NfcPreferenceController;

import java.util.List;

/**
 * Controller that used to show which component is available
 */
// LINT.IfChange
public class AdvancedConnectedDeviceController extends BasePreferenceController {

    private static final String DRIVING_MODE_SETTINGS_ENABLED =
            "gearhead:driving_mode_settings_enabled";
    private static final String GEARHEAD_PACKAGE = "com.google.android.projection.gearhead";

    public AdvancedConnectedDeviceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        return getSummary(mContext);
    }

    /**
     * Get Connected Devices summary text with screen automation suffix formatting if applicable.
     */
    @NonNull
    public static CharSequence getSummary(@NonNull Context context) {
        final int resId = getConnectedDevicesSummaryResourceId(context);
        final CharSequence summary = context.getText(resId);
        if (hasTrustedScreenAutomationAssociation(context)) {
            return context.getString(
                R.string.connection_preferences_summary_with_automation,
                summary,
                context.getString(R.string.automation));
        }
        return summary;
    }

    /**
     * Get Connected Devices summary that depend on {@link NfcPreferenceController} or
     * diving mode are available
     */
    public static int getConnectedDevicesSummaryResourceId(Context context) {
        final NfcPreferenceController nfcPreferenceController =
                new NfcPreferenceController(context, NfcPreferenceController.KEY_TOGGLE_NFC);

        return getConnectedDevicesSummaryResourceId(nfcPreferenceController,
                isDrivingModeAvailable(context), isAndroidAutoSettingAvailable(context));
    }

    @VisibleForTesting
    static boolean isDrivingModeAvailable(Context context) {
        return Settings.System.
                getInt(context.getContentResolver(), DRIVING_MODE_SETTINGS_ENABLED, 0) == 1;
    }

    @VisibleForTesting
    static boolean isAndroidAutoSettingAvailable(Context context) {
        final Intent intent = new Intent(IA_SETTINGS_ACTION);
        intent.setPackage(GEARHEAD_PACKAGE);
        return intent.resolveActivity(context.getPackageManager()) != null;
    }

    @VisibleForTesting
    static int getConnectedDevicesSummaryResourceId(NfcPreferenceController
            nfcPreferenceController,
            boolean isDrivingModeAvailable,
            boolean isAndroidAutoAvailable) {
        final int resId;

        if (isAndroidAutoAvailable) {
            if (nfcPreferenceController.isAvailable()) {
                if (isDrivingModeAvailable) {
                    // NFC available, driving mode available
                    resId = R.string.connected_devices_dashboard_android_auto_summary;
                } else {
                    // NFC available, driving mode not available
                    resId =
                        R.string.connected_devices_dashboard_android_auto_no_driving_mode_summary;
                }
            } else {
                if (isDrivingModeAvailable) {
                    // NFC not available, driving mode available
                    resId = R.string.connected_devices_dashboard_android_auto_no_nfc_summary;
                } else {
                    // NFC not available, driving mode not available
                    resId =
                        R.string.connected_devices_dashboard_android_auto_no_nfc_no_driving_mode;
                }
            }
        } else {
            if (nfcPreferenceController.isAvailable()) {
                if (isDrivingModeAvailable) {
                    // NFC available, driving mode available
                    resId = R.string.connected_devices_dashboard_summary;
                } else {
                    // NFC available, driving mode not available
                    resId = R.string.connected_devices_dashboard_no_driving_mode_summary;
                }
            } else {
                if (isDrivingModeAvailable) {
                    // NFC not available, driving mode available
                    resId = R.string.connected_devices_dashboard_no_nfc_summary;
                } else {
                    // NFC not available, driving mode not available
                    resId = R.string.connected_devices_dashboard_no_driving_mode_no_nfc_summary;
                }
            }
        }

        return resId;
    }

    private static boolean hasTrustedScreenAutomationAssociation(Context context) {
        if (!Flags.trustPairing()) {
            return false;
        }
        final CompanionDeviceManager companionDeviceManager =
                context.getSystemService(CompanionDeviceManager.class);
        if (companionDeviceManager == null) {
            return false;
        }
        final List<AssociationInfo> associations = companionDeviceManager.getAllAssociations();
        if (associations == null) {
            return false;
        }
        for (AssociationInfo association : associations) {
            if (AssociatedDeviceUtil.hasRequestedTrustType(
                    association, CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)
                    && isTrustTypeEnabled(association,
                    CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTrustTypeEnabled(AssociationInfo association, int targetType) {
        final int[] trustTypes = association.getTrustTypes();
        if (trustTypes != null) {
            for (final int t : trustTypes) {
                if (t == targetType) {
                    return true;
                }
            }
        }
        return false;
    }
}
// LINT.ThenChange(AdvancedConnectedDeviceScreen.kt,
// AdvancedConnectedDeviceApiScreen.kt)
