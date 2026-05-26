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

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Caching mechanism for a piece of data of type T
 */
class ApiCache<out T> (val log: String, val fetch: suspend () -> T) {
    class Retrieved<T>(val data: T)
    @Volatile
    private var state: Retrieved<T>? = null

    /**
     * Timing mechanism of suspend method given as parameter
     */
    private suspend fun <T> withTimerSuspend(log: String, method: suspend () -> T): T =
        SystemClock.elapsedRealtimeNanos().let { startTime ->
            method().also {
                Log.d(
                    "SYSTEM_SERVICE_API_TIME",
                    "$log: ${SystemClock.elapsedRealtimeNanos() - startTime} ns"
                )
            }
        }

    private val mutex = Mutex()

    /**
     * Gets the value of the cached value
     */
    suspend fun get() : T = (state ?: mutex.withLock {
        state ?: Retrieved(withTimerSuspend(log, fetch)).also { state = it }
    }).data
}