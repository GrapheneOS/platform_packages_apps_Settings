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

import android.app.settings.SettingsEnums;
import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.companion.Flags;
import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;

/**
 * Dedicated screen displaying the information for a single associated device to the user and
 * allowing them to manage that device.
 */
// LINT.IfChange
public class AssociatedDeviceDetailsFragment extends DashboardFragment {

    private static final String TAG = AssociatedDeviceDetailsFragment.class.getSimpleName();

    static final String ASSOCIATION_ID_ARG = "association_id";

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        if (!Flags.trustPairing()) {
            finish();
            return;
        }

        final Bundle args = getArguments();
        final int associationId = (args != null) ? args.getInt(ASSOCIATION_ID_ARG, -1) : -1;

        AssociationInfo association = null;
        CompanionDeviceManager cdm = context.getSystemService(CompanionDeviceManager.class);

        if (associationId != -1 && cdm != null) {
            association = cdm.getAllAssociations().stream()
                    .filter(a -> a.getId() == associationId)
                    .findFirst()
                    .orElse(null);
        }

        if (association == null) {
            finish();
            return;
        }

        use(AssociatedDeviceDetailsHeaderController.class).init(association);
        use(AssociatedDeviceDetailsButtonsController.class).init(this, association);
        use(AssociatedDeviceScreenAutomationController.class).init(association);
        use(CrossDeviceScreenAutomationFooterPreferenceController.class).init(association);
        use(AssociatedDeviceProactiveAssistanceController.class).init(association);
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ASSOCIATED_DEVICE_DETAILS;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.associated_device_details_fragment;
    }
}
// LINT.ThenChange(AssociatedDeviceDetailsApiFirstScreen.kt)
