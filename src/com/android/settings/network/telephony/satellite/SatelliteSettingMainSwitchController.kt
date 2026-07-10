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

package com.android.settings.network.telephony.satellite

import android.content.Context
import android.content.pm.PackageManager
import android.os.PersistableBundle
import android.telephony.CarrierConfigManager
import android.telephony.SubscriptionManager
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteModemStateCallback
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.internal.annotations.VisibleForTesting
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.network.telephony.TelephonyTogglePreferenceController
import com.android.settings.network.telephony.satellite.quicksettings.SatelliteUtils
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.widget.MainSwitchPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Controller for the main switch on the satellite settings screen. */
class SatelliteSettingMainSwitchController(context: Context, key: String) :
    TelephonyTogglePreferenceController(context, key), DefaultLifecycleObserver {

    private var switchPreference: MainSwitchPreference? = null
    private var satelliteToggleClient: SatelliteToggleClient? = null
    private var isSatelliteEnabled = false
    private var isSatelliteEnabledOrBeingEnabled = false
    private var connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
    private var viewScope: CoroutineScope? = null

    private val satelliteModemStateCallback = SatelliteModemStateCallback { state ->
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        isSatelliteEnabledOrBeingEnabled = repository.isSatelliteEnabledOrBeingEnabled(state)
        Log.d(TAG, "satelliteModemStateCallback: state=$state, isSatelliteEnabledOrBeingEnabled=$isSatelliteEnabledOrBeingEnabled")
        updateSwitchEnablement()
    }

    @VisibleForTesting
    constructor(context: Context, key: String, client: SatelliteToggleClient) : this(context, key) {
        satelliteToggleClient = client
    }

    override fun onStart(owner: LifecycleOwner) {
        viewScope = owner.lifecycleScope
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        repository.registerForModemStateChanged(mContext.mainExecutor, satelliteModemStateCallback)
    }

    override fun onStop(owner: LifecycleOwner) {
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        repository.unregisterForModemStateChanged(satelliteModemStateCallback)
        super.onStop(owner)
    }

    fun init(subId: Int, satelliteManager: SatelliteManager?) {
        mSubId = subId
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        connectType = repository.getSatelliteNtnConnectType(mSubId)
        if (satelliteToggleClient == null) {
            satelliteToggleClient = SatelliteToggleClientImpl(mContext, mSubId)
        }
    }

    override fun getAvailabilityStatus(subId: Int): Int {
        if (!Flags.enableSatelliteToggle()) {
            return CONDITIONALLY_UNAVAILABLE
        }

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository

        val isUiEnabled = repository.isSatelliteConnectivityUiEnabled()
        val isCarrierSupported = repository.isSatelliteAttachSupported(subId)

        Log.d(
            TAG,
            "getAvailabilityStatus: subId=$subId, " +
              "isUiEnabled=$isUiEnabled, isCarrierSupported=$isCarrierSupported")

        if (!isUiEnabled || !isCarrierSupported) {
            return UNSUPPORTED_ON_DEVICE
        }

        val isLteSupported = SatelliteUtils.isLteBasedNtnSupported(subId)
        Log.d(TAG, "getAvailabilityStatus: subId=$subId, isLteSupported=$isLteSupported")

        val isEligible = SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, subId)
        if (!isEligible) {
            return CONDITIONALLY_UNAVAILABLE
        }

        // Only display the toggle if LTE NTN is supported.
        return if (isLteSupported) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        switchPreference = screen.findPreference(preferenceKey)

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        val isSupported = repository.isSatelliteConnectivityUiEnabled() && repository.isSatelliteAttachSupported(mSubId)
        val isEligible = SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, mSubId)
        val isManual = connectType == CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL
        Log.d(TAG, "displayPreference: subId=$mSubId, supported=$isSupported, eligible=$isEligible, manual=$isManual")

        // Hide the toggle if the user is unsupported, ineligible, or in manual mode.
        if (!isSupported || !isEligible || isManual) {
            switchPreference?.isVisible = false
        }
    }

    override fun isChecked(): Boolean {
        return isSatelliteEnabled
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        val scope = viewScope ?: return false
        Log.d(TAG, "setChecked: User toggled switch to $isChecked for subId=$mSubId")

        isSatelliteEnabled = isChecked
        switchPreference?.isEnabled = false

        scope.launch {
            val success = satelliteToggleClient?.requestEnabled(isChecked, connectType) ?: false
            Log.d(TAG, "setChecked: framework requestEnabled($isChecked) result: $success")

            updateSwitchEnablement()

            if (!success) {
                Log.e(TAG, "Failed to set enabled=$isChecked")

                isSatelliteEnabled = !isChecked
                Toast.makeText(
                        mContext.applicationContext,
                        R.string.satellite_toggle_error,
                        Toast.LENGTH_SHORT,
                    )
                    .show()
            } else {
                Log.d(TAG, "Successfully set satellite enabled state to $isChecked")
                isSatelliteEnabled = isChecked
            }
            switchPreference?.isChecked = isSatelliteEnabled
        }
        return true
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        val isSupported = repository.isSatelliteConnectivityUiEnabled() && repository.isSatelliteAttachSupported(mSubId)
        val isEligible = SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, mSubId)
        val isManual = connectType == CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL
        Log.d(TAG, "updateState: subId=$mSubId, supported=$isSupported, eligible=$isEligible, manual=$isManual")

        // Force visibility off for the toggle if unsupported, ineligible, or in manual mode.
        if (!isSupported || !isEligible || isManual) {
            preference.isVisible = false
            switchPreference?.isVisible = false
        }

        if (SatelliteUtils.isLteBasedNtnSupported(mSubId)) {
            requestIsEnabled()
        }
    }

    private fun requestIsEnabled() {
        val client = satelliteToggleClient ?: return

        viewScope?.launch {
            val isEnabled = client.requestIsEnabled(connectType)
            if (isEnabled != null) {
                isSatelliteEnabled = isEnabled
                switchPreference?.let {
                    // Only update the UI if the state is actually different.
                    // This breaks the notifyChanged() -> updateState() echo loop!
                    if (it.isChecked != isSatelliteEnabled) {
                        it.isChecked = isSatelliteEnabled
                    }
                    updateSwitchEnablement()
                }
                Log.d(TAG, "Current satellite state for subId $mSubId: $isSatelliteEnabled")
            } else {
                Log.e(TAG, "Failed to request enabled state for subId $mSubId")
                // We keep the switch enabled to allow the user to try toggling it again (manual
                // retry)
            }
        }
    }

    private fun updateSwitchEnablement() {
        if (isSatelliteEnabledOrBeingEnabled || mIsAirplaneModeOn) {
            switchPreference?.isEnabled = false
        } else {
            switchPreference?.isEnabled = true
        }
    }

    override fun notifyAirplaneModeChanged(isAirplaneModeOn: Boolean) {
        super.notifyAirplaneModeChanged(isAirplaneModeOn)
        updateSwitchEnablement()
    }

    companion object {
        private const val TAG = "SatelliteSettingMainSwitchController"
    }
}
