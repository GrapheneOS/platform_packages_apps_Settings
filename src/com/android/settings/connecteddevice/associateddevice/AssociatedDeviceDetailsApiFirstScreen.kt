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

package com.android.settings.connecteddevice.associateddevice

import android.companion.AssociationInfo
import android.companion.CompanionDeviceManager
import android.companion.Flags
import android.content.Context
import android.util.Log
import com.android.settings.R
import com.android.settings.api.asSettings
import com.android.settings.flags.Flags as SettingsFlags
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.unsafe

// LINT.IfChange
/** API-first definition for the Associated Device Details screen. */
@ProvidePreferenceScreen(AssociatedDeviceDetailsApiFirstScreen.KEY, parameterized = true)
class AssociatedDeviceDetailsApiFirstScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.CONNECTED_DEVICES,
        fragment = AssociatedDeviceDetailsFragment::class,
        purpose = R.string.associated_device_details_screen_purpose,
    ) {
    init {
        flag { Flags.trustPairing() && SettingsFlags.catalystMigration26q4() }

        parameters {
            parameter(
                name = PARAM_ASSOCIATION_ID,
                purpose = R.string.associated_device_id_parameter_purpose,
                required = true,
                type = AssociationIdType,
            )
            prepareScreenExtras { extras ->
                val associationId = parameters.getTyped<Int>(PARAM_ASSOCIATION_ID)
                if (associationId != null) {
                    extras.putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, associationId)
                }
            }
        }

        preference(
            key = KEY_TRUST_SCREEN_AUTOMATION,
            type = AnyBoolean,
            purpose = R.string.associated_device_screen_automation_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)
            precondition(R.string.associated_device_screen_automation_preconditions) {
                val context = apiContext.asSettings().context
                val associationId = parameters.getTyped<Int>(PARAM_ASSOCIATION_ID)
                val association =
                    if (associationId != null) getAssociation(context, associationId) else null
                if (
                    AssociatedDeviceUtil.hasRequestedTrustType(
                        association,
                        CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
                    )
                ) {
                    Allowed
                } else {
                    HardwareUnsupported(R.string.associated_device_screen_automation_unsupported)
                }
            }
            get {
                execute {
                    val context = apiContext.asSettings().context
                    val associationId =
                        parameters.getTyped<Int>(PARAM_ASSOCIATION_ID) ?: return@execute false
                    val association = getAssociation(context, associationId) ?: return@execute false
                    association.trustTypes?.contains(
                        CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION
                    ) ?: false
                }
            }
            set {
                execute { value ->
                    val context = apiContext.asSettings().context
                    val associationId =
                        parameters.getTyped<Int>(PARAM_ASSOCIATION_ID) ?: return@execute
                    val cdm =
                        context.getSystemService(CompanionDeviceManager::class.java)
                            ?: return@execute
                    val association = getAssociation(context, associationId) ?: return@execute
                    val newTypes =
                        if (value) {
                            AssociatedDeviceUtil.addTrustType(
                                association.trustTypes,
                                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
                            )
                        } else {
                            AssociatedDeviceUtil.removeTrustType(
                                association.trustTypes,
                                CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
                            )
                        }
                    val newAssociation =
                        AssociationInfo.Builder(association).setTrustTypes(newTypes).build()
                    try {
                        cdm.updateAssociation(newAssociation)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Failed to update association trust types", e)
                    }
                }
            }
        }

        preference(
            key = KEY_TRUST_PROACTIVE_ASSISTANCE,
            type = AnyBoolean,
            purpose = R.string.associated_device_proactive_assistance_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)
            precondition(R.string.associated_device_proactive_assistance_preconditions) {
                val context = apiContext.asSettings().context
                val associationId = parameters.getTyped<Int>(PARAM_ASSOCIATION_ID)
                val association =
                    if (associationId != null) getAssociation(context, associationId) else null
                if (
                    AssociatedDeviceUtil.hasRequestedTrustType(
                        association,
                        CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE,
                    )
                ) {
                    Allowed
                } else {
                    HardwareUnsupported(R.string.associated_device_proactive_assistance_unsupported)
                }
            }
            get {
                execute {
                    val context = apiContext.asSettings().context
                    val associationId =
                        parameters.getTyped<Int>(PARAM_ASSOCIATION_ID) ?: return@execute false
                    val association = getAssociation(context, associationId) ?: return@execute false
                    association.trustTypes?.contains(
                        CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
                    ) ?: false
                }
            }
            set {
                execute { value ->
                    val context = apiContext.asSettings().context
                    val associationId =
                        parameters.getTyped<Int>(PARAM_ASSOCIATION_ID) ?: return@execute
                    val cdm =
                        context.getSystemService(CompanionDeviceManager::class.java)
                            ?: return@execute
                    val association = getAssociation(context, associationId) ?: return@execute
                    val newTypes =
                        if (value) {
                            AssociatedDeviceUtil.addTrustType(
                                association.trustTypes,
                                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE,
                            )
                        } else {
                            AssociatedDeviceUtil.removeTrustType(
                                association.trustTypes,
                                CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE,
                            )
                        }
                    val newAssociation =
                        AssociationInfo.Builder(association).setTrustTypes(newTypes).build()
                    try {
                        cdm.updateAssociation(newAssociation)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Failed to update association trust types", e)
                    }
                }
            }
        }
    }

    private fun getAssociation(context: Context, associationId: Int): AssociationInfo? {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return null
        return try {
            cdm.allAssociations.firstOrNull { it.id == associationId }
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to get association", e)
            null
        }
    }

    companion object {
        const val KEY = "associated_device_details_screen"
        internal const val PARAM_ASSOCIATION_ID = "association_id"
        internal const val KEY_TRUST_SCREEN_AUTOMATION = "prf_trust_screen_automation_enabled"
        internal const val KEY_TRUST_PROACTIVE_ASSISTANCE = "prf_trust_proactive_assistance_enabled"
        internal val TAG: String? = AssociatedDeviceDetailsApiFirstScreen::class.java.simpleName
    }
}

private object AssociationIdType : DirectFiniteOptionsType<Int> {
    override val externalType = EType.Int

    override fun getKey() = "AssociationId"

    override fun getDescription(context: Context) = "An ID of an associated device"

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext,
    ): List<Pair<SafetyAnnotated<Int>, SafetyAnnotated<String>>> {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return emptyList()
        return try {
            cdm.allAssociations.map {
                it.id.safe() to
                    (it.displayName?.toString()
                            ?: it.deviceMacAddress?.toString()
                            ?: "Device ${it.id}")
                        .unsafe()
            }
        } catch (e: SecurityException) {
            Log.w(AssociatedDeviceDetailsApiFirstScreen.TAG, "Failed to get associations", e)
            emptyList()
        }
    }
}

// LINT.ThenChange(AssociatedDeviceDetailsFragment.java)
