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
import android.telephony.SecurityAlgorithmUpdate
import android.telephony.SecurityAlgorithmUpdate.SecurityAlgorithm
import com.android.settings.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Maps a [SecurityAlgorithm] integer constant to its human-readable string representation.
 *
 * @param algorithm The [SecurityAlgorithm] constant to resolve.
 * @return The readable string name of the security algorithm, or a localized "not available" string
 *   if unmapped.
 * @receiver [Context] Used to access string resources for fallback values.
 */
fun Context.getSecurityAlgorithmName(@SecurityAlgorithm algorithm: Int): String {
    return when (algorithm) {
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A50 -> "A50"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A51 -> "A51"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A52 -> "A52"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A53 -> "A53"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_A54 -> "A54"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA0 -> "GEA0"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA1 -> "GEA1"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA2 -> "GEA2"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA3 -> "GEA3"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA4 -> "GEA4"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_GEA5 -> "GEA5"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA0 -> "UEA0"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA1 -> "UEA1"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UEA2 -> "UEA2"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA0 -> "EEA0"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA1 -> "EEA1"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA2 -> "EEA2"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_EEA3 -> "EEA3"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA0 -> "NEA0"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA1 -> "NEA1"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA2 -> "NEA2"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_NEA3 -> "NEA3"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SIP_NO_IPSEC_CONFIG -> "SIP NO IPSEC CONFIG"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_IMS_NULL -> "IMS NULL"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SIP_NULL -> "SIP NULL"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_AES_GCM -> "AES GCM"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_AES_GMAC -> "AES GMAC"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_AES_CBC -> "AES CBC"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_DES_EDE3_CBC -> "DES EDE3 CBC"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_AES_EDE3_CBC -> "AES EDE3 CBC"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_HMAC_SHA1_96 -> "HMAC SHA1 96"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_HMAC_MD5_96 -> "HMAC MD5 96"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_RTP -> "RTP"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_NULL -> "SRTP NULL"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_AES_COUNTER -> "SRTP AES COUNTER"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_AES_F8 -> "SRTP AES F8"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_SRTP_HMAC_SHA1 -> "SRTP HMAC SHA1"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_ENCR_AES_GCM_16 -> "ENCR AES GCM 16"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_ENCR_AES_CBC -> "ENCR AES CBC"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_AUTH_HMAC_SHA2_256_128 ->
            "AUTH HMAC SHA2 256 128"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_UNKNOWN -> "UNKNOWN"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_OTHER -> "OTHER"
        SecurityAlgorithmUpdate.SECURITY_ALGORITHM_ORYX -> "ORYX"
        else -> getString(R.string.encryption_algorithm_not_available)
    }
}

/**
 * Returns a human-readable, relative date string based on the given timestamp.
 *
 * This function compares the provided timestamp against the current system date. If the timestamp
 * falls on the current day, it returns a localized "Today" string. If it falls on the previous day,
 * it returns a localized "Yesterday" string. For any older dates, it falls back to formatting the
 * timestamp using the provided [dateTimeFormat] pattern.
 *
 * @param timestampMillis The time in milliseconds since the Unix epoch to format.
 * @param dateTimeFormat The [DateTimeFormatter] pattern string (e.g., "MMM dd, yyyy") to use for
 *   dates older than yesterday.
 * @return A relative date string (e.g., "Today", "Yesterday") or a formatted absolute date string.
 * @receiver [Context] Used to retrieve localized string resources for "Today" and "Yesterday".
 */
fun Context.getRelativeDateTitle(
    timestampMillis: Long,
    dateTimeFormatter: DateTimeFormatter,
): String {
    val zoneId = ZoneId.systemDefault()
    val targetDate = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()

    val today = LocalDate.now(zoneId)
    val yesterday = today.minusDays(1)

    return when (targetDate) {
        today -> resources.getString(R.string.today)
        yesterday -> resources.getString(R.string.yesterday)
        else -> {
            timestampMillis.formatDateTimeDefault(dateTimeFormatter)
        }
    }
}

/** Groups security timelines by date string and sorts groups/items descending. */
fun List<CellularSecurityTimeline>.groupByDateDescending():
    Map<String, List<CellularSecurityTimeline>> {
    val dateFormatGroup = "yyyyMMdd"
    val formatter = DateTimeFormatter.ofPattern(dateFormatGroup)

    return this.sortedByDescending { it.timestampMillis }
        .groupBy { it.timestampMillis.formatWith(formatter) }
}

/** Formats a timestamp in milliseconds using the given formatter. */
fun Long.formatWith(formatter: DateTimeFormatter): String {
    return Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(formatter)
}

/** Formats a timestamp in milliseconds using the given DateTimeFormatter. */
fun Long.formatDateTimeDefault(dateTimeFormatter: DateTimeFormatter): String {
    val instant = Instant.ofEpochMilli(this)
    val formatter =
        dateTimeFormatter.withZone(ZoneId.systemDefault()).withLocale(Locale.getDefault())
    return formatter.format(instant)
}
