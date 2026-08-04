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

import android.content.Intent
import android.net.Uri
import android.text.Layout
import android.text.Spanned
import android.text.style.TtsSpan
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.android.settings.R
import com.android.settings.binarytransparency.VerifyAnotherDeviceActivity.Step
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.template.HeaderMixin
import com.google.android.setupdesign.view.BulletPointView
import com.google.common.truth.Truth.assertThat
import java.security.cert.X509Certificate
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CountDownLatch
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Robolectric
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
    fun onCreate_setsAccessibilityPaneTitle() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                assertThat(activity.title).isEqualTo(glifLayout?.headerText)
                assertThat(fragment?.view?.accessibilityPaneTitle).isEqualTo(glifLayout?.headerText)
            }
        }
    }

    @Test
    fun onCreate_withIntentData_showsScannedFragment() {
        // Need to use Activity Controller to simulate the activity being started with a QR code
        // scan. ActivityScenario does not allow us to simulate this.
        Robolectric.buildActivity(
                VerifyAnotherDeviceActivity::class.java,
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("transparency://challenge/some_challenge/session_id"),
                    ApplicationProvider.getApplicationContext(),
                    VerifyAnotherDeviceActivity::class.java,
                ),
            )
            .use { controller ->
                val activity = controller.create().visible().get()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                try {
                    assertThat(fragment)
                        .isInstanceOf(VerifyAnotherDeviceScannedFragment::class.java)
                    assertThat(activity.scannedInformation)
                        .isEqualTo("transparency://challenge/some_challenge/session_id")
                } finally {
                    controller.stop().destroy()
                }
            }
    }

    @Test
    fun onCreate_scannedInformationNotEmpty_showsScannedFragment() {
        Robolectric.buildActivity(VerifyAnotherDeviceActivity::class.java).use { controller ->
            val activity = controller.get()
            activity.scannedInformation = "transparency://test"
            controller.create().visible()
            val fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
            try {
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceScannedFragment::class.java)
            } finally {
                controller.stop().destroy()
            }
        }
    }

    @Test
    fun onCreate_scannedInformationEmpty_showsStep1() {
        Robolectric.buildActivity(VerifyAnotherDeviceActivity::class.java).use { controller ->
            val activity = controller.get()
            activity.scannedInformation = ""
            controller.create().visible()
            val fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
            try {
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep1Fragment::class.java)
            } finally {
                controller.stop().destroy()
            }
        }
    }

    @Test
    fun onCreate_actionViewWithValidUri_extractsScannedInformation() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("transparency://test"))
        Robolectric.buildActivity(VerifyAnotherDeviceActivity::class.java, intent).use { controller
            ->
            val activity = controller.create().get()
            assertThat(activity.scannedInformation).isEqualTo("transparency://test")
        }
    }

    @Test
    fun onCreate_actionMainWithValidUri_doesNotExtractScannedInformation() {
        val intent = Intent(Intent.ACTION_MAIN, Uri.parse("transparency://test"))
        Robolectric.buildActivity(VerifyAnotherDeviceActivity::class.java, intent).use { controller
            ->
            val activity = controller.create().get()
            assertThat(activity.scannedInformation).isEmpty()
        }
    }

    @Test
    fun onCreate_actionViewWithNullUri_doesNotExtractScannedInformation() {
        val intent = Intent(Intent.ACTION_VIEW)
        Robolectric.buildActivity(VerifyAnotherDeviceActivity::class.java, intent).use { controller
            ->
            val activity = controller.create().get()
            assertThat(activity.scannedInformation).isEmpty()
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

                activity.showStep(Step.SCANNED_QR_CODE)
                ShadowLooper.idleMainLooper()
                fragment = activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceScannedFragment::class.java)
            }
        }
    }

    @Test
    fun showStepProcessing_success() {
        val latch = CountDownLatch(1)
        ShadowAttestationUtils.generateAttestationCertificateBehavior = {
            latch.await()
            listOf(mock(X509Certificate::class.java))
        }
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.scannedInformation = "transparency://challenge/test_challenge/test_session"
                activity.showStep(Step.PROCESSING)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep4Fragment::class.java)
                latch.countDown()
            }
        }
    }

    @Test
    fun step1_nextButtonClick_transitionsToStep2() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.PRE_REQS)
                ShadowLooper.idleMainLooper()
                onView(withText("I'm ready")).perform(click())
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
                activity.showStep(Step.SHOW_WEB_ADDRESS)
                ShadowLooper.idleMainLooper()
                onView(withText("Continue")).perform(click())
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep3Fragment::class.java)
            }
        }
    }

    @Test
    fun step1_disablesHeaderHyphenation() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.PRE_REQS)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                val headerMixin = glifLayout?.getMixin(HeaderMixin::class.java)
                assertThat(headerMixin?.textView?.hyphenationFrequency)
                    .isEqualTo(Layout.HYPHENATION_FREQUENCY_NONE)
            }
        }
    }

    @Test
    fun step2_disablesHeaderHyphenation() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SHOW_WEB_ADDRESS)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                val headerMixin = glifLayout?.getMixin(HeaderMixin::class.java)
                assertThat(headerMixin?.textView?.hyphenationFrequency)
                    .isEqualTo(Layout.HYPHENATION_FREQUENCY_NONE)
            }
        }
    }

    @Test
    fun step3_disablesHeaderHyphenation() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SCAN_QR_CODE)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                val headerMixin = glifLayout?.getMixin(HeaderMixin::class.java)
                assertThat(headerMixin?.textView?.hyphenationFrequency)
                    .isEqualTo(Layout.HYPHENATION_FREQUENCY_NONE)
            }
        }
    }

    @Test
    fun step5_disablesHeaderHyphenation() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.RESULT)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                val headerMixin = glifLayout?.getMixin(HeaderMixin::class.java)
                assertThat(headerMixin?.textView?.hyphenationFrequency)
                    .isEqualTo(Layout.HYPHENATION_FREQUENCY_NONE)
            }
        }
    }

    @Test
    fun scannedStep_disablesHeaderHyphenation() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SCANNED_QR_CODE)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                val glifLayout = fragment?.view?.findViewById<GlifLayout>(R.id.setup_wizard_layout)
                val headerMixin = glifLayout?.getMixin(HeaderMixin::class.java)
                assertThat(headerMixin?.textView?.hyphenationFrequency)
                    .isEqualTo(Layout.HYPHENATION_FREQUENCY_NONE)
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

                val latch = CountDownLatch(1)
                ShadowAttestationUtils.generateAttestationCertificateBehavior = {
                    latch.await()
                    listOf(mock(X509Certificate::class.java))
                }
                try {
                    (fragment as VerifyAnotherDeviceStep3Fragment).handleSuccessfulResult(
                        "transparency://challenge/test_challenge/test_session"
                    )
                    ShadowLooper.runMainLooperOneTask()
                    fragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                    assertThat(fragment).isInstanceOf(VerifyAnotherDeviceStep4Fragment::class.java)
                    assertThat(activity.scannedInformation)
                        .isEqualTo("transparency://challenge/test_challenge/test_session")
                } finally {
                    latch.countDown()
                }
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
    fun step4_scannedInfoEmpty_transitionsToNetworkFailure() {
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

                onView(withText(R.string.abt_error_dialog_network_error_title))
                    .check(matches(isDisplayed()))
                onView(withText(R.string.abt_error_dialog_network_error))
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

    @Test
    fun scannedFragment_cancelButtonClick_finishesActivity() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showStep(Step.SCANNED_QR_CODE)
                ShadowLooper.idleMainLooper()
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceScannedFragment::class.java)

                onView(withText("Cancel")).perform(click())
                ShadowLooper.runUiThreadTasks()

                assertThat(activity.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun scannedFragment_nextButtonClick_transitionsToStep4() {
        val intent =
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("transparency://test/challenge/session"),
                ApplicationProvider.getApplicationContext(),
                VerifyAnotherDeviceActivity::class.java,
            )
        ActivityScenario.launch<VerifyAnotherDeviceActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceScannedFragment::class.java)

                val latch = CountDownLatch(1)
                ShadowAttestationUtils.generateAttestationCertificateBehavior = {
                    latch.await()
                    listOf(mock(X509Certificate::class.java))
                }
                try {
                    onView(withText("Send")).perform(click())
                    ShadowLooper.runMainLooperOneTask()
                    val updatedFragment =
                        activity.supportFragmentManager.findFragmentById(android.R.id.content)
                    assertThat(updatedFragment)
                        .isInstanceOf(VerifyAnotherDeviceStep4Fragment::class.java)
                } finally {
                    latch.countDown()
                }
            }
        }
    }

    @Test
    fun failureFragment_activityRecreation_restoresCorrectly() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.showStep(Step.NETWORK_FAILURE) }
            ShadowLooper.idleMainLooper()

            scenario.recreate()
            ShadowLooper.idleMainLooper()

            scenario.onActivity { activity ->
                val fragment =
                    activity.supportFragmentManager.findFragmentById(android.R.id.content)
                assertThat(fragment).isInstanceOf(VerifyAnotherDeviceFailureFragment::class.java)
            }
        }
    }

    @Test
    fun step5_displaysAccessibleImeiSummary() {
        ActivityScenario.launch(VerifyAnotherDeviceActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val buildInfo = HashMap<AttestationUtils.AttestedBuildInformation, String?>()
                buildInfo[AttestationUtils.AttestedBuildInformation.MODEL_KEY] = "Pixel Test"
                buildInfo[AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY] =
                    "boot_hash"
                buildInfo[AttestationUtils.AttestedBuildInformation.IMEI_KEY] = "123456789012345"
                buildInfo[AttestationUtils.AttestedBuildInformation.IMEI_2_KEY] = "987654321098765"
                activity.buildInformation = buildInfo

                activity.showStep(Step.RESULT)
                ShadowLooper.idleMainLooper()

                val imeiValueView = activity.findViewById<BulletPointView>(R.id.imei_value)
                assertThat(imeiValueView).isNotNull()
                val summary = imeiValueView?.summary
                assertThat(summary).isNotNull()
                assertThat(summary.toString()).isEqualTo("123456789012345\n987654321098765")

                // Assert that the summary has accessibility spans (TtsSpans)
                assertThat(summary).isInstanceOf(Spanned::class.java)
                val spanned = summary as Spanned
                val spans = spanned.getSpans(0, spanned.length, TtsSpan::class.java)
                assertThat(spans).hasLength(3)
            }
        }
    }
}
