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

package com.android.settings.security.simprotection;

import android.content.Context;
import android.security.Flags;

/**
 * Preference controller for the "Protect SIM" card preference in the Network settings.
 * The only difference in behaviour from {@code ProtectSimPreferenceController} is that
 * it checks the enableAutoSimPinUi flag.
 */
public class MobileNetworkProtectSimPreferenceController extends ProtectSimPreferenceController {
    public MobileNetworkProtectSimPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        int availabilityStatus = super.getAvailabilityStatus();

        if (availabilityStatus == AVAILABLE && !Flags.enableAutoSimPinUi()) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        return availabilityStatus;
    }
}
