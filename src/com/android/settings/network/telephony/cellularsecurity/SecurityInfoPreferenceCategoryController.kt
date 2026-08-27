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
import android.telephony.SecurityAlgorithmUpdate
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.BulletPreference

/**
 * [BasePreferenceController] for visibility of preference categories in Security timeline page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SecurityInfoPreferenceCategoryController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey) {

    private var mPreferenceCategory: PreferenceCategory? = null
    private var mSubId = INVALID_SUBSCRIPTION_ID
    private val cellularSecurityManager = CellularSecurityManager.getInstance(context)

    private var m2GPreferenceCategory: PreferenceCategory? = null
    private var m3GPreferenceCategory: PreferenceCategory? = null
    private var m4GPreferenceCategory: PreferenceCategory? = null
    private var m5GPreferenceCategory: PreferenceCategory? = null

    private enum class Type {
        NETWORK_2G,
        NETWORK_3G,
        NETWORK_4G,
        NETWORK_5G,
    }

    override fun getAvailabilityStatus(): Int {
        return if (cellularSecurityManager.getSecurityAlgorithmUpdates(mSubId).isEmpty()) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        mPreferenceCategory = screen.findPreference(getPreferenceKey())
    }

    fun updateSecurityInfo(subId: Int) {
        mSubId = subId
        // Clear existing categories/preferences before rebuilding
        mPreferenceCategory?.removeAll()
        resetCategories()

        val securityAlgorithmList = cellularSecurityManager.getSecurityAlgorithmUpdates(mSubId)
        for (securityAlgorithm in securityAlgorithmList) {
            updateSecurityAlgorithm(securityAlgorithm)
        }
    }

    private fun resetCategories() {
        m2GPreferenceCategory = null
        m3GPreferenceCategory = null
        m4GPreferenceCategory = null
        m5GPreferenceCategory = null
    }

    private fun updateSecurityAlgorithm(securityAlgorithmUpdate: SecurityAlgorithmUpdate) {
        when (securityAlgorithmUpdate.connectionEvent) {
            SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_GSM ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_2G),
                    securityAlgorithmUpdate,
                    R.string.call_sms_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_PS_SIGNALLING_GPRS ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_2G),
                    securityAlgorithmUpdate,
                    R.string.data_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_3G ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_3G),
                    securityAlgorithmUpdate,
                    R.string.call_sms_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_PS_SIGNALLING_3G ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_3G),
                    securityAlgorithmUpdate,
                    R.string.data_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_LTE ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.data_authentication_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_LTE ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.data_transfer_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_SIP ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.call_initiation_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_SIP_SOS ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.emergency_call_initiation_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_RTP ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.call_data_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VOLTE_RTP_SOS ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_4G),
                    securityAlgorithmUpdate,
                    R.string.emergency_call_data_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_5G ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.data_authentication_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_AS_SIGNALLING_5G ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.data_transfer_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_SIP ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.call_initiation_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_SIP_SOS ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.emergency_call_initiation_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_RTP ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.call_data_encryption_title,
                )

            SecurityAlgorithmUpdate.CONNECTION_EVENT_VONR_RTP_SOS ->
                addSecurityInfoPreference(
                    getPreferenceCategory(Type.NETWORK_5G),
                    securityAlgorithmUpdate,
                    R.string.emergency_call_data_encryption_title,
                )
        }
    }

    private fun addSecurityInfoPreference(
        preferenceCategory: PreferenceCategory,
        securityAlgorithmUpdate: SecurityAlgorithmUpdate,
        titleResId: Int,
    ) {
        val encryption = mContext.getSecurityAlgorithmName(securityAlgorithmUpdate.encryption)
        val integrity = mContext.getSecurityAlgorithmName(securityAlgorithmUpdate.integrity)

        val preference =
            BulletPreference(mContext).apply {
                title = mContext.getString(titleResId)
                summary =
                    mContext.getString(
                        R.string.cellular_encryption_verification_summary,
                        encryption,
                        integrity,
                    )
                if (
                    securityAlgorithmUpdate.securityLevel ==
                        SecurityAlgorithmUpdate.SECURITY_LEVEL_INSECURE
                ) {
                    widgetLayoutResource = R.layout.preference_widget_network_warning
                }
            }

        preferenceCategory.addPreference(preference)
    }

    private fun getPreferenceCategory(networkType: Type): PreferenceCategory {
        return when (networkType) {
            Type.NETWORK_2G -> {
                m2GPreferenceCategory
                    ?: createAndAddCategory(R.string.cellular_2g_encryption_title).also {
                        m2GPreferenceCategory = it
                    }
            }

            Type.NETWORK_3G -> {
                m3GPreferenceCategory
                    ?: createAndAddCategory(R.string.cellular_3g_encryption_title).also {
                        m3GPreferenceCategory = it
                    }
            }

            Type.NETWORK_4G -> {
                m4GPreferenceCategory
                    ?: createAndAddCategory(R.string.cellular_4g_encryption_title).also {
                        m4GPreferenceCategory = it
                    }
            }

            Type.NETWORK_5G -> {
                m5GPreferenceCategory
                    ?: createAndAddCategory(R.string.cellular_5g_encryption_title).also {
                        m5GPreferenceCategory = it
                    }
            }
        }
    }

    private fun createAndAddCategory(titleResId: Int): PreferenceCategory {
        val category = PreferenceCategory(mContext).apply { title = mContext.getString(titleResId) }
        // Attaching category to mPreferenceCategory immediately ensures the sub-category gets
        // the PreferenceManager bound to it before child items are added.
        mPreferenceCategory?.addPreference(category)
        return category
    }
}
