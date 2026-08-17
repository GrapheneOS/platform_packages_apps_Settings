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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settingslib.metadata.marshallParcel
import com.android.settingslib.metadata.unmarshallParcel
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
@OptIn(NotificationInternalApi::class)
class NotificationRepositoryTest {

    private lateinit var context: Context
    private val usageStatsManager = mock<UsageStatsManager>()

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { getSystemService(UsageStatsManager::class.java) } doReturn usageStatsManager
            }
    }

    private fun setFieldValue(obj: Any, fieldName: String, value: Any) {
        val field = obj.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        field.set(obj, value)
    }

    @Test
    fun lastNotificationTimes_queriesUsageStatsManager() = runTest {
        val now = System.currentTimeMillis()
        val eventTime = now - TimeUnit.MINUTES.toMillis(10)
        val event = UsageEvents.Event()
        setFieldValue(event, "mPackage", "com.example.app")
        setFieldValue(event, "mEventType", UsageEvents.Event.NOTIFICATION_INTERRUPTION)
        setFieldValue(event, "mTimeStamp", eventTime)

        val usageEvents = UsageEvents(listOf(event), arrayOf("com.example.app"))
        usageStatsManager.stub {
            on { queryEvents(anyLong(), anyLong()) } doAnswer
                {
                    usageEvents.marshallParcel().unmarshallParcel(UsageEvents.CREATOR)
                }
        }

        val repository = NotificationRepository(context)
        val result = repository.lastNotificationTimes.get()

        assertThat(result).containsEntry("com.example.app", eventTime)
    }

    @Test
    fun lastNotificationTimes_usesCache() = runTest {
        val usageEvents = UsageEvents(emptyList(), emptyArray())
        usageStatsManager.stub {
            on { queryEvents(anyLong(), anyLong()) } doAnswer
                {
                    usageEvents.marshallParcel().unmarshallParcel(UsageEvents.CREATOR)
                }
        }

        val repository = NotificationRepository(context)
        repository.lastNotificationTimes.get()
        repository.lastNotificationTimes.get()

        verify(usageStatsManager, times(1)).queryEvents(anyLong(), anyLong())
    }

    @Test
    fun asNotification_returnsRepository() {
        val apiContext = SettingsApiContext(context)
        assertThat(apiContext.asNotification()).isNotNull()
    }
}
