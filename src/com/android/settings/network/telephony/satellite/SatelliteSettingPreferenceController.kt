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
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_HYBRID
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL
import android.telephony.SubscriptionManager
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
import com.android.settings.SettingsActivity
import com.android.settings.flags.Flags
import com.android.settings.network.SatelliteRepository
import com.android.settings.network.telephony.MobileNetworkSettingsSearchIndex.MobileNetworkSettingsSearchItem
import com.android.settings.network.telephony.MobileNetworkSettingsSearchIndex.MobileNetworkSettingsSearchResult
import com.android.settings.network.telephony.TelephonyBasePreferenceController
import com.android.settings.network.telephony.satellite.quicksettings.SatelliteUtils
import com.android.settings.overlay.FeatureFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Preference controller for "Satellite connectivity" */
class SatelliteSettingPreferenceController
@JvmOverloads
constructor(
    context: Context,
    key: String,
    private val satelliteRepository: SatelliteRepository = SatelliteRepository(context),
) : TelephonyBasePreferenceController(context, key), Preference.OnPreferenceChangeListener, DefaultLifecycleObserver {

    private var preference: SatellitePreference? = null
    private var satelliteToggleClient: SatelliteToggleClient? = null

    private var carrierRoamingNtnConnectedType = CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
    private var isSatelliteEnabled = false
    private var isSatelliteEnabledOrBeingEnabled = false
    private var viewScope: CoroutineScope? = null

    private val satelliteModemStateCallback = SatelliteModemStateCallback { state ->
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        isSatelliteEnabledOrBeingEnabled = repository.isSatelliteEnabledOrBeingEnabled(state)
        Log.d(TAG, "satelliteModemStateCallback: state=$state, isSatelliteEnabledOrBeingEnabled=$isSatelliteEnabledOrBeingEnabled")
        updateSwitchEnablement()
    }

    @VisibleForTesting
    constructor(
        context: Context,
        key: String,
        client: SatelliteToggleClient,
        satelliteRepository: SatelliteRepository = SatelliteRepository(context),
    ) : this(context, key, satelliteRepository) {
        satelliteToggleClient = client
    }

    /**
     * Set subId for Satellite Settings page.
     *
     * @param subId subscription ID.
     */
    fun initialize(subId: Int) {
        Log.d(TAG, "initialize(), subId= $subId")
        this.mSubId = subId
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        carrierRoamingNtnConnectedType = repository.getSatelliteNtnConnectType(mSubId)

        if (satelliteToggleClient == null) {
            satelliteToggleClient = SatelliteToggleClientImpl(mContext, subId)
        }
    }

    override fun onViewCreated(viewLifecycleOwner: LifecycleOwner) {
        if (mSubId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return
        }

        viewScope = viewLifecycleOwner.lifecycleScope
    }

    override fun onStart(owner: LifecycleOwner) {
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

    override fun getAvailabilityStatus(subId: Int): Int {
        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        val isHardwareSupported = repository.isSatelliteHardwareSupported()
        val isCarrierSupported = repository.isSatelliteAttachSupported(subId)
        Log.d(TAG, "getAvailabilityStatus: subId=$subId, isHardwareSupported=$isHardwareSupported," +
          " isCarrierSupported=$isCarrierSupported")

        if (!isHardwareSupported || !isCarrierSupported) {
            return UNSUPPORTED_ON_DEVICE
        }

        return if (SubscriptionManager.isValidSubscriptionId(subId)) AVAILABLE
        else CONDITIONALLY_UNAVAILABLE
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference<SatellitePreference>(preferenceKey)

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        val isEntitled = repository.isSatelliteEntitlementSupported(mSubId)
        val isSupported = repository.isSatelliteAttachSupported(mSubId)
        val isEligible = SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, mSubId)
        carrierRoamingNtnConnectedType = repository.getSatelliteNtnConnectType(mSubId)

        Log.d(TAG, "displayPreference: subId=$mSubId, isEntitled=$isEntitled, " +
            "isSupported=$isSupported, connectType=$carrierRoamingNtnConnectedType, " +
            "isEligible=$isEligible")

        preference?.isVisible = isSupported

        val isSwitchVisible =
            Flags.enableSatelliteToggle() &&
                repository.isSatelliteConnectivityUiEnabled() &&
                isSupported &&
                isEligible &&
                (carrierRoamingNtnConnectedType == CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC ||
                    carrierRoamingNtnConnectedType == CARRIER_ROAMING_NTN_CONNECT_HYBRID)

        preference?.setSwitchVisibility(isSwitchVisible)

        if (isSupported) {
            val needsEntitlement = carrierRoamingNtnConnectedType != CARRIER_ROAMING_NTN_CONNECT_MANUAL
            if (needsEntitlement && !isEntitled) {
                preference?.setSummary(R.string.satellite_setting_summary_without_entitlement)
            } else {
                val isSatelliteEligible =
                    SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, mSubId)
                preference?.setSummary(
                    if (isSatelliteEligible) R.string.satellite_setting_enabled_summary
                    else R.string.satellite_setting_disabled_summary
                )
            }
        }

        preference?.onPreferenceChangeListener = this
        preference?.isChecked = isSatelliteEnabled

        if (isSupported) {
            preference?.forceRefresh()
        }
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)

        val repository =
            FeatureFactory.featureFactory.telephonyFeatureProvider.satelliteSettingsRepository
        val isEntitled = repository.isSatelliteEntitlementSupported(mSubId)
        val isSupported = repository.isSatelliteAttachSupported(mSubId)
        val isEligible = SatelliteCarrierSettingUtils.isSatelliteAccountEligible(mContext, mSubId)
        carrierRoamingNtnConnectedType = repository.getSatelliteNtnConnectType(mSubId)

        val isSwitchVisible =
            Flags.enableSatelliteToggle() &&
                repository.isSatelliteConnectivityUiEnabled() &&
                isSupported &&
                isEligible &&
                (carrierRoamingNtnConnectedType == CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC ||
                    carrierRoamingNtnConnectedType == CARRIER_ROAMING_NTN_CONNECT_HYBRID)

        (preference as? SatellitePreference)?.setSwitchVisibility(isSwitchVisible)

        if (isSupported) {
            val needsEntitlement = carrierRoamingNtnConnectedType != CARRIER_ROAMING_NTN_CONNECT_MANUAL
            if (needsEntitlement && !isEntitled) {
                preference.summary =
                    mContext.getString(R.string.satellite_setting_summary_without_entitlement)
            } else {
                Log.d(TAG, "updateState: subId=$mSubId, isEntitled=true, isEligible=$isEligible")
                preference.summary = mContext.getString(
                    if (isEligible) R.string.satellite_setting_enabled_summary
                    else R.string.satellite_setting_disabled_summary
                )
            }
        }

        if (SatelliteUtils.isLteBasedNtnSupported(mSubId)) {
            requestIsEnabled()
        }
    }

    /**
     * This method is called when the user toggles the switch. Toggle switch behavior should match
     * SatelliteSettingMainSwitchController
     */
    override fun onPreferenceChange(pref: Preference, newValue: Any): Boolean {
        val scope = viewScope ?: return false

        if (pref !is SatellitePreference) return false
        val isChecked = newValue as Boolean
        Log.d(TAG, "onPreferenceChange: User toggled Satellite to $isChecked for subId=$mSubId")

        isSatelliteEnabled = isChecked
        pref.setSwitchEnabled(false)

        scope.launch {
            val success =
                satelliteToggleClient?.requestEnabled(isChecked, carrierRoamingNtnConnectedType)
                    ?: false

            updateSwitchEnablement()
            Log.d(TAG, "onPreferenceChange: framework requestEnabled($isChecked) result: $success")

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
            pref.isChecked = isSatelliteEnabled
        }
        return true
    }

    private fun requestIsEnabled() {
        val client = satelliteToggleClient ?: return

        viewScope?.launch {
            val isEnabled = client.requestIsEnabled(carrierRoamingNtnConnectedType)
            if (isEnabled != null) {
                isSatelliteEnabled = isEnabled
                preference?.let { satPref ->
                    // Only update the UI if the state is actually different.
                    // This breaks the notifyChanged() -> updateState() echo loop!
                    if (satPref.isChecked != isSatelliteEnabled) {
                        satPref.isChecked = isSatelliteEnabled
                    }
                    updateSwitchEnablement()
                }
                Log.d(TAG, "Current satellite state for subId $mSubId: $isSatelliteEnabled")
            } else {
                Log.e(TAG, "Failed to request enabled state for subId $mSubId")
            }
        }
    }

    private fun updateSwitchEnablement() {
        if (isSatelliteEnabledOrBeingEnabled) {
            preference?.setSwitchEnabled(false)
        } else {
            preference?.setSwitchEnabled(true)
        }
    }

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preferenceKey == preference.key) {
            // This activity runs in phone process, we must use intent to start
            val intent =
                Intent(Settings.ACTION_SATELLITE_SETTING).setPackage(mContext.getPackageName())
            // This will setup the Home and Search affordance
            intent.putExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_AS_SUBSETTING, true)
            intent.putExtra(SatelliteSetting.SUB_ID, mSubId)
            mContext.startActivity(intent)
            return true
        }

        return false
    }

    companion object {
        const val TAG = "SatelliteSettingPreferenceController"

        class SatelliteConnectivitySearchItem(private val context: Context) :
            MobileNetworkSettingsSearchItem {
            private fun isAvailable(subId: Int): Boolean = runBlocking {
                val repository =
                    FeatureFactory.featureFactory.telephonyFeatureProvider
                        .satelliteSettingsRepository

                if (!repository.isSatelliteHardwareSupported() ||
                    !repository.isSatelliteAttachSupported(subId)) {
                    return@runBlocking false
                }

                val carrierRoamingNtnConnectedType = repository.getSatelliteNtnConnectType(subId)
                var available = false
                when (carrierRoamingNtnConnectedType) {
                    CARRIER_ROAMING_NTN_CONNECT_MANUAL -> {
                        val satelliteRepository = SatelliteRepository(context)
                        available =
                            satelliteRepository.requestIsSupportedFlow().first() &&
                                satelliteRepository
                                    .carrierRoamingNtnAvailableServicesChangedFlow(subId)
                                    .first()
                    }

                    CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC -> {
                        available = true
                    }

                    CARRIER_ROAMING_NTN_CONNECT_HYBRID -> {
                        if (
                            SatelliteCarrierSettingUtils.isSatelliteAccountEligible(
                                context,
                                subId,
                            )
                        ) {
                            available = true
                        } else {
                            val satelliteRepository = SatelliteRepository(context)
                            available =
                                satelliteRepository.requestIsSupportedFlow().first() &&
                                    satelliteRepository
                                        .carrierRoamingNtnAvailableServicesChangedFlow(subId)
                                        .first()
                        }
                    }
                }
                available
            }

            override fun getSearchResult(subId: Int): MobileNetworkSettingsSearchResult? {
                if (!isAvailable(subId)) return null
                return MobileNetworkSettingsSearchResult(
                    key = "telephony_satellite_setting_key",
                    title = context.getString(R.string.title_satellite_setting_connectivity),
                )
            }
        }
    }
}
