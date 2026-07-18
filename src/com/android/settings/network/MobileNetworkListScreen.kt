/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.android.settings.network

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.UserManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionManager.OnSubscriptionsChangedListener
import androidx.fragment.app.Fragment
import androidx.preference.Preference
import androidx.preference.Preference.OnPreferenceClickListener
import com.android.settings.R
import com.android.settings.Settings
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.network.SatelliteRepository.Companion.isSatelliteOn
import com.android.settings.network.SubscriptionUtil.getUniqueSubscriptionDisplayName
import com.android.settings.network.telephony.MobileNetworkScreen
import com.android.settings.network.telephony.SimRepository
import com.android.settings.network.telephony.SubscriptionRepository
import com.android.settings.network.telephony.euicc.EuiccRepository
import com.android.settings.restriction.PreferenceRestrictionMixin
import com.android.settings.spa.network.getAddSimIntent
import com.android.settings.spa.network.startAddSimFlow
import com.android.settings.spa.network.startSatelliteWarningDialogFlow
import com.android.settings.utils.makeLaunchIntent
import com.android.settingslib.RestrictedPreference
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.metadata.CatalystFlagProviderFactory
import com.android.settingslib.metadata.METADATA_IN_UI
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.preference.PreferenceBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
@ProvidePreferenceScreen(MobileNetworkListScreen.KEY)
open class MobileNetworkListScreen(context: Context) :
    PreferenceScreenMixin,
    PreferenceBinding,
    PreferenceAvailabilityProvider,
    PreferenceSummaryProvider,
    PreferenceLifecycleProvider,
    PreferenceRestrictionMixin,
    OnPreferenceClickListener {
    override fun tags(context: Context) = arrayOf(APP_FUNCTION_MOBILE_DATA)


    private var subscriptionInfoList: List<SubscriptionInfo>? = null
    private var onSubscriptionsChangedListener: OnSubscriptionsChangedListener? = null

    override val key: String
        get() = KEY

    // TODO(b/462618020) Catalyst-purpose: replace default purpose with 2 line description
    override val purpose: Int
        get() = R.string.mobile_network_list_purpose

    override val title: Int
        get() = R.string.provider_network_settings_title

    override val icon: Int
        get() = R.drawable.ic_sim_card

    override val keywords: Int
        get() = R.string.keywords_more_mobile_networks

    override fun intent(context: Context) = getAddSimIntent()

    override fun getMetricsCategory() = SettingsEnums.MOBILE_NETWORK_LIST

    override fun getSummary(context: Context): CharSequence? {
        val list = getSelectableSubscriptionInfoList(context)
        return when {
            list.isNotEmpty() ->
                list
                    .map { getUniqueSubscriptionDisplayName(it, context).toString() }
                    .distinct()
                    .joinToString(", ")
            EuiccRepository(context).showEuiccSettings() ->
                context.getString(R.string.mobile_network_summary_add_a_network)
            else -> null
        }
    }

    override fun getLaunchIntent(context: Context, metadata: PreferenceMetadata?) =
        makeLaunchIntent(context, Settings.MobileNetworkListActivity::class.java, metadata?.key)

    override val availabilityDescription =
        "The device must support showing mobile network list in Settings."

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context) = SimRepository(context).showMobileNetworkPageEntrance()

    override fun isEnabled(context: Context) =
        super<PreferenceRestrictionMixin>.isEnabled(context) &&
            (getSelectableSubscriptionInfoList(context).isNotEmpty() ||
                EuiccRepository(context).showEuiccSettings())

    private fun getSelectableSubscriptionInfoList(context: Context): List<SubscriptionInfo> =
        subscriptionInfoList
            ?: SubscriptionRepository(context).getSelectableSubscriptionInfoList().also {
                subscriptionInfoList = it
            }

    override val restrictionKeys
        get() = arrayOf(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS)

    override val useAdminDisabledSummary
        get() = true

    override val highlightMenuKey
        get() = R.string.menu_key_network

    override fun createWidget(context: Context) = RestrictedPreference(context)

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        preference.onPreferenceClickListener = this
    }

    override fun onPreferenceClick(preference: Preference): Boolean {
        val summary = preference.summary ?: return true // no-op
        val context = preference.context
        if (summary == context.getString(R.string.mobile_network_summary_add_a_network)) {
            if (isSatelliteOn(context, 3000)) {
                startSatelliteWarningDialogFlow(context) // start intent
            } else {
                startAddSimFlow(context) // start intent
            }
            return true
        }
        return false // start fragment
    }

    override fun onCreate(context: PreferenceLifecycleContext) {
        if (isEntryPoint(context)) {
            val executor = HandlerExecutor.main
            context.getSystemService(SubscriptionManager::class.java)?.let {
                val listener =
                    object : OnSubscriptionsChangedListener() {
                        override fun onSubscriptionsChanged() {
                            subscriptionInfoList = null // invalid cache
                            context.notifyPreferenceChange(KEY)
                        }
                    }
                it.addOnSubscriptionsChangedListener(executor, listener)
                onSubscriptionsChangedListener = listener
            }
        }
    }

    override fun onDestroy(context: PreferenceLifecycleContext) {
        if (isEntryPoint(context)) {
            context.getSystemService(SubscriptionManager::class.java)?.apply {
                onSubscriptionsChangedListener?.let { removeOnSubscriptionsChangedListener(it) }
            }
        }
    }

    override fun hasCompleteHierarchy() = false

    override fun fragmentClass(): Class<out Fragment>? = MobileNetworkListFragment::class.java

    // Please refer to this link (https://b.corp.google.com/issues/419310279#comment11).
    // This hierarchical UI won't be shown while the MobileNetworkListFragment finished.
    // Keep it for the external apps may retrieve it through the Setting Graph.
    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            +MobileDataPreference()
            addAsync(coroutineScope, Dispatchers.Default) {
                if (CatalystFlagProviderFactory.catalystUseKeyParameters()) {
                    MobileNetworkScreen.keyParameters(context).collect {
                        +(MobileNetworkScreen.KEY withParameters it)
                    }
                } else {
                    MobileNetworkScreen.parameters(context).collect {
                        +(MobileNetworkScreen.KEY args it)
                    }
                }
            }
            +SimCallsPreference() order +130
            +SimSmsPreference() order +140
            +SimMobileDataPreference() order +150
        }

    class MobileNetworkListScreenPreference(
        private val screenMetadata : MobileNetworkListScreen
    ) : PreferenceMetadata, PreferenceSummaryProvider, PreferenceAvailabilityProvider {
        override val key : String
            get() = "mobile_network_list_preference"

        override val purpose : Int
            get() = screenMetadata.purpose

        override fun tags(context: Context) = arrayOf(METADATA_IN_UI)

        override val indexable = false

        override fun isEnabled(context: Context) : Boolean = screenMetadata.isEnabled(context)

        override fun getSummary(context: Context) : CharSequence? = screenMetadata.getSummary(context)

        override val availabilityDescription = screenMetadata.availabilityDescription

        override fun getAvailabilityStability() = screenMetadata.getAvailabilityStability()

        override fun isAvailable(context: Context) : Boolean = screenMetadata.isAvailable(context)
    }

    companion object {
        const val KEY = "scr_mobile_network_list"
    }
}
