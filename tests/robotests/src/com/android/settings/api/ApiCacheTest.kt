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

package com.android.settings.api

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Before
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowSystemClock

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ApiCacheTest {

    @Before
    fun setUp() {
        ShadowLog.stream = System.out
    }

    @Test
    fun get_measuresTimeAndLogsCorrectly() = runTest {
        val logLabel = "test_perf_log"
        val delayDuration = Duration.ofMillis(100)

        val cache = ApiCache(logLabel) {
            ShadowSystemClock.advanceBy(delayDuration)
            "done"
        }

        cache.get()

        val logItems = ShadowLog.getLogsForTag("SYSTEM_SERVICE_API_TIME")
        assertThat(logItems).hasSize(1)

        val logItem = logItems[0]
        assertThat(logItem.type).isEqualTo(Log.DEBUG)

        val expectedNanos = delayDuration.toNanos()
        assertThat(logItem.msg).isEqualTo("$logLabel: $expectedNanos ns")
    }

    @Test
    fun get_firstTime_callsFetch() = runTest {
        val fetchCount = AtomicInteger(0)
        val cache = ApiCache("test_log") {
            fetchCount.incrementAndGet()
            "data"
        }

        assertThat(fetchCount.get()).isEqualTo(0) // Lazy initialization

        val result = cache.get()

        assertThat(result).isEqualTo("data")
        assertThat(fetchCount.get()).isEqualTo(1)
    }

    @Test
    fun get_subsequentTimes_returnsCachedValueAndDoesNotCallFetch() = runTest {
        val fetchCount = AtomicInteger(0)
        val cache = ApiCache("test_log") {
            fetchCount.incrementAndGet()
            "data"
        }

        cache.get()
        val result = cache.get()

        assertThat(result).isEqualTo("data")
        assertThat(fetchCount.get()).isEqualTo(1) // Only called once
    }

    @Test
    fun get_concurrentCalls_callsFetchOnlyOnce() = runTest {
        val fetchCount = AtomicInteger(0)
        val deferredFetch = CompletableDeferred<String>()
        val cache = ApiCache("test_log") {
            fetchCount.incrementAndGet()
            deferredFetch.await()
        }

        val job1 = async { cache.get() }
        val job2 = async { cache.get() }

        delay(50.milliseconds)
        assertThat(fetchCount.get()).isEqualTo(1)

        deferredFetch.complete("data")

        val result1 = job1.await()
        val result2 = job2.await()

        assertThat(result1).isEqualTo("data")
        assertThat(result2).isEqualTo("data")
        assertThat(fetchCount.get()).isEqualTo(1)
    }
}
