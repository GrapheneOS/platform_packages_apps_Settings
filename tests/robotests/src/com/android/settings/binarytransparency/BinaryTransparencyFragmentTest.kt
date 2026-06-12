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

package com.android.settings.binarytransparency

import android.app.AlertDialog
import android.app.settings.SettingsEnums
import android.content.Context
import androidx.preference.PreferenceCategory
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.androidx.fragment.FragmentController

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAttestationUtils::class, ShadowNetworkUtils::class])
class BinaryTransparencyFragmentTest {

    private lateinit var context: Context
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Dispatchers.setMain(testDispatcher)
        BinaryTransparencyRepository.ioDispatcher = testDispatcher
    }

    @After
    fun tearDown() {
        ShadowAttestationUtils.reset()
        ShadowNetworkUtils.reset()
        Dispatchers.resetMain()
        BinaryTransparencyRepository.ioDispatcher = Dispatchers.IO
    }

    @Test
    fun fragment_shouldBeCreated() {
        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()
        assertThat(fragment).isNotNull()
    }

    @Test
    fun preferenceScreen_shouldBeInflated() {
        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()
        assertThat(fragment.preferenceScreen).isNotNull()
        assertThat(fragment.preferenceScreen.title)
            .isEqualTo(fragment.context?.getString(R.string.binary_transparency_title))
    }

    @Test
    fun getMetricsCategory_shouldReturnCorrectEnum() {
        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.ANDROID_OS_VERIFICATION)
    }

    @Test
    fun preferenceScreen_shouldBeConfiguredCorrectly() {
        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()
        val screen = fragment.preferenceScreen
        assertThat(screen.preferenceCount).isGreaterThan(3)

        val expandableCategory =
            screen.findPreference<PreferenceCategory>("abt_expandable_preference_category")
        assertThat(expandableCategory).isNotNull()

        val verifyAnotherDeviceCategory =
            screen.findPreference<PreferenceCategory>(
                "abt_verify_another_device_preference_category"
            )
        assertThat(verifyAnotherDeviceCategory).isNotNull()
    }

    @Test
    fun generateAttestationCertificate_throwsException_showsErrorDialog() {
        ShadowAttestationUtils.generateAttestationCertificateBehavior = { throw RuntimeException() }
        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()

        val dialog = getLatestAlertDialog()
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_device_failure_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_device_failure))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    @Test
    fun getTrustAnchors_showsErrorDialogOnEmptyTrustAnchors() {
        ShadowAttestationUtils.trustAnchorsBehavior = { emptySet() }

        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()

        val dialog = getLatestAlertDialog()
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_network_error_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_network_error))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    @Test
    fun validateCertificateChain_showsErrorDialogOnFailure() {
        ShadowAttestationUtils.validateCertificateChainResult = false

        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()

        val dialog = getLatestAlertDialog()
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_device_failure_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_device_failure))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    @Test
    fun extractBuildInformation_showsErrorDialogOnVbmetaDigestMissing() {
        ShadowAttestationUtils.extractBuildInformationResult = emptyMap()

        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()

        val dialog = getLatestAlertDialog()
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_device_failure_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_device_failure))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    @Test
    fun readFromNetwork_showsErrorDialogOnException() {
        ShadowNetworkUtils.readFromNetworkBehavior = { throw RuntimeException() }

        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()

        val dialog = getLatestAlertDialog()
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_network_error_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_network_error))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    @Test
    fun readFromNetwork_showsErrorDialogOnErrorResponse() {
        ShadowNetworkUtils.readFromNetworkBehavior = { "" } // Simulate empty/error response
        println("testing what happens")

        val fragment = FragmentController.of(BinaryTransparencyFragment()).create().resume().get()
        println("testing what happens 2")

        val dialog = getLatestAlertDialog()
        println("testing what happens 3")
        assertThat(dialog.isShowing).isTrue()
        onView(withText(R.string.abt_error_dialog_network_error_title))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        onView(withText(R.string.abt_error_dialog_network_error))
            .inRoot(isDialog())
            .check(matches(isDisplayed()))
        println("testing what happens 4")

        onView(withId(R.id.dialog_button)).inRoot(isDialog()).perform(click())
    }

    private fun getLatestAlertDialog(): AlertDialog {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        ShadowLooper.idleMainLooper()
        println("testing what happens 5")
        val shadowAlertDialog = ShadowAlertDialog.getLatestAlertDialog()
        assertThat(shadowAlertDialog).isNotNull()
        return shadowAlertDialog!!
    }
}
