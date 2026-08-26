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

package com.android.settings.development;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.android.settingslib.utils.ThreadUtils;

/** Seeds the VerboseVendorLoggingStateChanged atom with the persisted state on boot. */
public class VerboseVendorLoggingBootReceiver extends BroadcastReceiver {

    @SuppressWarnings("FutureReturnValueIgnored")
    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        // Guard: Only run for the primary/system user to prevent duplicate
        // atoms from Work Profiles or secondary users.
        if (context.getUser() != null && !context.getUser().isSystem()) {
            return;
        }

        final PendingResult pendingResult = goAsync();
        ThreadUtils.postOnBackgroundThread(() -> {
            try {
                createPreferenceController(context).syncStateOnBoot();
            } finally {
                if (pendingResult != null) {
                    pendingResult.finish();
                }
            }
        });
    }

    @VisibleForTesting
    EnableVerboseVendorLoggingPreferenceController createPreferenceController(Context context) {
        return new EnableVerboseVendorLoggingPreferenceController(context);
    }
}
