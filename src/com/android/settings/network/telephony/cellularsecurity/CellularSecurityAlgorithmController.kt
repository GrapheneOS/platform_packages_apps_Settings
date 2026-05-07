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

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.android.settings.core.BasePreferenceController
import com.android.settings.network.telephony.MobileNetworkUtils

/**
 * [BasePreferenceController] for visibility of Timeline/Information on Cellular Security settings
 * page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class CellularSecurityAlgorithmController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey) {

    private var telephonyManager: TelephonyManager? =
        mContext.getSystemService(TelephonyManager::class.java)

    override fun getAvailabilityStatus(): Int {
        if (telephonyManager == null) {
            Log.w(LOG_TAG, "Telephony manager not yet initialized")
            telephonyManager = mContext.getSystemService(TelephonyManager::class.java)
        }
        return if (
            MobileNetworkUtils.isCellularSecurityAlgorithmSupported(mContext, telephonyManager!!)
        ) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    companion object {
        private const val LOG_TAG = "CellularSecurityAlgorithmController"
    }
}
