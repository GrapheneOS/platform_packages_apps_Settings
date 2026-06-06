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

package com.android.settings.password.metrics

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.password.LockSettingsOnboardingProto
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@RunWith(AndroidJUnit4::class)
class LockSettingsOnboardingHelperTest {

    private lateinit var event: LockSettingsOnboardingEvent
    private lateinit var helper: LockSettingsOnboardingHelper
    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        event = LockSettingsOnboardingEvent()
        helper = LockSettingsOnboardingHelper(event)
    }

    @Test
    fun create_shouldSetMetricsUploaderToTrue() {
        val logger = mock(LockSettingsLogger::class.java)
        `when`(featureFactory.lockSettingsFeatureProvider.getLockSettingsLogger())
            .thenReturn(logger)

        val intent = Intent()
        val result = LockSettingsOnboardingHelper.create(intent, 100, 1)

        assertThat(result).isNotNull()
        assertThat(result!!.isMetricsUploader).isTrue()
    }

    @Test
    fun uploadMetrics_shouldLogOnboardingEvent() {
        val logger = mock(LockSettingsLogger::class.java)
        `when`(featureFactory.lockSettingsFeatureProvider.getLockSettingsLogger())
            .thenReturn(logger)

        val localEvent = LockSettingsOnboardingEvent()
        val localHelper = LockSettingsOnboardingHelper(localEvent)
        localHelper.isMetricsUploader = true
        localHelper.flowStartTime = SystemClock.elapsedRealtime() - 200

        localHelper.uploadMetrics(Activity.RESULT_OK, 1, false)

        assertThat(localHelper.onboardingEvent.resultCode)
            .isEqualTo(LockSettingsOnboardingProto.OnboardingResult.RESULT_COMPLETED_VALUE)
        assertThat(localHelper.onboardingEvent.newCredentialType).isEqualTo(1)
        assertThat(localHelper.onboardingEvent.duration).isAtLeast(200)
    }

    @Test
    fun addAction_shouldAddActionToList() {
        helper.addAction(1)
        helper.addAction(2)
        assertThat(helper.actions).containsExactly(1, 2).inOrder()
    }

    @Test
    fun addAction_whenTrampoline_shouldNotAddAction() {
        helper.isTrampolineScreen = true
        helper.addAction(1)
        assertThat(helper.actions).isEmpty()
    }

    @Test
    fun addScreenInfoToEvent_shouldUseInternalState() {
        helper.screenId = 20
        helper.screenStartTime = SystemClock.elapsedRealtime() - 500
        helper.addAction(2)

        helper.addScreenInfoToEvent()

        assertThat(helper.onboardingEvent.screenInfos).hasSize(1)
        val screenInfo = helper.onboardingEvent.screenInfos[0]
        assertThat(screenInfo.getScreen()).isEqualTo(20)
        assertThat(screenInfo.getDuration()).isAtLeast(500L)
        assertThat(screenInfo.getActions()?.asList()).containsExactly(2)
    }

    @Test
    fun intentWithOnBoardingEvent_shouldIncludeEventByteArray() {
        helper.screenId = 30
        helper.screenStartTime = SystemClock.elapsedRealtime() - 200
        helper.addAction(3)

        val intent = helper.intentWithOnBoardingEvent(null)

        assertThat(intent).isNotNull()
        val bytes =
            intent.getByteArrayExtra(LockSettingsOnboardingHelper.EXTRA_KEY_ONBOARDING_EVENT)
        assertThat(bytes).isNotNull()

        val resultEvent = LockSettingsOnboardingEvent.fromByteArray(bytes!!)
        assertThat(resultEvent.screenInfos).hasSize(1)
        assertThat(resultEvent.screenInfos[0].getScreen()).isEqualTo(30)
    }

    @Test
    fun fromIntent_shouldReconstructFromByteArray() {
        event.initialCredentialType = 1
        val intent =
            Intent().apply {
                putExtra(
                    LockSettingsOnboardingHelper.EXTRA_KEY_ONBOARDING_EVENT,
                    event.toByteArray(),
                )
            }

        val resultHelper = LockSettingsOnboardingHelper.fromIntent(intent)

        assertThat(resultHelper).isNotNull()
        assertThat(resultHelper!!.onboardingEvent.initialCredentialType).isEqualTo(1)
    }

    @Test
    fun writeToParcel_shouldReadCorrectly() {
        helper.screenId = 40
        helper.flowStartTime = 1234L
        helper.screenStartTime = 5678L
        helper.addAction(4)
        helper.isTrampolineScreen = true
        helper.isMetricsUploader = true

        val parcel = Parcel.obtain()
        helper.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val result = LockSettingsOnboardingHelper.CREATOR.createFromParcel(parcel)

        assertThat(result.screenId).isEqualTo(40)
        assertThat(result.flowStartTime).isEqualTo(1234L)
        assertThat(result.screenStartTime).isEqualTo(5678L)
        assertThat(result.isTrampolineScreen).isTrue()
        assertThat(result.isMetricsUploader).isTrue()
        assertThat(result.actions).containsExactly(4)
    }

    @Test
    fun saveAndFromBundle_shouldWorkCorrectly() {
        helper.screenId = 50
        val bundle = Bundle()
        helper.saveInstanceState(bundle)

        val result = LockSettingsOnboardingHelper.fromBundle(bundle)

        assertThat(result).isNotNull()
        assertThat(result!!.screenId).isEqualTo(50)
    }

    @Test
    fun toString_shouldNotBeEmpty() {
        assertThat(helper.toString()).isNotEmpty()
    }
}
