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

package com.android.settings.metrics

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.instrumentation.SettingsStatsLog
import com.google.common.truth.Truth.assertThat
import java.util.ArrayList
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsApiProviderMetricsLoggerTest.ShadowSettingsStatsLog::class])
class SettingsApiProviderMetricsLoggerTest {

    private lateinit var logger: SettingsApiProviderMetricsLoggerImpl
    private lateinit var context: Context

    @Before
    fun setUp() {
        ShadowSettingsStatsLog.reset()
        context = ApplicationProvider.getApplicationContext()
        logger = SettingsApiProviderMetricsLoggerImpl(context)
    }

    @Test
    fun logOperation_withScreenKeysAndPreferenceKeys_passesRawStringsDirectly() {
        val screenKeys = listOf("display", "sound", "custom_screen")
        val prefKeys = listOf("wifi_toggle", "custom_pref")

        logger.logOperation(
            callerSource = SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION,
            callingUid = 1000,
            operationType = SettingsEnums.SETTINGS_API_OPERATION_TYPE_GET_PREFERENCES,
            screenKeys = screenKeys,
            preferenceKeys = prefKeys,
            result = SettingsEnums.SETTINGS_API_RESULT_SUCCESS,
            latencyMs = 150L,
        )

        val events = ShadowSettingsStatsLog.getWrittenEvents()
        assertThat(events).hasSize(1)
        val event = events[0]
        assertThat(event.atomId)
            .isEqualTo(SettingsStatsLog.SETTINGS_API_PROVIDER_OPERATION_REPORTED)
        assertThat(event.callerSource)
            .isEqualTo(SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION)
        assertThat(event.callingUid).isEqualTo(1000)
        assertThat(event.operationType)
            .isEqualTo(SettingsEnums.SETTINGS_API_OPERATION_TYPE_GET_PREFERENCES)
        assertThat(event.screenKeys).isEmpty()
        assertThat(event.rawScreenKeys)
            .asList()
            .containsExactly("display", "sound", "custom_screen")
            .inOrder()
        assertThat(event.preferenceKeys).isEmpty()
        assertThat(event.rawPreferenceKeys)
            .asList()
            .containsExactly("wifi_toggle", "custom_pref")
            .inOrder()
        assertThat(event.result).isEqualTo(SettingsEnums.SETTINGS_API_RESULT_SUCCESS)
        assertThat(event.latencyMillis).isEqualTo(150L)
    }

    @Test
    fun logOperation_withEmptyKeys_passesEmptyArrays() {
        logger.logOperation(
            callerSource = SettingsEnums.SETTINGS_API_CALLER_SOURCE_APP_FUNCTION,
            callingUid = 2000,
            operationType = SettingsEnums.SETTINGS_API_OPERATION_TYPE_GET_SCREENS,
            screenKeys = emptyList(),
            preferenceKeys = emptyList(),
            result = SettingsEnums.SETTINGS_API_RESULT_FAILED,
            latencyMs = 50L,
        )

        val events = ShadowSettingsStatsLog.getWrittenEvents()
        assertThat(events).hasSize(1)
        val event = events[0]
        assertThat(event.screenKeys).isEmpty()
        assertThat(event.rawScreenKeys).isEmpty()
        assertThat(event.preferenceKeys).isEmpty()
        assertThat(event.rawPreferenceKeys).isEmpty()
        assertThat(event.result).isEqualTo(SettingsEnums.SETTINGS_API_RESULT_FAILED)
        assertThat(event.latencyMillis).isEqualTo(50L)
    }

    @Implements(SettingsStatsLog::class)
    class ShadowSettingsStatsLog {

        companion object {
            private val writtenEvents: MutableList<LoggedOperationEvent> = ArrayList()

            @JvmStatic
            @Implementation
            fun write(
                atomId: Int,
                callerSource: Int,
                callingUid: Int,
                operationType: Int,
                screenKeys: IntArray,
                rawScreenKeys: Array<String>,
                preferenceKeys: IntArray,
                rawPreferenceKeys: Array<String>,
                result: Int,
                latencyMillis: Long,
            ) {
                writtenEvents.add(
                    LoggedOperationEvent(
                        atomId = atomId,
                        callerSource = callerSource,
                        callingUid = callingUid,
                        operationType = operationType,
                        screenKeys = screenKeys,
                        rawScreenKeys = rawScreenKeys,
                        preferenceKeys = preferenceKeys,
                        rawPreferenceKeys = rawPreferenceKeys,
                        result = result,
                        latencyMillis = latencyMillis,
                    )
                )
            }

            fun getWrittenEvents(): List<LoggedOperationEvent> = writtenEvents

            fun reset() {
                writtenEvents.clear()
            }
        }
    }

    data class LoggedOperationEvent(
        val atomId: Int,
        val callerSource: Int,
        val callingUid: Int,
        val operationType: Int,
        val screenKeys: IntArray,
        val rawScreenKeys: Array<String>,
        val preferenceKeys: IntArray,
        val rawPreferenceKeys: Array<String>,
        val result: Int,
        val latencyMillis: Long,
    )
}
