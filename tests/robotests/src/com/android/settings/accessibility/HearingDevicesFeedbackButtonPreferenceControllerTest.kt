/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.android.settings.accessibility.HearingDevicesFeedbackButtonPreferenceController.kt
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.accessibility

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settings.testutils.inflateViewHolder
import com.android.settingslib.widget.ButtonPreference
import com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_SETUP_FLOW
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class HearingDevicesFeedbackButtonPreferenceControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowPackageManager = shadowOf(context.packageManager)
    private var activityScenario: ActivityScenario<FragmentActivity>? = null
    private val preferenceManager = PreferenceManager(context)
    private val preferenceScreen = preferenceManager.createPreferenceScreen(context)
    private val feedbackManager: FeedbackManager = mock()
    private lateinit var preference: ButtonPreference
    private lateinit var controller: HearingDevicesFeedbackButtonPreferenceController

    @After
    fun tearDown() {
        activityScenario?.close()
    }

    @Test
    fun getAvailabilityStatus_whenInSetupWizard_returnUnavailable() {
        setUp(/* inSetupWizard= */ true)
        whenever(feedbackManager.isAvailable).thenReturn(true)

        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_whenNotInSetupWizardAndNoValidProvider_returnUnavailable() {
        setUp(/* inSetupWizard= */ false)
        whenever(feedbackManager.isAvailable).thenReturn(false)

        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_whenNotInSetupWizardAndHasValidProvider_returnAvailable() {
        setUp(/* inSetupWizard= */ false)
        whenever(feedbackManager.isAvailable).thenReturn(true)

        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun performClick_shouldCallLaunchFeedbackIntent() {
        setUp(/* inSetupWizard= */ false)
        whenever(feedbackManager.isAvailable).thenReturn(true)

        preference.button.performClick()

        verify(feedbackManager).launchFeedbackIntent(any(), eq(KEY))
    }

    private fun setUp(inSetupWizard: Boolean = false) {
        val activityContext: Context = createContext(inSetupWizard)

        controller = spy(HearingDevicesFeedbackButtonPreferenceController(activityContext, KEY))
        controller.initialize(feedbackManager)
        doReturn(feedbackManager).whenever(controller).createFeedbackManager(any())

        preference = ButtonPreference(activityContext)
        preference.setKey(KEY)
        preferenceScreen.addPreference(preference)
        controller.displayPreference(preferenceScreen)
        preference.onBindViewHolder(preference.inflateViewHolder())
    }

    private fun createContext(inSetupWizard: Boolean = false): Context {
        shadowPackageManager.addActivityIfNotPresent(
            ComponentName(context, FragmentActivity::class.java)
        )
        var startedActivity: Context? = null
        val intent = Intent(context, FragmentActivity::class.java)
        if (inSetupWizard) {
            intent.putExtra(EXTRA_IS_SETUP_FLOW, inSetupWizard)
        }
        activityScenario = ActivityScenario.launch(intent)
        activityScenario!!.onActivity { activity -> startedActivity = activity }
        return startedActivity!!
    }

    companion object {
        private const val KEY = "test_key"
    }
}
