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

package com.android.settings.biometrics.face;

import android.content.Context;


/**
 * Preference controller that controls whether unlocking directly to home.
 */
public class BiometricLockscreenBypassPreferenceController extends
        FaceSettingsLockscreenBypassPreferenceController {
    public BiometricLockscreenBypassPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        android.os.UserManager userManager =
                mContext.getSystemService(android.os.UserManager.class);
        if (userManager != null && userManager.isManagedProfile(getUserId())) {
            return UNSUPPORTED_ON_DEVICE;
        }
        android.hardware.face.FaceManager faceManager =
                mContext.getSystemService(android.hardware.face.FaceManager.class);
        if (faceManager != null && faceManager.isHardwareDetected()) {
            return faceManager.hasEnrolledTemplates(getUserId())
                    ? AVAILABLE : DISABLED_DEPENDENT_SETTING;
        } else {
            return UNSUPPORTED_ON_DEVICE;
        }
    }
}
