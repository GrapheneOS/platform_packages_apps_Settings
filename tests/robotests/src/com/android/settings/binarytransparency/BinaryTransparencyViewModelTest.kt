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
import org.robolectric.shadows.ShadowSystemProperties

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAttestationUtils::class, ShadowNetworkUtils::class])
class BinaryTransparencyViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var viewModel: BinaryTransparencyViewModel

    @Before
    fun setUp() {
        ShadowSystemProperties.override(
            "android.transparency.prevalence_url",
            "https://www.example.com",
        )
        Dispatchers.setMain(testDispatcher)
        BinaryTransparencyRepository.ioDispatcher = testDispatcher
        viewModel = BinaryTransparencyViewModel()
    }

    @After
    fun tearDown() {
        ShadowAttestationUtils.reset()
        ShadowNetworkUtils.reset()
        ShadowSystemProperties.reset()
        Dispatchers.resetMain()
        BinaryTransparencyRepository.ioDispatcher = Dispatchers.IO
    }

    @Test
    fun initialState_is_Loading() {
        assertThat(viewModel.uiState.value).isEqualTo(BinaryTransparencyUiState.Loading)
    }

    @Test
    fun generateAndValidateKeyAttestationCertificate_success() {
        ShadowAttestationUtils.extractBuildInformationResult =
            mapOf(
                AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY to "test_hash",
                AttestationUtils.AttestedBuildInformation.BOOTLOADER_LOCKED_KEY to "true",
                AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_STATE_KEY to "VERIFIED",
            )

        ShadowNetworkUtils.readFromNetworkBehavior = {
            "{\"distributionLevel\": \"DISTRIBUTION_LEVEL_LARGE\", \"certifiedBuild\": \"APPROVED_BUILD\"}"
        }

        viewModel.generateAndValidateKeyAttestationCertificate()

        val state = viewModel.uiState.value
        assertThat(state).isInstanceOf(BinaryTransparencyUiState.Success::class.java)

        val successState = state as BinaryTransparencyUiState.Success
        assertThat(successState.buildInformation).isNotEmpty()
        assertThat(successState.expandableInformation)
            .hasSize(4) // Approved Build, Wide Distribution, Bootloader, Boot State
    }

    @Test
    fun generateAndValidateKeyAttestationCertificate_deviceFailure() {
        ShadowAttestationUtils.generateAttestationCertificateBehavior = { throw RuntimeException() }

        viewModel.generateAndValidateKeyAttestationCertificate()

        val state = viewModel.uiState.value
        assertThat(state).isEqualTo(BinaryTransparencyUiState.Error(ErrorType.DEVICE_FAILURE))
    }

    @Test
    fun generateAndValidateKeyAttestationCertificate_networkFailure() {
        ShadowNetworkUtils.readFromNetworkBehavior = { throw RuntimeException() }

        viewModel.generateAndValidateKeyAttestationCertificate()

        val state = viewModel.uiState.value
        assertThat(state).isEqualTo(BinaryTransparencyUiState.Error(ErrorType.NETWORK_ERROR))
    }

    @Test
    fun generateAndValidateKeyAttestationCertificate_emptyResponse() {
        ShadowNetworkUtils.readFromNetworkBehavior = { "" }

        viewModel.generateAndValidateKeyAttestationCertificate()

        val state = viewModel.uiState.value
        assertThat(state).isEqualTo(BinaryTransparencyUiState.Error(ErrorType.NETWORK_ERROR))
    }
}
