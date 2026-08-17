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

package com.android.settings.notification

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.annotation.OpenForTesting
import com.android.settings.api.ApiCache
import com.android.settings.api.asSettings
import com.android.settingslib.datastore.ApiContext
import java.util.concurrent.TimeUnit

/** Repository layer for interacting with Notification-related values. */
@OpenForTesting
open class NotificationRepository(private val context: Context) {
    @NotificationInternalApi
    open val lastNotificationTimes =
        ApiCache("getLastNotificationTimes") { queryLastNotificationTimes(context) }

    companion object {
        private val LAST_NOTIFICATION_TIME_CUTOFF_MS = TimeUnit.DAYS.toMillis(7)

        private fun queryLastNotificationTimes(context: Context): Map<String, Long> {
            val usageStatsManager =
                context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
            val now = System.currentTimeMillis()
            val startTimeMs = now - LAST_NOTIFICATION_TIME_CUTOFF_MS
            val events = usageStatsManager.queryEvents(startTimeMs, now)
            val map = mutableMapOf<String, Long>()
            val event = UsageEvents.Event()
            while (events.getNextEvent(event)) {
                if (event.eventType == UsageEvents.Event.NOTIFICATION_INTERRUPTION) {
                    val pkg = event.packageName
                    val time = event.timeStamp
                    val maxTime = map[pkg] ?: 0L
                    if (time > maxTime) {
                        map[pkg] = time
                    }
                }
            }
            return map
        }
    }
}

@RequiresOptIn(
    level = RequiresOptIn.Level.ERROR,
    message = "This API is restricted to the com.android.settings.notification package.",
)
@Retention(AnnotationRetention.BINARY)
annotation class NotificationInternalApi

@OptIn(NotificationInternalApi::class)
fun ApiContext.asNotification() = this.asSettings().notificationRepository
