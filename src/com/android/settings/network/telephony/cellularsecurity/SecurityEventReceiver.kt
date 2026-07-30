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
package com.android.settings.network.telephony.cellularsecurity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.android.internal.telephony.flags.Flags

/**
 * A BroadcastReceiver responsible for handling system-level security events.
 *
 * This receiver specifically listens for the [Intent.ACTION_BOOT_COMPLETED] broadcast to ensure
 * that the [CellularSecurityManager] is initialized and active immediately after the device
 * finishes booting.
 *
 * This is a temporary solution used to initialize CellularSecurityManager.
 */
class SecurityEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Flags.keyEnableCellularSecurityApi()) {
            return
        }
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return
        }
        CellularSecurityManager.getInstance(context)
    }
}
