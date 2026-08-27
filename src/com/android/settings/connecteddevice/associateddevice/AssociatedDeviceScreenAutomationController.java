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

package com.android.settings.connecteddevice.associateddevice;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.companion.Flags;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

/**
 * Preference controller for the UI automation trust toggle of an associated device.
 */
public class AssociatedDeviceScreenAutomationController extends TogglePreferenceController {

    @Nullable
    private CompanionDeviceManager mCompanionDeviceManager;
    @Nullable
    private AssociationInfo mAssociationInfo;

    public AssociatedDeviceScreenAutomationController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mCompanionDeviceManager = context.getSystemService(CompanionDeviceManager.class);
    }

    /** One-time initialization when the controller is first created. */
    public void init(@NonNull AssociationInfo associationInfo) {
        mAssociationInfo = associationInfo;
    }

    @Override
    public boolean isChecked() {
        if (mAssociationInfo == null) {
            return false;
        }
        int[] trustTypes = mAssociationInfo.getTrustTypes();
        if (trustTypes == null) {
            return false;
        }
        for (int t : trustTypes) {
            if (t == CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (mAssociationInfo == null || mCompanionDeviceManager == null) {
            return false;
        }
        int[] currentTypes = mAssociationInfo.getTrustTypes();
        int[] newTypes = isChecked
                ? AssociatedDeviceUtil.addTrustType(
                        currentTypes, CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)
                : AssociatedDeviceUtil.removeTrustType(
                        currentTypes, CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION);

        AssociationInfo newAssociation = new AssociationInfo.Builder(mAssociationInfo)
                .setTrustTypes(newTypes)
                .build();

        mCompanionDeviceManager.updateAssociation(newAssociation);
        mAssociationInfo = newAssociation;
        return true;
    }

    @Override
    public void updateState(@NonNull Preference preference) {
        super.updateState(preference);
        refreshSummary(preference);
    }

    @Override
    @NonNull
    public CharSequence getSummary() {
        if (mAssociationInfo == null) {
            return super.getSummary();
        }
        CharSequence remoteDeviceName = mAssociationInfo.getDisplayName();
        if (remoteDeviceName == null && mAssociationInfo.getDeviceMacAddress() != null) {
            remoteDeviceName = mAssociationInfo.getDeviceMacAddress().toString();
        }
        if (remoteDeviceName == null) {
            remoteDeviceName = "";
        }
        String localDeviceName = Settings.Global.getString(
                mContext.getContentResolver(), Settings.Global.DEVICE_NAME);
        if (localDeviceName == null) {
            localDeviceName = Build.MODEL;
        }
        return mContext.getString(
                R.string.associated_device_screen_automation_subtitle,
                remoteDeviceName,
                localDeviceName);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!Flags.trustPairing()) {
            return DISABLED_FOR_USER;
        }
        return AssociatedDeviceUtil.hasRequestedTrustType(
                mAssociationInfo, CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)
                ? AVAILABLE
                : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_connected_devices;
    }
}
