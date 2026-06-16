/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.appfunctions

import android.app.appsearch.GenericDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.appfunctions.executors.DeviceStateExecutor
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateScreen
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.MockitoJUnit

@RunWith(AndroidJUnit4::class)
class DeviceStateScreenProviderAggregatorTest {

    @get:Rule val mockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var executor1: DeviceStateExecutor
    @Mock private lateinit var executor2: DeviceStateExecutor

    private val params = GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "").build()

    @Test
    fun aggregate_batchGet_combinesResultsFromAllExecutors() = runTest {
        val screen1 =
            DeviceStateScreen(
                namespace = "ns1",
                id = "id1",
                description = "desc1",
                intentUri = "uri1",
                screenKey = "key1",
            )
        val screen2 =
            DeviceStateScreen(
                namespace = "ns2",
                id = "id2",
                description = "desc2",
                intentUri = "uri2",
                screenKey = "key2",
            )
        val batchResponse1 = DeviceStateScreensProviderExecutorResult(listOf(screen1))
        val batchResponse2 = DeviceStateScreensProviderExecutorResult(listOf(screen2))

        `when`(executor1.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params))
            .thenReturn(batchResponse1)
        `when`(executor2.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params))
            .thenReturn(batchResponse2)
        val aggregator = DeviceStateScreenProviderAggregator(listOf(executor1, executor2))

        val response =
            aggregator.aggregate(
                DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
                params,
                "en-US",
            ) as List<DeviceStateScreen>

        assertThat(response).containsExactly(screen1, screen2)
    }

    @Test
    fun aggregate_batchGet_emptyExecutors_returnsEmptyResponse() = runTest {
        val aggregator = DeviceStateScreenProviderAggregator(emptyList())

        val response =
            aggregator.aggregate(
                DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
                params,
                "en-US",
            ) as List<DeviceStateScreen>

        assertThat(response).isEmpty()
    }
}
