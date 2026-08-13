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

package com.android.settings.wifi

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.net.NetworkTemplate
import android.os.Bundle
import android.telephony.SubscriptionManager
import android.util.Log
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.datausage.DataUsageList
import com.android.settings.datausage.DataUsageUtils
import com.android.settings.datausage.lib.DataUsageFormatter
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.metadata.PersistentPreference
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.net.DataUsageController

class WifiDataUsagePreference(context: Context) :
    PersistentPreference<String>,
    PreferenceMetadata,
    PreferenceSummaryProvider,
    PreferenceAvailabilityProvider {

    private val isAvailable: Boolean = DataUsageUtils.hasWifiRadio(context)
    private var dataUsage: String = context.getString(R.string.summary_placeholder)
    private var isEnabled: Boolean = true
    private var launchIntent: Intent? = null

    init {
        val networkTemplate = NetworkTemplate.Builder(NetworkTemplate.MATCH_WIFI).build()
        val dataUsageController = DataUsageController(context)
        val usageInfo = dataUsageController.getDataUsageInfo(networkTemplate)
        val dataUsageFormatter = DataUsageFormatter(context)
        dataUsage =
            context.getString(
                R.string.data_usage_template,
                dataUsageFormatter.formatDataUsage(usageInfo.usageLevel),
                usageInfo.period,
            )
        Log.d(TAG, "wifiDataUsage=$dataUsage")
        isEnabled = dataUsageController.getHistoricalUsageLevel(networkTemplate) > 0
        if (isEnabled) {
            val args =
                Bundle().apply {
                    putParcelable(DataUsageList.EXTRA_NETWORK_TEMPLATE, networkTemplate)
                    putInt(DataUsageList.EXTRA_SUB_ID, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
                }
            launchIntent =
                SubSettingLauncher(context)
                    .setArguments(args)
                    .setDestination(DataUsageList::class.java.name)
                    .setTitleRes(R.string.non_carrier_data_usage)
                    .setSourceMetricsCategory(SettingsEnums.PAGE_UNKNOWN)
                    .toIntent()
        }
    }

    override val key
        get() = KEY

    override val purpose: Int
        get() = R.string.non_carrier_data_usage_purpose

    override val title
        get() = R.string.non_carrier_data_usage

    override val supportsWrite = false

    override val valueType = String::class.javaObjectType

    override fun storage(context: Context): KeyValueStore = createSummaryStorage(context, key)

    override fun getSummary(context: Context): CharSequence? = dataUsage

    override val availabilityDescription = "The device must have a wifi radio."

    override fun getAvailabilityStability() = Stability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context): Boolean = isAvailable

    override fun getEnabledDescription() =
        "The device must have wifi data usage (at least one byte must have been transferred using wifi)."

    override fun getEnabledStability() = Stability.UNSTABLE

    override fun isEnabled(context: Context): Boolean = isEnabled

    override fun intent(context: Context): Intent? = launchIntent

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        private const val TAG = "WifiDataUsagePreference"
        const val KEY = "non_carrier_data_usage"
    }
}
