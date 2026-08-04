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
@file:Suppress("DEPRECATION")

package com.android.settings.datetime

import android.Manifest.permission.MANAGE_TIME_AND_ZONE_DETECTION
import android.Manifest.permission.WRITE_SETTINGS
import android.app.time.Capabilities.CAPABILITY_NOT_ALLOWED
import android.app.time.Capabilities.CAPABILITY_NOT_APPLICABLE
import android.app.time.Capabilities.CAPABILITY_NOT_SUPPORTED
import android.app.time.Capabilities.CAPABILITY_POSSESSED
import android.app.time.TimeConfiguration
import android.app.time.TimeManager
import android.app.time.TimeZoneConfiguration
import android.app.time.UnixEpochTime
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import com.android.settings.R
import com.android.settings.datetime.timezone.model.TimeZoneData
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.Date
import com.android.settingslib.metadata.preferencesapi.types.GeneratedType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.types.TimeOfDay
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.absoluteValue

// LINT.IfChange
@ProvidePreferenceScreen(DateTimeSettingsApiScreen.KEY)
class DateTimeSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        purpose = R.string.date_time_settings_purpose,
        fragment = DateTimeSettings::class,
        alreadyPartiallyMigrated = DateTimeSettingsScreen::class,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }

        buildAutoTimePreferences()
        buildManualDateTimePreferences()
        buildAutoTimeZonePreferences()
        buildLocationTimeZonePreferences()
        buildTimeZonePreferences()
        buildTimeFormatPreferences()
        buildNotificationPreferences()
    }

    private fun getTimeManager(context: Context): TimeManager =
        context.getSystemService(TimeManager::class.java)
            ?: error(context.getString(R.string.time_manager_service_not_available))

    private fun buildAutoTimePreferences() {
        preference(
            key = AUTO_TIME_KEY,
            type = AnyBoolean,
            purpose = R.string.auto_date_time_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeCapabilitiesAndConfig.configuration.isAutoDetectionEnabled
                }
            }
            set {
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val newTimeConfig =
                        TimeConfiguration.Builder().setAutoDetectionEnabled(value).build()

                    val success = timeManager.updateTimeConfiguration(newTimeConfig)
                    if (!success) {
                        error(apiContext.getString(R.string.failed_to_update_time_configuration))
                    }
                }
            }
        }
    }

    private fun buildManualDateTimePreferences() {
        preference(
            key = DATE_KEY,
            type = Date,
            purpose = R.string.manual_date_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val timeManager = getTimeManager(context)
                    val currentInstant =
                        Instant.ofEpochMilli(
                            timeManager.timeState.unixEpochTime.unixEpochTimeMillis
                        )
                    val zoneId = ZoneId.of(timeManager.timeZoneState.id)
                    currentInstant.atZone(zoneId).toLocalDate()
                }
            }
            set {
                precondition(R.string.manual_date_time_precondition) {
                    val timeManager = getTimeManager(context)
                    if (
                        timeManager.timeCapabilitiesAndConfig.configuration.isAutoDetectionEnabled
                    ) {
                        InvalidPreference(
                            KEY,
                            AUTO_TIME_KEY,
                            apiContext.getString(R.string.manual_date_auto_time_enabled_error),
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val timeZoneState = timeManager.timeZoneState
                    val currentInstant =
                        Instant.ofEpochMilli(
                            timeManager.timeState.unixEpochTime.unixEpochTimeMillis
                        )
                    val zoneId = ZoneId.of(timeZoneState.id)
                    val currentZonedDateTime = currentInstant.atZone(zoneId)
                    val newZonedDateTime =
                        currentZonedDateTime
                            .withYear(value.year)
                            .withMonth(value.monthValue)
                            .withDayOfMonth(value.dayOfMonth)
                    val timeMillis = newZonedDateTime.toInstant().toEpochMilli()

                    val unixEpochTime =
                        UnixEpochTime(
                            /* elapsedRealtimeMillis= */ SystemClock.elapsedRealtime(),
                            /* unixEpochTimeMillis= */ timeMillis,
                        )

                    val success = timeManager.setManualTime(unixEpochTime)
                    if (success) {
                        timeManager.confirmTime(unixEpochTime)
                    } else {
                        error(apiContext.getString(R.string.failed_to_set_date))
                    }
                }
            }
        }

        preference(
            key = TIME_KEY,
            type = TimeOfDay,
            purpose = R.string.manual_time_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val timeManager = getTimeManager(context)
                    val currentInstant =
                        Instant.ofEpochMilli(
                            timeManager.timeState.unixEpochTime.unixEpochTimeMillis
                        )
                    val zoneId = ZoneId.of(timeManager.timeZoneState.id)
                    currentInstant.atZone(zoneId).toLocalTime().withSecond(0).withNano(0)
                }
            }
            set {
                precondition(R.string.manual_date_time_precondition) {
                    val timeManager = getTimeManager(context)
                    if (
                        timeManager.timeCapabilitiesAndConfig.configuration.isAutoDetectionEnabled
                    ) {
                        InvalidPreference(
                            KEY,
                            AUTO_TIME_KEY,
                            apiContext.getString(R.string.manual_time_auto_time_enabled_error),
                        )
                    } else {
                        Allowed
                    }
                }

                execute { value ->
                    val timeManager = getTimeManager(context)

                    val timeZoneState = timeManager.timeZoneState
                    val currentInstant =
                        Instant.ofEpochMilli(
                            timeManager.timeState.unixEpochTime.unixEpochTimeMillis
                        )
                    val zoneId = ZoneId.of(timeZoneState.id)
                    val currentZonedDateTime = currentInstant.atZone(zoneId)
                    val newZonedDateTime =
                        currentZonedDateTime
                            .withHour(value.hour)
                            .withMinute(value.minute)
                            .withSecond(0)
                            .withNano(0)
                    val timeMillis = newZonedDateTime.toInstant().toEpochMilli()

                    val unixEpochTime =
                        UnixEpochTime(
                            /* elapsedRealtimeMillis= */ SystemClock.elapsedRealtime(),
                            /* unixEpochTimeMillis= */ timeMillis,
                        )

                    val success = timeManager.setManualTime(unixEpochTime)
                    if (success) {
                        timeManager.confirmTime(unixEpochTime)
                    } else {
                        error(apiContext.getString(R.string.failed_to_set_time))
                    }
                }
            }
        }
    }

    private fun buildAutoTimeZonePreferences() {
        preference(
            key = AUTO_ZONE_KEY,
            type = AnyBoolean,
            purpose = R.string.auto_time_zone_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeZoneCapabilitiesAndConfig.configuration.isAutoDetectionEnabled
                }
            }
            set {
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val configuration =
                        TimeZoneConfiguration.Builder().setAutoDetectionEnabled(value)

                    val geoDetectionCapability =
                        timeManager.timeZoneCapabilitiesAndConfig.capabilities
                            .configureGeoDetectionEnabledCapability

                    if (
                        !value && // If disabling Auto Time Zone
                            (geoDetectionCapability == CAPABILITY_NOT_APPLICABLE ||
                                geoDetectionCapability == CAPABILITY_POSSESSED)
                    ) {
                        // Also disable Geo Detection as it depends on Auto Time Zone being active.
                        configuration.setGeoDetectionEnabled(false)
                    }

                    val success = timeManager.updateTimeZoneConfiguration(configuration.build())
                    if (!success) {
                        error(
                            apiContext.getString(R.string.failed_to_update_time_zone_configuration)
                        )
                    }
                }
            }
        }
    }

    private fun buildLocationTimeZonePreferences() {
        preference(
            key = USE_LOCATION_TIME_ZONE_KEY,
            type = AnyBoolean,
            purpose = R.string.use_location_time_zone_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.use_location_time_zone_supported_precondition) {
                val timeManager = getTimeManager(context)
                val capability =
                    timeManager.timeZoneCapabilitiesAndConfig.capabilities
                        .configureGeoDetectionEnabledCapability
                if (capability == CAPABILITY_NOT_SUPPORTED) {
                    InvalidPreference(
                        KEY,
                        USE_LOCATION_TIME_ZONE_KEY,
                        apiContext.getString(
                            R.string.geo_time_zone_detection_not_supported_precondition
                        ),
                    )
                } else if (capability == CAPABILITY_NOT_ALLOWED) {
                    InvalidPreference(
                        KEY,
                        USE_LOCATION_TIME_ZONE_KEY,
                        apiContext.getString(
                            R.string.geo_time_zone_detection_not_allowed_precondition
                        ),
                    )
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeZoneCapabilitiesAndConfig.configuration.isGeoDetectionEnabled
                }
            }
            set {
                precondition(R.string.use_location_time_zone_auto_tz_enabled_precondition) {
                    val timeManager = getTimeManager(context)
                    if (
                        !timeManager.timeZoneCapabilitiesAndConfig.configuration
                            .isAutoDetectionEnabled
                    ) {
                        InvalidPreference(
                            KEY,
                            AUTO_ZONE_KEY,
                            apiContext.getString(
                                R.string.use_location_time_zone_auto_tz_disabled_precondition
                            ),
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val configuration =
                        TimeZoneConfiguration.Builder().setGeoDetectionEnabled(value).build()

                    val success = timeManager.updateTimeZoneConfiguration(configuration)
                    if (!success) {
                        error(
                            apiContext.getString(R.string.failed_to_update_time_zone_configuration)
                        )
                    }
                }
            }
        }
    }

    private fun buildTimeZonePreferences() {
        preference(
            key = TIME_ZONE_KEY,
            type =
                GeneratedType<String>(R.string.time_zone_type_description) {
                    cachedAvailableTimeZonesGeneratedValues
                },
            purpose = R.string.time_zone_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeZoneState.id
                }
            }
            set {
                precondition(R.string.manual_time_zone_precondition) {
                    val timeManager = getTimeManager(context)
                    if (
                        timeManager.timeZoneCapabilitiesAndConfig.configuration
                            .isAutoDetectionEnabled
                    ) {
                        InvalidPreference(
                            KEY,
                            AUTO_ZONE_KEY,
                            apiContext.getString(R.string.manual_time_zone_auto_tz_enabled_error),
                        )
                    } else {
                        Allowed
                    }
                }
                valuePrecondition(R.string.time_zone_id_precondition) { value ->
                    if (value in cachedAvailableTimeZoneIds) {
                        Allowed
                    } else {
                        InvalidPreference(
                            KEY,
                            TIME_ZONE_KEY,
                            apiContext.getString(R.string.time_zone_id_invalid_error),
                        )
                    }
                }
                execute { value ->
                    val timeManager = getTimeManager(context)
                    val success = timeManager.setManualTimeZone(value)
                    if (!success) {
                        error(apiContext.getString(R.string.failed_to_set_time_zone))
                    }
                }
            }
        }
    }

    private fun buildTimeFormatPreferences() {
        preference(
            key = TIME_FORMAT_KEY,
            type =
                GeneratedType<String>(R.string.time_format_type_description) {
                    val context = this.context
                    setOf(
                        GeneratedValue(
                            TIME_FORMAT_AUTOMATIC.safe(),
                            context.getString(R.string.time_format_automatic).safe(),
                        ),
                        GeneratedValue(
                            TIME_FORMAT_12_HOUR.safe(),
                            context.getString(R.string.time_format_12_hour).safe(),
                        ),
                        GeneratedValue(
                            TIME_FORMAT_24_HOUR.safe(),
                            context.getString(R.string.time_format_24_hour).safe(),
                        ),
                    )
                },
            purpose = R.string.time_format_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    Settings.System.getString(context.contentResolver, Settings.System.TIME_12_24)
                        ?: TIME_FORMAT_AUTOMATIC
                }
            }
            set {
                permissions(WRITE_SETTINGS)
                execute { value ->
                    val settingsValue = if (value == TIME_FORMAT_AUTOMATIC) null else value
                    Settings.System.putString(
                        context.contentResolver,
                        Settings.System.TIME_12_24,
                        settingsValue,
                    )

                    val timeChanged = Intent(Intent.ACTION_TIME_CHANGED)
                    timeChanged.addFlags(Intent.FLAG_RECEIVER_INCLUDE_BACKGROUND)
                    val timeFormatPreference =
                        when (settingsValue) {
                            TIME_FORMAT_24_HOUR -> Intent.EXTRA_TIME_PREF_VALUE_USE_24_HOUR
                            TIME_FORMAT_12_HOUR -> Intent.EXTRA_TIME_PREF_VALUE_USE_12_HOUR
                            else -> Intent.EXTRA_TIME_PREF_VALUE_USE_LOCALE_DEFAULT
                        }
                    timeChanged.putExtra(
                        Intent.EXTRA_TIME_PREF_24_HOUR_FORMAT,
                        timeFormatPreference,
                    )
                    context.sendBroadcastAsUser(timeChanged, UserHandle.ALL)
                }
            }
        }
    }

    private fun buildNotificationPreferences() {
        preference(
            key = TIME_ZONE_CHANGE_NOTIFICATIONS_KEY,
            type = AnyBoolean,
            purpose = R.string.time_zone_change_notifications_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)

            precondition(R.string.time_zone_change_notifications_precondition) {
                val timeManager = getTimeManager(context)
                val capability =
                    timeManager.timeZoneCapabilitiesAndConfig.capabilities
                        .configureNotificationsEnabledCapability
                if (capability == CAPABILITY_NOT_SUPPORTED) {
                    InvalidPreference(
                        KEY,
                        TIME_ZONE_CHANGE_NOTIFICATIONS_KEY,
                        apiContext.getString(
                            R.string.time_zone_change_notifications_not_supported_precondition
                        ),
                    )
                } else if (capability == CAPABILITY_NOT_ALLOWED) {
                    InvalidPreference(
                        KEY,
                        TIME_ZONE_CHANGE_NOTIFICATIONS_KEY,
                        apiContext.getString(
                            R.string.time_zone_change_notifications_not_allowed_precondition
                        ),
                    )
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeZoneCapabilitiesAndConfig.configuration
                        .areNotificationsEnabled()
                }
            }
            set {
                precondition(R.string.time_zone_change_notifications_precondition) {
                    val timeManager = getTimeManager(context)
                    if (
                        !timeManager.timeZoneCapabilitiesAndConfig.configuration
                            .isAutoDetectionEnabled
                    ) {
                        InvalidPreference(
                            KEY,
                            AUTO_ZONE_KEY,
                            apiContext.getString(
                                R.string
                                    .time_zone_change_notifications_auto_tz_disabled_precondition
                            ),
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val configuration =
                        TimeZoneConfiguration.Builder().setNotificationsEnabled(value).build()

                    val success = timeManager.updateTimeZoneConfiguration(configuration)
                    if (!success) {
                        error("TimeManager.updateTimeZoneConfiguration() failed")
                    }
                }
            }
        }

        preference(
            key = TIME_ZONE_OFFSET_CHANGE_NOTIFICATION_KEY,
            type = AnyBoolean,
            purpose = R.string.time_zone_offset_change_notification_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            permissions(MANAGE_TIME_AND_ZONE_DETECTION)

            precondition(R.string.time_zone_offset_change_notification_precondition) {
                if (
                    !android.timezone.flags.Flags.enableTimeZoneOffsetChangeBroadcast() &&
                        !android.timezone.flags.Flags.timeZoneOffsetChangeNotifications()
                ) {
                    InvalidPreference(
                        KEY,
                        TIME_ZONE_OFFSET_CHANGE_NOTIFICATION_KEY,
                        apiContext.getString(
                            R.string.time_zone_offset_change_notification_not_supported_precondition
                        ),
                    )
                } else {
                    val timeManager = getTimeManager(context)
                    val capability =
                        timeManager.timeZoneCapabilitiesAndConfig.capabilities
                            .configureTimeZoneOffsetChangeNotificationsEnabledCapability
                    if (capability == CAPABILITY_NOT_SUPPORTED) {
                        InvalidPreference(
                            KEY,
                            TIME_ZONE_OFFSET_CHANGE_NOTIFICATION_KEY,
                            apiContext.getString(
                                R.string
                                    .time_zone_offset_change_notification_not_supported_precondition
                            ),
                        )
                    } else if (capability == CAPABILITY_NOT_ALLOWED) {
                        InvalidPreference(
                            KEY,
                            TIME_ZONE_OFFSET_CHANGE_NOTIFICATION_KEY,
                            apiContext.getString(
                                R.string
                                    .time_zone_offset_change_notification_not_allowed_precondition
                            ),
                        )
                    } else {
                        Allowed
                    }
                }
            }

            get {
                execute {
                    val timeManager = getTimeManager(context)
                    timeManager.timeZoneCapabilitiesAndConfig.configuration
                        .areTimeZoneOffsetChangeNotificationsEnabled()
                }
            }
            set {
                execute { value ->
                    val timeManager = getTimeManager(context)

                    val configuration =
                        TimeZoneConfiguration.Builder()
                            .setTimeZoneOffsetChangeNotificationsEnabled(value)
                            .build()

                    val success = timeManager.updateTimeZoneConfiguration(configuration)
                    if (!success) {
                        error("TimeManager.updateTimeZoneConfiguration() failed")
                    }
                }
            }
        }

        preference(
            key = TIME_ZONE_OFFSET_INFO_KEY,
            type = Date,
            purpose = R.string.time_zone_offset_info_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                precondition(R.string.time_zone_offset_change_notification_precondition) {
                    if (
                        !android.timezone.flags.Flags.enableTimeZoneOffsetChangeBroadcast() &&
                            !android.timezone.flags.Flags.timeZoneOffsetChangeNotifications()
                    ) {
                        InvalidPreference(
                            KEY,
                            TIME_ZONE_OFFSET_INFO_KEY,
                            apiContext.getString(
                                R.string
                                    .time_zone_offset_change_notification_not_supported_precondition
                            ),
                        )
                    } else {
                        val timeZone = java.util.TimeZone.getDefault()
                        val zoneRules = timeZone.toZoneId().rules
                        val nextDstTransition = zoneRules.nextTransition(java.time.Instant.now())
                        if (nextDstTransition == null) {
                            InvalidPreference(
                                KEY,
                                TIME_ZONE_OFFSET_INFO_KEY,
                                apiContext.getString(
                                    R.string.time_zone_offset_info_no_next_transition_purpose
                                ),
                            )
                        } else {
                            Allowed
                        }
                    }
                }
                execute {
                    val timeZone = java.util.TimeZone.getDefault()
                    val zoneRules = timeZone.toZoneId().rules
                    val nextDstTransition =
                        zoneRules.nextTransition(java.time.Instant.now())
                            ?: error("No next transition")

                    val transitionTime = nextDstTransition.instant
                    val zoneId = timeZone.toZoneId()
                    transitionTime.atZone(zoneId).toLocalDate()
                }
            }
        }
    }

    companion object {
        const val KEY = "api_date_time_settings"
        const val AUTO_TIME_KEY = "prf_auto_time_enabled"
        const val DATE_KEY = "prf_date_data"
        const val TIME_KEY = "prf_time_data"
        const val AUTO_ZONE_KEY = "prf_auto_zone_enabled"
        const val TIME_ZONE_KEY = "prf_timezone_data"
        const val TIME_FORMAT_KEY = "prf_24_hour_data"
        const val USE_LOCATION_TIME_ZONE_KEY = "prf_location_time_zone_enabled"
        const val TIME_ZONE_CHANGE_NOTIFICATIONS_KEY = "prf_time_zone_change_notifications_enabled"
        const val TIME_ZONE_OFFSET_CHANGE_NOTIFICATION_KEY =
            "prf_time_zone_offset_change_notification_enabled"
        const val TIME_ZONE_OFFSET_INFO_KEY = "prf_time_zone_offset_change_data"
        private const val TIME_FORMAT_AUTOMATIC = "automatic"
        private const val TIME_FORMAT_12_HOUR = "12"
        private const val TIME_FORMAT_24_HOUR = "24"
        private const val MIN_HOURS_OFFSET = -14
        private const val MAX_HOURS_OFFSET = 12

        private val cachedAvailableTimeZoneIds: Set<String> by lazy {
            val timeZoneData = TimeZoneData.getInstance()
            val regionalTimeZoneIds =
                timeZoneData.regionIds.flatMap { regionId ->
                    timeZoneData.lookupCountryTimeZones(regionId)?.preferredTimeZoneIds
                        ?: emptyList()
                }
            val fixedOffsetTimeZoneIds =
                listOf("Etc/GMT+0") +
                    (MIN_HOURS_OFFSET..MAX_HOURS_OFFSET)
                        .filter { it != 0 }
                        .map { String.format(Locale.US, "Etc/GMT%+d", it) }
            (regionalTimeZoneIds + fixedOffsetTimeZoneIds).toSet()
        }

        private val cachedAvailableTimeZonesGeneratedValues: Set<GeneratedValue<String>> by lazy {
            cachedAvailableTimeZoneIds
                .mapNotNull { tzId ->
                    val tz = TimeZone.getTimeZone(tzId)
                    val displayName = tz.getDisplayName(Locale.US)
                    val offset = tz.getOffset(System.currentTimeMillis())
                    val offsetHours = TimeUnit.MILLISECONDS.toHours(offset.toLong())
                    val offsetMinutes = TimeUnit.MILLISECONDS.toMinutes(offset.toLong()) % 60
                    val offsetString =
                        String.format(
                            Locale.US,
                            "GMT%+03d:%02d",
                            offsetHours,
                            offsetMinutes.absoluteValue,
                        )

                    GeneratedValue(
                        value = tzId.safe(),
                        description = "$tzId ($displayName, $offsetString)".safe(),
                    )
                }
                .toSet()
        }
    }
}
// LINT.ThenChange(DateTimeSettings.java, DateTimeSettingsScreen.kt)
