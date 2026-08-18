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
package com.android.settings.network.telephony.cellularsecurity

import android.content.Context
import android.telephony.CellularIdentifierDisclosure
import android.telephony.SecurityAlgorithmUpdate
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecurityUtilsTest {

    private lateinit var mContext: Context
    private val zoneId: ZoneId = ZoneId.systemDefault()
    private lateinit var originalZone: TimeZone
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        mContext = ApplicationProvider.getApplicationContext()

        // Save original defaults to restore after tests run
        originalZone = TimeZone.getDefault()
        originalLocale = Locale.getDefault()

        // Force explicit system defaults for deterministic assertions
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        // Restore system defaults
        TimeZone.setDefault(originalZone)
        Locale.setDefault(originalLocale)
    }

    @Test
    fun testGetSecurityAlgorithmName() {
        // For security algorithm - SECURITY_ALGORITHM_ORYX
        var result =
            mContext.getSecurityAlgorithmName(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_ORYX)
        assertEquals("ORYX", result)

        // For security algorithm - SECURITY_ALGORITHM_OTHER
        result = mContext.getSecurityAlgorithmName(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_OTHER)
        assertEquals("OTHER", result)

        // For security algorithm - SECURITY_ALGORITHM_UNKNOWN
        result =
            mContext.getSecurityAlgorithmName(SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UNKNOWN)
        assertEquals("UNKNOWN", result)
    }

    @Test
    fun getRelativeDateTitle_todayTimestamp_returnsTodayString() {
        val todayTimestamp = System.currentTimeMillis()

        val result =
            mContext.getRelativeDateTitle(
                todayTimestamp,
                DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL),
            )

        assertEquals("Today", result)
    }

    @Test
    fun getRelativeDateTitle_yesterdayTimestamp_returnsYesterdayString() {
        val yesterdayTimestamp = Instant.now().minus(Duration.ofDays(1)).toEpochMilli()

        val result =
            mContext.getRelativeDateTitle(
                yesterdayTimestamp,
                DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL),
            )

        assertEquals("Yesterday", result)
    }

    @Test
    fun getRelativeDateTitle_olderTimestamp_returnsFormattedDateString() {
        // 10 days ago
        val olderTimestamp = Instant.now().minus(Duration.ofDays(10)).toEpochMilli()
        val dateFormatPattern = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

        val result = mContext.getRelativeDateTitle(olderTimestamp, dateFormatPattern)

        val expected = olderTimestamp.formatDateTimeDefault(dateFormatPattern)
        assertEquals(expected, result)
    }

    @Test
    fun formatWith_validTimestamp_returnsFormattedString() {
        val timestamp = System.currentTimeMillis()
        val pattern = "yyyy-MM-dd"
        val formatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())

        val result = timestamp.formatWith(formatter)

        val expected =
            Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDateTime().format(formatter)

        assertEquals(expected, result)
    }

    @Test
    fun groupByDateDescending_multipleDates_groupsAndSortsDescending() {
        val dateFormatPattern = "yyyyMMdd"
        val now = Instant.now()

        val timeToday = now.toEpochMilli()
        val timeYesterday = now.minus(Duration.ofDays(1)).toEpochMilli()
        val timeOld = now.minus(Duration.ofDays(10)).toEpochMilli()

        // Unsorted input list with multiple items on the same day
        val itemToday1 = createTimeline(subId = 1, timestamp = timeToday)
        val itemToday2 = createTimeline(subId = 2, timestamp = timeToday + 1000)
        val itemYesterday = createTimeline(subId = 3, timestamp = timeYesterday)
        val itemOld = createTimeline(subId = 4, timestamp = timeOld)

        val timelineList = listOf(itemYesterday, itemToday1, itemOld, itemToday2)

        val groupedMap = timelineList.groupByDateDescending()

        // Keys generated by formatting timestamps
        val formatter = DateTimeFormatter.ofPattern(dateFormatPattern, Locale.getDefault())
        val todayKey = timeToday.formatWith(formatter)
        val yesterdayKey = timeYesterday.formatWith(formatter)
        val oldKey = timeOld.formatWith(formatter)

        // Check map size
        assertEquals(3, groupedMap.size)

        // Check descending sorting within groups
        val todayGroup = groupedMap[todayKey]
        assertEquals(2, todayGroup?.size)
        assertEquals(itemToday2, todayGroup?.get(0)) // itemToday2 has larger timestamp (+1000 ms)
        assertEquals(itemToday1, todayGroup?.get(1))

        assertEquals(listOf(itemYesterday), groupedMap[yesterdayKey])
        assertEquals(listOf(itemOld), groupedMap[oldKey])
    }

    @Test
    fun groupByDateDescending_emptyList_returnsEmptyMap() {
        val emptyList = emptyList<CellularSecurityTimeline>()

        val result = emptyList.groupByDateDescending()

        assertEquals(emptyMap<String, List<CellularSecurityTimeline>>(), result)
    }

    @Test
    fun `formatDateTimeDefault formats correctly with localized short time`() {
        // Given: 2024-01-01 12:00:00 UTC -> 07:00:00 EST (America/New_York)
        val timestamp = 1704110400000L
        val formatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

        // When
        val result = timestamp.formatDateTimeDefault(formatter)

        // Replace non-breaking spaces with standard space for stable text comparison
        val normalizedResult = result.replace('\u202f', ' ').replace('\u00a0', ' ')
        assertEquals("7:00 AM", normalizedResult)
    }

    @Test
    fun `formatDateTimeDefault formats correctly with localized full date`() {
        // Given: 2024-01-01 00:00:00 UTC -> 2023-12-31 19:00:00 EST (America/New_York)
        val timestamp = 1704067200000L
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

        // When
        val result = timestamp.formatDateTimeDefault(formatter)

        // Then (Locale.US full date format includes full day of week, month, day, and year)
        assertEquals("Sunday, December 31, 2023", result)
    }

    @Test
    fun `formatDateTimeDefault formats localized date with different locale`() {
        // Given: Switch to French locale to test locale adaptation
        Locale.setDefault(Locale.FRANCE)

        // 2024-01-01 12:00:00 UTC -> 07:00:00 EST (America/New_York)
        val timestamp = 1704110400000L
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

        // When
        val result = timestamp.formatDateTimeDefault(formatter)

        // Then
        assertEquals("lundi 1 janvier 2024", result)
    }

    private fun createTimeline(subId: Int, timestamp: Long): CellularSecurityTimeline {
        return CellularSecurityTimeline(
            subId,
            CellularIdentifierDisclosure(
                CellularIdentifierDisclosure.NAS_PROTOCOL_MESSAGE_ATTACH_REQUEST,
                1,
                "001001",
                false,
                timestamp,
            ),
        )
    }
}
