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

import android.app.AppInteractionManager
import android.companion.AssociationInfo
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.security.authenticationpolicy.AuthenticationPolicyManager
import android.text.Spanned
import android.view.View
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.spa.SpaActivity
import com.android.settings.spa.SpaActivity.Companion.getSpaActivityIntent
import com.android.settings.spa.app.specialaccess.ComputerControlAutomationAppListProvider
import com.android.settings.utils.AnnotationSpan
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.doNothing
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.spy
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
class CrossDeviceScreenAutomationFooterPreferenceControllerTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val KEY = "test_key"
    private lateinit var context: Context

    @Mock private lateinit var authenticationPolicyManager: AuthenticationPolicyManager
    private lateinit var controller: CrossDeviceScreenAutomationFooterPreferenceController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        val appContext: Context = ApplicationProvider.getApplicationContext()
        context = spy(appContext)
        doReturn(authenticationPolicyManager)
            .`when`(context)
            .getSystemService(AuthenticationPolicyManager::class.java)
        doNothing().`when`(context).startActivity(any())
        controller = CrossDeviceScreenAutomationFooterPreferenceController(context, KEY)
    }

    @Test
    fun getAvailabilityStatus_managerNotNull_hasScreenAutomation_returnsAvailable() {
        controller.init(
            createAssociationInfo(intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION))
        )
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_managerNotNull_noScreenAutomation_returnsUnsupported() {
        controller.init(
            createAssociationInfo(
                intArrayOf(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE)
            )
        )
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_managerNull_returnsUnsupported() {
        doReturn(null).`when`(context).getSystemService(AuthenticationPolicyManager::class.java)
        val testController = CrossDeviceScreenAutomationFooterPreferenceController(context, KEY)
        testController.init(
            createAssociationInfo(intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION))
        )
        assertThat(testController.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    private fun createAssociationInfo(requestedTrustTypes: IntArray): AssociationInfo {
        return AssociationInfo.Builder(1, 0, "com.android.settings")
            .setDisplayName("Device")
            .setRequestedTrustTypes(requestedTrustTypes)
            .build()
    }

    @Test
    fun updateState_setsSpannableTitle() {
        Settings.Global.putString(context.contentResolver, Settings.Global.DEVICE_NAME, "My Pixel")
        val preference = Preference(context)
        controller.updateState(preference)
        assertThat(preference.title).isNotNull()
        val titleString = preference.title.toString()

        assertThat(titleString)
            .isEqualTo(
                "For devices without biometric authentication like some TVs and vehicles, you can" +
                    " require your device to be unlocked. For your security, you can change the" +
                    " time limit anytime.\n\nYou can also control whether AI assistants on your My" +
                    " Pixel can use screen automation."
            )
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun automationLink_appInteractionAccessEnabled_launchesManageAppInteractionAccessIntent() {
        val preference = Preference(context)
        controller.updateState(preference)
        val spanned = preference.title as Spanned
        val spans = spanned.getSpans(0, spanned.length, AnnotationSpan::class.java)
        val automationSpan = spans[1]
        automationSpan.onClick(View(context))

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(context).startActivity(intentCaptor.capture())
        assertThat(intentCaptor.value.action)
            .isEqualTo(AppInteractionManager.ACTION_MANAGE_APP_INTERACTION_ACCESS)
        assertThat(intentCaptor.value.`package`)
            .isEqualTo(context.packageManager.permissionControllerPackageName)
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun automationLink_appInteractionAccessDisabled_launchesSpaActivity() {
        val preference = Preference(context)
        controller.updateState(preference)
        val spanned = preference.title as Spanned
        val spans = spanned.getSpans(0, spanned.length, AnnotationSpan::class.java)
        val automationSpan = spans[1]
        automationSpan.onClick(View(context))

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(context).startActivity(intentCaptor.capture())
        val expectedIntent =
            context.getSpaActivityIntent(ComputerControlAutomationAppListProvider.getAppListRoute())
        assertThat(intentCaptor.value.component?.className)
            .isEqualTo(expectedIntent.component?.className)
        assertThat(intentCaptor.value.data).isEqualTo(expectedIntent.data)
    }
}
