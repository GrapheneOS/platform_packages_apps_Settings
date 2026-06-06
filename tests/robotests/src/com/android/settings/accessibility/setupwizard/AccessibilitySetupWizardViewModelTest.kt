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

package com.android.settings.accessibility.setupwizard

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.content.ComponentName
import com.android.settings.accessibility.data.AccessibilityRepository
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.setupwizard.data.ServiceData
import com.android.settings.accessibility.setupwizard.data.ServiceDataBuilder
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.RobolectricTestRunner

/** Tests for [AccessibilitySetupWizardViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AccessibilitySetupWizardViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockRepository: AccessibilityRepository = mock()
    private val mockBuilder: ServiceDataBuilder = mock()
    private val application: Application = mock()
    private lateinit var viewModel: AccessibilitySetupWizardViewModel

    private val screenReaderResId = com.android.internal.R.string.config_defaultAccessibilityService
    private val selectToSpeakResId =
        com.android.internal.R.string.config_defaultSelectToSpeakService

    private val screenReaderComponent = ComponentName("com.example", "ScreenReaderService")
    private val selectToSpeakComponent = ComponentName("com.example", "SelectToSpeakService")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        // Setup default valid component names in resources
        application.stub {
            on { getString(screenReaderResId) } doReturn screenReaderComponent.flattenToString()
            on { getString(selectToSpeakResId) } doReturn selectToSpeakComponent.flattenToString()
        }

        // Repository must return flows for components initialized in ViewModel init
        mockRepository.stub {
            on { getAccessibilityServiceInfoFlow(any()) } doReturn MutableStateFlow(null)
        }

        viewModel = AccessibilitySetupWizardViewModel(application, mockRepository, mockBuilder)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        AccessibilityRepositoryProvider.resetInstanceForTesting()
    }

    @Test
    fun screenReaderData_initialValueIsNull() =
        runTest(testDispatcher) {
            val serviceInfoFlow = MutableStateFlow<AccessibilityServiceInfo?>(null)
            mockRepository.stub {
                on { getAccessibilityServiceInfoFlow(screenReaderComponent) } doReturn
                    serviceInfoFlow
            }

            // Recreate ViewModel to trigger flow creation with the mocked repo
            viewModel = AccessibilitySetupWizardViewModel(application, mockRepository, mockBuilder)

            assertThat(viewModel.screenReaderData.value).isNull()
        }

    @Test
    fun screenReaderData_validServiceInfo_emitsServiceData() =
        runTest(testDispatcher) {
            val serviceInfo = mock<AccessibilityServiceInfo>()
            val expectedServiceData = ServiceData(isVisible = true, title = "Test Reader")
            val serviceInfoFlow = MutableStateFlow<AccessibilityServiceInfo?>(null)
            mockRepository.stub {
                on { getAccessibilityServiceInfoFlow(screenReaderComponent) } doReturn
                    serviceInfoFlow
            }
            mockBuilder.stub { onBlocking { build(serviceInfo) } doReturn expectedServiceData }
            viewModel = AccessibilitySetupWizardViewModel(application, mockRepository, mockBuilder)

            val job =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.screenReaderData.collect()
                }
            serviceInfoFlow.value = serviceInfo
            advanceUntilIdle()

            assertThat(viewModel.screenReaderData.value).isEqualTo(expectedServiceData)
            verifyBlocking(mockBuilder) { build(serviceInfo) }
            job.cancel()
        }

    @Test
    fun screenReaderData_invalidComponentNameString_emitsNullConstant() =
        runTest(testDispatcher) {
            application.stub { on { getString(screenReaderResId) } doReturn "Invalid/Component" }

            viewModel = AccessibilitySetupWizardViewModel(application, mockRepository, mockBuilder)

            assertThat(viewModel.screenReaderData.value).isNull()
            verifyNoInteractions(mockBuilder)
        }

    @Test
    fun selectToSpeakData_validServiceInfo_emitsServiceData() =
        runTest(testDispatcher) {
            val serviceInfo = mock<AccessibilityServiceInfo>()
            val expectedServiceData = ServiceData(isVisible = true, title = "Test STS")
            val serviceInfoFlow = MutableStateFlow<AccessibilityServiceInfo?>(null)
            mockRepository.stub {
                on { getAccessibilityServiceInfoFlow(selectToSpeakComponent) } doReturn
                    serviceInfoFlow
            }
            mockBuilder.stub { onBlocking { build(serviceInfo) } doReturn expectedServiceData }
            viewModel = AccessibilitySetupWizardViewModel(application, mockRepository, mockBuilder)
            val collectedValues = mutableListOf<ServiceData?>()

            val job = launch { viewModel.selectToSpeakData.collect { collectedValues.add(it) } }
            serviceInfoFlow.value = serviceInfo

            assertThat(collectedValues).contains(expectedServiceData)
            verifyBlocking(mockBuilder) { build(serviceInfo) }
            job.cancel()
        }
}
