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
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.testing.FragmentScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.inflateViewHolder
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.AssociationInfoBuilder

@RunWith(AndroidJUnit4::class)
@Config(shadows = [AssociatedDeviceDetailsFragmentTest.MockShadowCompanionDeviceManager::class])
class AssociatedDeviceDetailsFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    private var fragScenario: FragmentScenario<AssociatedDeviceDetailsFragment>? = null
    private lateinit var cdm: CompanionDeviceManager
    private lateinit var shadowCdm: MockShadowCompanionDeviceManager

    @Before
    fun setUp() {
        FakeFeatureFactory.setupForTest()
        cdm =
            ApplicationProvider.getApplicationContext<android.content.Context>()
                .getSystemService(CompanionDeviceManager::class.java)!!
        shadowCdm = org.robolectric.shadow.api.Shadow.extract(cdm)
    }

    @After
    fun tearDown() {
        fragScenario?.close()
    }

    @Test
    @DisableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun onAttach_flagDisabled_finishesActivity() {
        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceDetailsFragment::class.java,
                null,
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )
        fragScenario!!.onFragment { fragment ->
            assertThat(fragment.activity?.isFinishing).isTrue()
        }
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun onAttach_flagEnabled_hasAssociation_doesNotFinishActivity() {
        val associationId = 123
        val associationInfo =
            AssociationInfoBuilder.newBuilder()
                .setId(associationId)
                .setDisplayName("Device")
                .build()
        shadowCdm.addAssociation(associationInfo)

        val args =
            Bundle().apply {
                putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, associationId)
            }

        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceDetailsFragment::class.java,
                args,
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )
        fragScenario!!.onFragment { fragment ->
            assertThat(fragment.activity?.isFinishing).isFalse()
        }
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun detailsControllers_togglesUpdateStateAndCdm() {
        val associationId = 123
        val associationInfo =
            AssociationInfo.Builder(
                AssociationInfoBuilder.newBuilder()
                    .setId(associationId)
                    .setDisplayName("Device")
                    .build()
            )
            .setRequestedTrustTypes(
                intArrayOf(
                    CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION,
                    CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE
                )
            )
            .build()
        shadowCdm.addAssociation(associationInfo)

        val args =
            Bundle().apply {
                putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, associationId)
            }

        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceDetailsFragment::class.java,
                args,
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )
        fragScenario!!.onFragment { fragment ->
            // Switch toggle Automation
            val automationController =
                getController(fragment, AssociatedDeviceScreenAutomationController::class.java)
            assertThat(automationController).isNotNull()
            assertThat(automationController.isChecked).isFalse()

            automationController.isChecked = true
            assertThat(automationController.isChecked).isTrue()

            var updated = cdm.allAssociations.first { it.id == associationId }
            assertThat(updated.trustTypes)
                .asList()
                .containsExactly(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)

            automationController.isChecked = false
            assertThat(automationController.isChecked).isFalse()

            updated = cdm.allAssociations.first { it.id == associationId }
            assertThat(updated.trustTypes).asList().isEmpty()

            // Switch toggle Proactive Assistance
            val proactiveController =
                getController(fragment, AssociatedDeviceProactiveAssistanceController::class.java)
            assertThat(proactiveController).isNotNull()
            assertThat(proactiveController.isChecked).isFalse()

            proactiveController.isChecked = true
            assertThat(proactiveController.isChecked).isTrue()

            updated = cdm.allAssociations.first { it.id == associationId }
            assertThat(updated.trustTypes)
                .asList()
                .containsExactly(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE)

            proactiveController.isChecked = false
            assertThat(proactiveController.isChecked).isFalse()

            updated = cdm.allAssociations.first { it.id == associationId }
            assertThat(updated.trustTypes).asList().isEmpty()
        }
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun pressForgetButton_showsConfirmationDialog() {
        val associationId = 123
        val associationInfo =
            AssociationInfoBuilder.newBuilder()
                .setId(associationId)
                .setDisplayName("Device")
                .build()
        shadowCdm.addAssociation(associationInfo)

        val args =
            Bundle().apply {
                putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, associationId)
            }

        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceDetailsFragment::class.java,
                args,
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )

        fragScenario!!.onFragment { fragment ->
            val preference =
                fragment.preferenceScreen.findPreference<
                    com.android.settingslib.widget.ActionButtonsPreference
                >(
                    "associated_device_action_buttons"
                )
            assertThat(preference).isNotNull()

            val viewHolder = preference!!.inflateViewHolder()

            val res = fragment.resources
            val buttonId = res.getIdentifier("button1", "id", fragment.activity?.packageName)
            assertThat(buttonId).isNotEqualTo(0)

            val forgetButton = viewHolder.itemView.findViewById<android.widget.Button>(buttonId)
            assertThat(forgetButton).isNotNull()

            forgetButton!!.performClick()
            fragment.parentFragmentManager.executePendingTransactions()

            val dialog =
                fragment.parentFragmentManager.findFragmentByTag(
                    ForgetAssociatedDeviceDialogFragment.TAG
                ) as? ForgetAssociatedDeviceDialogFragment
            assertThat(dialog).isNotNull()
        }
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun forgetDialog_onClickForget_removesAssociationAndFinishes() {
        val associationId = 123
        val associationInfo =
            AssociationInfoBuilder.newBuilder()
                .setId(associationId)
                .setDisplayName("Device")
                .build()
        shadowCdm.addAssociation(associationInfo)

        val dialog = ForgetAssociatedDeviceDialogFragment.newInstance(associationInfo)

        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceDetailsFragment::class.java,
                Bundle().apply {
                    putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, associationId)
                },
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )

        fragScenario!!.onFragment { fragment ->
            dialog.show(fragment.parentFragmentManager, ForgetAssociatedDeviceDialogFragment.TAG)
            fragment.parentFragmentManager.executePendingTransactions()

            val alertDialog = dialog.dialog as? androidx.appcompat.app.AlertDialog
            assertThat(alertDialog).isNotNull()

            // Perform click on Positive button (Forget)
            alertDialog!!.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()

            // Idle looper to process posted callbacks
            shadowOf(android.os.Looper.getMainLooper()).idle()

            // Verify it gets removed from CDM!
            assertThat(cdm.allAssociations).isEmpty()
            assertThat(fragment.activity?.isFinishing).isTrue()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : com.android.settingslib.core.AbstractPreferenceController> getController(
        fragment: AssociatedDeviceDetailsFragment,
        clazz: Class<T>,
    ): T {
        val method =
            com.android.settings.dashboard.DashboardFragment::class
                .java
                .getDeclaredMethod("use", Class::class.java)
        method.isAccessible = true
        return method.invoke(fragment, clazz) as T
    }

    @Implements(CompanionDeviceManager::class)
    class MockShadowCompanionDeviceManager {
        private val associations = mutableListOf<AssociationInfo>()

        fun addAssociation(association: AssociationInfo) {
            associations.add(association)
        }

        @Implementation
        protected fun getAllAssociations(): List<AssociationInfo> {
            return associations
        }

        @Implementation
        protected fun updateAssociation(association: AssociationInfo) {
            val index = associations.indexOfFirst { it.getId() == association.getId() }
            if (index != -1) {
                associations[index] = association
            }
        }

        @Implementation
        protected fun disassociate(associationId: Int) {
            associations.removeIf { it.getId() == associationId }
        }
    }
}
