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

package com.android.settings.biometrics

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.safetycenter.SafetySourceIssue
import com.android.settings.flags.Flags
import com.android.settings.safetycenter.FingerprintSafetySource
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BiometricsFeatureProviderImplTest {

    @get:Rule
    val setFlagsRule = SetFlagsRule()

    @Mock
    private lateinit var context: Context
    @Mock
    private lateinit var controller: BiometricsSafetySourceIssueController
    @Mock
    private lateinit var safetySourceIssue: SafetySourceIssue

    private lateinit var provider: BiometricsFeatureProviderImpl

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        provider = BiometricsFeatureProviderImpl(context, controller)
    }

    @Test
    @DisableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun getSafetySourceIssue_flagOff_returnsNullWithoutCallingController() {
        val sourceId = FingerprintSafetySource.SAFETY_SOURCE_ID

        val result = provider.getSafetySourceIssue(sourceId)

        assertThat(result).isNull()
        verify(controller, never()).getSafetySourceIssue(sourceId)
    }

    @Test
    @EnableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun getSafetySourceIssue_flagOn_returnsControllerResult() {
        val sourceId = FingerprintSafetySource.SAFETY_SOURCE_ID
        `when`(controller.getSafetySourceIssue(sourceId)).thenReturn(safetySourceIssue)

        val result = provider.getSafetySourceIssue(sourceId)

        assertThat(result).isEqualTo(safetySourceIssue)
        verify(controller).getSafetySourceIssue(sourceId)
    }

    @Test
    @DisableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun isSnoozeExpired_flagOff_returnsFalseWithoutCallingController() {
        val result = provider.isSnoozeExpired()

        assertThat(result).isFalse()
        verify(controller, never()).isSnoozeExpired()
    }

    @Test
    @EnableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun isSnoozeExpired_flagOn_returnsControllerResult() {
        `when`(controller.isSnoozeExpired()).thenReturn(true)

        val result = provider.isSnoozeExpired()

        assertThat(result).isTrue()
        verify(controller).isSnoozeExpired()
    }

    @Test
    @DisableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun clearSnoozeState_flagOff_doesNotCallController() {
        provider.clearSnoozeState()

        verify(controller, never()).clearSnoozeState()
    }

    @Test
    @EnableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun clearSnoozeState_flagOn_callsController() {
        provider.clearSnoozeState()

        verify(controller).clearSnoozeState()
    }

    @Test
    @DisableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun clearCurrentSnoozeState_flagOff_doesNotCallController() {
        provider.clearCurrentSnoozeState()

        verify(controller, never()).clearCurrentSnoozeState()
    }

    @Test
    @EnableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun clearCurrentSnoozeState_flagOn_callsController() {
        provider.clearCurrentSnoozeState()

        verify(controller).clearCurrentSnoozeState()
    }
}

