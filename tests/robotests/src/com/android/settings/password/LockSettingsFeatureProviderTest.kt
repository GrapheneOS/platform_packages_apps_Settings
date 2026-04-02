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

package com.android.settings.password

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.overlay.FeatureFactory
import com.android.settings.password.metrics.LockSettingsLogger
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class LockSettingsFeatureProviderTest {

    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
    }

    @Test
    fun getLockSettingsFeatureProvider_shouldReturnMock() {
        val provider = FeatureFactory.featureFactory.lockSettingsFeatureProvider
        assertThat(provider).isEqualTo(featureFactory.lockSettingsFeatureProvider)
    }

    @Test
    fun getLockSettingsLogger_shouldReturnMock() {
        val mockLogger = mock<LockSettingsLogger>()
        whenever(featureFactory.lockSettingsFeatureProvider.getLockSettingsLogger())
            .thenReturn(mockLogger)

        val logger =
            FeatureFactory.featureFactory.lockSettingsFeatureProvider.getLockSettingsLogger()
        assertThat(logger).isEqualTo(mockLogger)
    }
}
