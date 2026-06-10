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

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.android.settings.R
import com.android.settings.binarytransparency.VerifyAnotherDeviceActivity.Step
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAttestationUtils::class, ShadowNetworkUtils::class])
class VerifyAnotherDeviceActivityTest {

    @get:Rule val intentsRule = IntentsRule()

    @Before
    fun setUp() {
        ShadowAttestationUtils.reset()
        ShadowNetworkUtils.reset()
    }

    @Test
    fun onCreate_noIntentData_showsStep1() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep1Fragment::class.java)
            }
        }
    }

    @Test
    fun showStep_updatesFragment() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep1Fragment::class.java)

                activity.showStep(Step.SHOW_WEB_ADDRESS)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep2Fragment::class.java)

                activity.showStep(Step.SCAN_QR_CODE)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep3Fragment::class.java)

                activity.showStep(Step.PROCESSING)
                ShadowLooper.runMainLooperOneTask()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep4Fragment::class.java)

                activity.showStep(Step.DEVICE_FAILURE)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                activity.showStep(Step.NETWORK_FAILURE)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                activity.showStep(Step.RESULT)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep5Fragment::class.java)
            }
        }
    }

    @Test
    fun step1_nextButtonClick_transitionsToStep2() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SHOW_WEB_ADDRESS)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep2Fragment::class.java)
            }
        }
    }

    @Test
    fun step2_nextButtonClick_transitionsToStep3() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SCAN_QR_CODE)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep3Fragment::class.java)
            }
        }
    }

    @Test
    fun step3_successfulScan_transitionsToStep4() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SCAN_QR_CODE)
                ShadowLooper.idleMainLooper()
                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep3Fragment::class.java)

                (fragment as VerifyAnotherDeviceStep3Fragment).handleSuccessfulResult(
                    "transparency://challenge/test_challenge/test_session"
                )
                ShadowLooper.runMainLooperOneTask()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep4Fragment::class.java)
                assertThat(activity.scannedInformation)
                    .isEqualTo("transparency://challenge/test_challenge/test_session")
            }
        }
    }

    @Test
    fun step5_doneButtonClick_finishesActivity() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.RESULT)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep5Fragment::class.java)

                onView(withText("Done")).perform(click())
                ShadowLooper.runUiThreadTasks()

                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun failureFragment_doneButtonClick_finishesActivity() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.NETWORK_FAILURE)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                onView(withText("Done")).perform(click())
                ShadowLooper.runUiThreadTasks()

                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun step4_scannedInfoEmpty_transitionsToDeviceFailure() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.scannedInformation = ""
                activity.showStep(Step.PROCESSING)
                ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
                ShadowLooper.idleMainLooper()

                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val deadline = Instant.now().plusSeconds(5)
                while (
                    fragment !is VerifyAnotherDeviceFailureFragment &&
                        Instant.now().isBefore(deadline)
                ) {
                    Thread.sleep(Duration.ofMillis(50))
                    ShadowLooper.idleMainLooper()
                    fragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                }
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                onView(withText(R.string.abt_error_dialog_device_failure_title))
                    .check(matches(isDisplayed()))
                onView(withText(R.string.abt_error_dialog_device_failure))
                    .check(matches(isDisplayed()))
            }
        }
    }

    @Test
    fun step4_scannedInfoInvalidFormat_transitionsToNetworkFailure() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.scannedInformation = "invalid/format"
                activity.showStep(Step.PROCESSING)
                ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
                ShadowLooper.idleMainLooper()

                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val deadline = Instant.now().plusSeconds(5)
                while (
                    fragment !is VerifyAnotherDeviceFailureFragment &&
                        Instant.now().isBefore(deadline)
                ) {
                    Thread.sleep(Duration.ofMillis(50))
                    ShadowLooper.idleMainLooper()
                    fragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                }
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                onView(withText(R.string.abt_error_dialog_network_error_title))
                    .check(matches(isDisplayed()))
                onView(withText(R.string.abt_error_dialog_network_error))
                    .check(matches(isDisplayed()))
            }
        }
    }

    @Test
    fun step4_generateAttestationCertificateFails_transitionsToDeviceFailure() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.scannedInformation = "transparency://challenge/test_challenge/test_session"
                ShadowAttestationUtils.generateAttestationCertificateBehavior = { emptyList() }
                activity.showStep(Step.PROCESSING)
                ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
                ShadowLooper.idleMainLooper()

                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val deadline = Instant.now().plusSeconds(5)
                while (
                    fragment !is VerifyAnotherDeviceFailureFragment &&
                        Instant.now().isBefore(deadline)
                ) {
                    Thread.sleep(Duration.ofMillis(50))
                    ShadowLooper.idleMainLooper()
                    fragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                }
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                onView(withText(R.string.abt_error_dialog_device_failure_title))
                    .check(matches(isDisplayed()))
                onView(withText(R.string.abt_error_dialog_device_failure))
                    .check(matches(isDisplayed()))
            }
        }
    }

    @Test
    fun step4_postAttestationFails_transitionsToNetworkFailure() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.scannedInformation = "transparency://challenge/test_challenge/test_session"
                ShadowNetworkUtils.postAttestationToWebAppBehavior = { _, _ ->
                    throw RuntimeException()
                }
                activity.showStep(Step.PROCESSING)
                ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
                ShadowLooper.idleMainLooper()

                var fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val deadline = Instant.now().plusSeconds(5)
                while (
                    fragment !is VerifyAnotherDeviceFailureFragment &&
                        Instant.now().isBefore(deadline)
                ) {
                    Thread.sleep(Duration.ofMillis(50))
                    ShadowLooper.idleMainLooper()
                    fragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                }
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)

                onView(withText(R.string.abt_error_dialog_network_error_title))
                    .check(matches(isDisplayed()))
                onView(withText(R.string.abt_error_dialog_network_error))
                    .check(matches(isDisplayed()))
            }
        }
    }
}
