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
import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.widget.LayoutPreference;

/** This class adds a header for an associated device with a heading and icon. */
public class AssociatedDeviceDetailsHeaderController extends BasePreferenceController {

    private static final String KEY_ASSOCIATED_DEVICE_DETAILS_HEADER =
            "associated_device_details_header";

    @Nullable
    private AssociationInfo mAssociationInfo;

    public AssociatedDeviceDetailsHeaderController(@NonNull Context context) {
        super(context, KEY_ASSOCIATED_DEVICE_DETAILS_HEADER);
    }

    /** One-time initialization when the controller is first created. */
    void init(@NonNull AssociationInfo associationInfo) {
        mAssociationInfo = associationInfo;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        LayoutPreference headerPreference = screen.findPreference(getPreferenceKey());
        if (headerPreference != null) {
            View view = headerPreference.findViewById(R.id.entity_header);
            TextView titleView = view.findViewById(R.id.entity_header_title);
            ImageView iconView = headerPreference.findViewById(R.id.entity_header_icon);

            if (mAssociationInfo != null) {
                CharSequence displayName = mAssociationInfo.getDisplayName();
                String deviceProfile = mAssociationInfo.getDeviceProfile();
                if (displayName == null && mAssociationInfo.getDeviceMacAddress() != null) {
                    titleView.setText(mAssociationInfo.getDeviceMacAddress().toString());
                } else {
                    titleView.setText(displayName);
                }

                iconView.setImageResource(AssociatedDeviceUtil.getIcon(deviceProfile));
            }
        }
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }
}
