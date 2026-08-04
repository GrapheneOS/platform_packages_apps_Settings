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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags as SettingsFlags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [AssociatedDeviceDetailsApiFirstScreenTest.ShadowCompanionDeviceManager::class])
class AssociatedDeviceDetailsApiFirstScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var shadowCdm: ShadowCompanionDeviceManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tester = ApiTester(AssociatedDeviceDetailsApiFirstScreen())
        val cdm = context.getSystemService(CompanionDeviceManager::class.java)!!
        shadowCdm = Shadow.extract(cdm)
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_TRUST_PAIRING)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING)
    @DisableFlags(SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_catalystFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustScreenAutomation_typePresent_returnsTrue() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                trustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        val value: Boolean =
            tester.get(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_SCREEN_AUTOMATION,
                parameters,
            )

        assertThat(value).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustScreenAutomation_typeAbsent_returnsFalse() {
        val associationId = 123
        val associationInfo = createAssociationInfo(associationId, trustTypes = intArrayOf())
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        val value: Boolean =
            tester.get(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_SCREEN_AUTOMATION,
                parameters,
            )

        assertThat(value).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setTrustScreenAutomation_toTrue_updatesCdm() {
        val associationId = 123
        val associationInfo = createAssociationInfo(associationId, trustTypes = intArrayOf())
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        tester.set(
            AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_SCREEN_AUTOMATION,
            true,
            parameters,
        )

        assertThat(shadowCdm.updatedAssociations).hasSize(1)
        val updated = shadowCdm.updatedAssociations[0]
        assertThat(updated.id).isEqualTo(associationId)
        assertThat(updated.trustTypes)
            .asList()
            .containsExactly(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setTrustScreenAutomation_toFalse_updatesCdm() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                trustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        tester.set(
            AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_SCREEN_AUTOMATION,
            false,
            parameters,
        )

        assertThat(shadowCdm.updatedAssociations).hasSize(1)
        val updated = shadowCdm.updatedAssociations[0]
        assertThat(updated.id).isEqualTo(associationId)
        assertThat(updated.trustTypes).asList().isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustProactiveAssistance_typePresent_returnsTrue() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                trustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        val value: Boolean =
            tester.get(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_PROACTIVE_ASSISTANCE,
                parameters,
            )

        assertThat(value).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustProactiveAssistance_typeAbsent_returnsFalse() {
        val associationId = 123
        val associationInfo = createAssociationInfo(associationId, trustTypes = intArrayOf())
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        val value: Boolean =
            tester.get(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_PROACTIVE_ASSISTANCE,
                parameters,
            )

        assertThat(value).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setTrustProactiveAssistance_toTrue_updatesCdm() {
        val associationId = 123
        val associationInfo = createAssociationInfo(associationId, trustTypes = intArrayOf())
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        tester.set(
            AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_PROACTIVE_ASSISTANCE,
            true,
            parameters,
        )

        assertThat(shadowCdm.updatedAssociations).hasSize(1)
        val updated = shadowCdm.updatedAssociations[0]
        assertThat(updated.id).isEqualTo(associationId)
        assertThat(updated.trustTypes)
            .asList()
            .containsExactly(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE)
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setTrustProactiveAssistance_toFalse_updatesCdm() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                trustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        tester.set(
            AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_PROACTIVE_ASSISTANCE,
            false,
            parameters,
        )

        assertThat(shadowCdm.updatedAssociations).hasSize(1)
        val updated = shadowCdm.updatedAssociations[0]
        assertThat(updated.id).isEqualTo(associationId)
        assertThat(updated.trustTypes).asList().isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getLaunchScreenExtras_returnsAssociationId() {
        val associationId = 123
        val associationInfo = createAssociationInfo(associationId)
        shadowCdm.addAssociation(associationInfo)

        val screen = AssociatedDeviceDetailsApiFirstScreen()
        val tester = ApiTester(screen)
        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )
        tester.initializeScreenParameters(parameters)

        val extras = tester.getLaunchScreenExtras()
        assertThat(extras.getInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG))
            .isEqualTo(associationId)
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustScreenAutomation_trustTypeNotRequested_throwsException() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                requestedTrustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_SCREEN_AUTOMATION,
                parameters,
            )
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_TRUST_PAIRING, SettingsFlags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getTrustProactiveAssistance_trustTypeNotRequested_throwsException() {
        val associationId = 123
        val associationInfo =
            createAssociationInfo(
                associationId,
                requestedTrustTypes = intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION),
            )
        shadowCdm.addAssociation(associationInfo)

        val parameters =
            Parameters(
                AssociatedDeviceDetailsApiFirstScreen.PARAM_ASSOCIATION_ID to
                    associationId.toString()
            )

        assertFailsWith<FailedPreconditionException> {
            tester.get<Boolean>(
                AssociatedDeviceDetailsApiFirstScreen.KEY_TRUST_PROACTIVE_ASSISTANCE,
                parameters,
            )
        }
    }

    private fun createAssociationInfo(
        id: Int,
        displayName: String = "Device",
        trustTypes: IntArray = intArrayOf(),
        requestedTrustTypes: IntArray = intArrayOf(
            CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
            CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
        ),
    ): AssociationInfo {
        val base =
            AssociationInfo.Builder(id, 0, "com.android.settings")
                .setDisplayName(displayName)
                .build()
        return AssociationInfo.Builder(base)
            .setTrustTypes(trustTypes)
            .setRequestedTrustTypes(requestedTrustTypes)
            .build()
    }

    @Implements(CompanionDeviceManager::class)
    class ShadowCompanionDeviceManager {
        private val associations = mutableListOf<AssociationInfo>()
        val updatedAssociations = mutableListOf<AssociationInfo>()

        fun addAssociation(association: AssociationInfo) {
            associations.add(association)
        }

        @Implementation
        protected fun getAllAssociations(): List<AssociationInfo> {
            return associations
        }

        @Implementation
        protected fun updateAssociation(association: AssociationInfo) {
            updatedAssociations.add(association)
            val index = associations.indexOfFirst { it.id == association.id }
            if (index != -1) {
                associations[index] = association
            }
        }
    }
}
