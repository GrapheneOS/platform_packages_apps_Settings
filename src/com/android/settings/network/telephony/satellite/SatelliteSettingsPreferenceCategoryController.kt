/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.android.settings.network.telephony.satellite

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.network.telephony.TelephonyBasePreferenceController
import com.android.settings.overlay.FeatureFactory

/** Preference controller for Satellite functions in mobile network settings. */
class SatelliteSettingsPreferenceCategoryController(context: Context, key: String) :
    TelephonyBasePreferenceController(context, key) {

    private var preferenceCategory: PreferenceCategory? = null

    /** Initialize the subscription ID. */
    fun init(subId: Int) {
        mSubId = subId
    }

    override fun getAvailabilityStatus(subId: Int): Int {
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository

        if (!repository.isSatelliteHardwareSupported() ||
            !repository.isSatelliteAttachSupported(subId)) {
            return UNSUPPORTED_ON_DEVICE
        }

        return AVAILABLE
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preferenceCategory = screen.findPreference(preferenceKey) as PreferenceCategory?

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        if (!repository.isSatelliteHardwareSupported()) {
            preferenceCategory?.isVisible = false
            return
        }
        val isSupported = repository.isSatelliteAttachSupported(mSubId)
        Log.d(TAG, "displayPreference: subId=$mSubId, isSupported=$isSupported")

        preferenceCategory?.isVisible = isSupported
    }

    companion object {
        private const val TAG = "SatelliteCategoryCtrl"
    }
}
