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

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.View
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.network.telephony.MobileNetworkUtils
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.utils.getSubId
import com.android.settingslib.search.SearchIndexable

/**
 * This fragment specifies the security encryption details associated with each network type within
 * the cellular network.
 */
@SearchIndexable(forTarget = SearchIndexable.ALL and SearchIndexable.ARC.inv())
class SecurityInformationFragment : DashboardFragment() {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val defaultSubId = MobileNetworkUtils.getSearchableSubscriptionId(getContext())
        val subId = arguments?.getSubId(Settings.EXTRA_SUB_ID, defaultSubId) ?: defaultSubId
        use(SecurityInfoZeroStatePreferenceController::class.java).updateVisibility(subId)
        use(SecurityInfoScreenPreferenceController::class.java)
            .setSimName(arguments?.getString(CARRIER_DISPLAY_NAME, "") ?: "")
        use(SecurityInfoPreferenceCategoryController::class.java).updateSecurityInfo(subId)
    }

    override fun getPreferenceScreenResId(): Int {
        return R.xml.security_information
    }

    override fun getLogTag(): String {
        return TAG
    }

    override fun getMetricsCategory(): Int {
        return SettingsEnums.SECURITY_INFORMATION
    }

    companion object {
        private val TAG = "SecurityInformationFragment"
        @JvmField val CARRIER_DISPLAY_NAME: String = "carrierDisplayName"

        /** For Search. */
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.security_information) {
                protected override fun isPageSearchEnabled(context: Context): Boolean {
                    return MobileNetworkUtils.isCellularSecurityAlgorithmSupported(
                        context,
                        context.getSystemService(TelephonyManager::class.java),
                    )
                }
            }
    }
}
