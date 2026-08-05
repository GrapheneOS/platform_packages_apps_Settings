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
import android.companion.AssociationRequest;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;

/**
 * Utility class for an associated device.
 */
public final class AssociatedDeviceUtil {
    private static final String TAG = "AssociatedDeviceUtil";

    private AssociatedDeviceUtil() {}

    /**
     * Returns the icon for the given device profile.
     *
     * @param deviceProfile The device profile to get the icon for.
     * @return The drawable resource ID for the icon.
     */
    @DrawableRes
    public static int getIcon(@Nullable String deviceProfile) {
        if (deviceProfile == null) {
            return R.drawable.ic_devices_other;
        }

        return switch (deviceProfile) {
            case AssociationRequest.DEVICE_PROFILE_WATCH -> R.drawable.ic_watch;
            case AssociationRequest.DEVICE_PROFILE_GLASSES -> R.drawable.ic_glasses;
            case AssociationRequest.DEVICE_PROFILE_FITNESS_TRACKER -> R.drawable.ic_fitness_tracker;
            case AssociationRequest.DEVICE_PROFILE_MEDICAL -> R.drawable.ic_medical;
            default -> R.drawable.ic_devices_other;
        };
    }

    /**
     * Returns application's label based on the package name.
     */
    @NonNull
    public static CharSequence getAppLabel(
            @NonNull PackageManager packageManager, @NonNull String packageName) {
        try {
            return packageManager.getApplicationInfo(packageName, 0).loadSafeLabel(
                    packageManager,
                    PackageItemInfo.MAX_SAFE_LABEL_LENGTH,
                    TextUtils.SAFE_STRING_FLAG_TRIM
                            | TextUtils.SAFE_STRING_FLAG_FIRST_LINE);
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "Package Not Found", e);
            return "";
        }
    }

    /**
     * Adds a trust type to the array of current trust types if not already present.
     */
    @NonNull
    public static int[] addTrustType(@Nullable int[] currentTypes, int typeToAdd) {
        if (currentTypes == null) {
            return new int[]{typeToAdd};
        }
        for (int t : currentTypes) {
            if (t == typeToAdd) {
                return currentTypes;
            }
        }
        int[] newTypes = new int[currentTypes.length + 1];
        System.arraycopy(currentTypes, 0, newTypes, 0, currentTypes.length);
        newTypes[currentTypes.length] = typeToAdd;
        return newTypes;
    }

    /**
     * Removes a trust type from the array of current trust types.
     */
    @NonNull
    public static int[] removeTrustType(@Nullable int[] currentTypes, int typeToRemove) {
        if (currentTypes == null) {
            return new int[0];
        }
        int count = 0;
        for (int t : currentTypes) {
            if (t == typeToRemove) {
                count++;
            }
        }
        if (count == 0) {
            return currentTypes;
        }
        int[] newTypes = new int[currentTypes.length - count];
        int index = 0;
        for (int t : currentTypes) {
            if (t != typeToRemove) {
                newTypes[index++] = t;
            }
        }
        return newTypes;
    }

    /**
     * Checks if the association's requested trust types contains the target trust type.
     */
    public static boolean hasRequestedTrustType(
            @Nullable AssociationInfo associationInfo, int targetType) {
        if (associationInfo == null) {
            return false;
        }
        int[] requestedTypes = associationInfo.getRequestedTrustTypes();
        if (requestedTypes != null) {
            for (int t : requestedTypes) {
                if (t == targetType) {
                    return true;
                }
            }
        }
        return false;
    }
}
