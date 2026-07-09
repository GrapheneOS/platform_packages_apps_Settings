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
package com.android.settings.datetime

import android.Manifest
import android.app.Application
import android.app.time.Capabilities
import android.app.time.TimeConfiguration
import android.app.time.TimeManager
import android.app.time.TimeState
import android.app.time.TimeZoneConfiguration
import android.app.time.TimeZoneState
import android.app.time.UnixEpochTime
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.InvalidPreferenceException
import com.android.settings.testutils2.InvalidValueException
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowTimeManager
import org.robolectric.shadows.ShadowTimeManager.CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY
import org.robolectric.shadows.ShadowTimeManager.CONFIGURE_GEO_DETECTION_CAPABILITY
import org.robolectric.shadows.ShadowTimeManager.CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY
import org.robolectric.shadows.ShadowTimeManager.CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY
import org.robolectric.shadows.ShadowTimeManager.CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowTimeManager::class])
class DateTimeSettingsApiScreenTest {
    @get:Rule val flagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var timeManager: TimeManager
    private lateinit var shadowTimeManager: ShadowTimeManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tester = ApiTester(DateTimeSettingsApiScreen(), context)
        timeManager = context.getSystemService(TimeManager::class.java)!!
        shadowTimeManager = Shadow.extract<ShadowTimeManager>(timeManager)

        // Grant permission
        Shadows.shadowOf(context.applicationContext as Application)
            .grantPermissions(
                Manifest.permission.MANAGE_TIME_AND_ZONE_DETECTION,
                Manifest.permission.WRITE_SETTINGS,
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    fun autoDateTime_get_timeManagerNull_throwsException() {
        val customContext =
            object : android.content.ContextWrapper(context) {
                override fun getSystemService(name: String): Any? {
                    if (name == Context.TIME_MANAGER_SERVICE) {
                        return null
                    }
                    return super.getSystemService(name)
                }
            }
        val customTester = ApiTester(DateTimeSettingsApiScreen(), customContext)

        assertThrows(IllegalStateException::class.java) { customTester.get<Boolean>("prf_auto_time_enabled") }
    }

    @Test
    fun autoDateTime_get_returnsValue() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        val value = tester.get<Boolean>("prf_auto_time_enabled")

        assertThat(value).isTrue()
    }

    @Test
    fun autoDateTime_set_updateConfiguration_false_throwsException() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        val spyTimeManager = spy(timeManager)
        doReturn(false).`when`(spyTimeManager).updateTimeConfiguration(any())
        Shadow.extract<ShadowContextImpl>((context as Application).baseContext)
            .setSystemService(Context.TIME_MANAGER_SERVICE, spyTimeManager)

        val e = assertThrows(IllegalStateException::class.java) { tester.set("prf_auto_time_enabled", false) }
        assertThat(e.message)
            .contains(context.getString(R.string.failed_to_update_time_configuration))
    }

    @Test
    fun autoDateTime_set_updatesConfiguration() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        tester.set("prf_auto_time_enabled", false)

        assertThat(shadowTimeManager.timeConfiguration.isAutoDetectionEnabled).isFalse()
    }

    @Test
    fun date_get_returnsValue() {
        setMockTimeAndZone("2026-03-23T12:00:00Z")

        val value = tester.get<String>("prf_date_data")

        assertThat(value).isEqualTo("2026-03-23")
    }

    @Test
    fun date_set_setManualTime_false_throwsException() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        val spyTimeManager = spy(timeManager)
        doReturn(false).`when`(spyTimeManager).setManualTime(any())
        Shadow.extract<ShadowContextImpl>((context as Application).baseContext)
            .setSystemService(Context.TIME_MANAGER_SERVICE, spyTimeManager)

        setMockTimeAndZone("2026-03-22T00:00:00Z")

        val e = assertThrows(IllegalStateException::class.java) { tester.set("prf_date_data", "2026-03-23") }
        assertThat(e.message).contains(context.getString(R.string.failed_to_set_date))
    }

    @Test
    fun date_set_updatesConfiguration() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        setMockTimeAndZone("2026-03-22T00:00:00Z")

        tester.set("prf_date_data", "2026-03-23")

        val manualTime = shadowTimeManager.lastManualTime as UnixEpochTime?
        assertThat(manualTime).isNotNull()
        val manualInstant = java.time.Instant.ofEpochMilli(manualTime!!.unixEpochTimeMillis)
        val zoneId = java.time.ZoneId.of("UTC")
        val manualLocalDate = manualInstant.atZone(zoneId).toLocalDate()

        assertThat(manualLocalDate.year).isEqualTo(2026)
        assertThat(manualLocalDate.monthValue).isEqualTo(3)
        assertThat(manualLocalDate.dayOfMonth).isEqualTo(23)
        assertThat(shadowTimeManager.lastConfirmedTime).isEqualTo(manualTime)
    }

    @Test
    fun date_set_autoDetectionEnabled_throwsException() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_date_data", "2026-03-23")
            }
        assertThat(e)
            .hasMessageThat()
            .contains(context.getString(R.string.manual_date_auto_time_enabled_error))
    }

    @Test
    fun time_get_returnsValue() {
        setMockTimeAndZone("2026-03-23T13:37:00Z")

        val value = tester.get<String>("prf_time_data")

        assertThat(value).isEqualTo("13:37")
    }

    @Test
    fun time_set_setManualTime_false_throwsException() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        val spyTimeManager = spy(timeManager)
        doReturn(false).`when`(spyTimeManager).setManualTime(any())
        Shadow.extract<ShadowContextImpl>((context as Application).baseContext)
            .setSystemService(Context.TIME_MANAGER_SERVICE, spyTimeManager)

        setMockTimeAndZone("2026-03-23T12:00:00Z")

        val e = assertThrows(IllegalStateException::class.java) { tester.set("prf_time_data", "13:37") }
        assertThat(e.message).contains(context.getString(R.string.failed_to_set_time))
    }

    @Test
    fun time_set_updatesConfiguration() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        setMockTimeAndZone("2026-03-23T12:00:00Z")

        tester.set("prf_time_data", "13:37")

        val manualTime = shadowTimeManager.lastManualTime as UnixEpochTime?
        assertThat(manualTime).isNotNull()
        val manualInstant = java.time.Instant.ofEpochMilli(manualTime!!.unixEpochTimeMillis)
        val zoneId = java.time.ZoneId.of("UTC")
        val manualLocalTime = manualInstant.atZone(zoneId).toLocalTime().withSecond(0).withNano(0)

        assertThat(manualLocalTime.hour).isEqualTo(13)
        assertThat(manualLocalTime.minute).isEqualTo(37)
        assertThat(shadowTimeManager.lastConfirmedTime).isEqualTo(manualTime)
    }

    @Test
    fun time_set_autoDetectionEnabled_throwsException() {
        shadowTimeManager.setTimeCapabilityState(
            CONFIGURE_TIME_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeConfiguration(
            TimeConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e = assertThrows(InvalidPreferenceException::class.java) { tester.set("prf_time_data", "13:37") }
        assertThat(e)
            .hasMessageThat()
            .contains(context.getString(R.string.manual_time_auto_time_enabled_error))
    }

    @Test
    fun autoTimeZone_get_returnsValue() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        val value = tester.get<Boolean>("prf_auto_zone_enabled")

        assertThat(value).isTrue()
    }

    @Test
    fun autoTimeZone_set_updatesConfiguration() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_APPLICABLE,
        )

        tester.set("prf_auto_zone_enabled", true)

        assertThat(timeManager.timeZoneCapabilitiesAndConfig.configuration.isAutoDetectionEnabled)
            .isTrue()
    }

    @Test
    fun autoTimeZone_setFalse_disablesGeoDetection() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setGeoDetectionEnabled(true)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        tester.set("prf_auto_zone_enabled", false)

        val config = timeManager.timeZoneCapabilitiesAndConfig.configuration
        assertThat(config.isAutoDetectionEnabled).isFalse()
        assertThat(config.isGeoDetectionEnabled).isFalse()
    }

    @Test
    fun autoTimeZone_setFalse_capabilityNotApplicable_disablesGeoDetection() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setGeoDetectionEnabled(true)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_APPLICABLE,
        )

        tester.set("prf_auto_zone_enabled", false)

        val config = timeManager.timeZoneCapabilitiesAndConfig.configuration
        assertThat(config.isAutoDetectionEnabled).isFalse()
        assertThat(config.isGeoDetectionEnabled).isFalse()
    }

    @Test
    fun autoTimeZone_setFalse_capabilityNotSupported_doesNotDisableGeoDetection() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setGeoDetectionEnabled(true)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_AUTO_DETECTION_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )

        tester.set("prf_auto_zone_enabled", false)

        val config = timeManager.timeZoneCapabilitiesAndConfig.configuration
        assertThat(config.isAutoDetectionEnabled).isFalse()
        // ShadowTimeManager replaces the configuration entirely instead of merging,
        // so we verify it was not explicitly changed.
        assertThat(config.hasIsGeoDetectionEnabled()).isFalse()
    }

    @Test
    fun useLocationTimeZone_get_returnsValue() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setGeoDetectionEnabled(true).build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        val value = tester.get<Boolean>("prf_location_time_zone_enabled")

        assertThat(value).isTrue()
    }

    @Test
    fun useLocationTimeZone_set_updatesConfiguration() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setGeoDetectionEnabled(false)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        tester.set("prf_location_time_zone_enabled", true)

        assertThat(timeManager.timeZoneCapabilitiesAndConfig.configuration.isGeoDetectionEnabled)
            .isTrue()
    }

    @Test
    fun useLocationTimeZone_get_notSupported_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_location_time_zone_enabled")
            }
        assertThat(e.message)
            .contains(
                context.getString(R.string.geo_time_zone_detection_not_supported_precondition)
            )
    }

    @Test
    fun useLocationTimeZone_get_notAllowed_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_location_time_zone_enabled")
            }
        assertThat(e.message)
            .contains(context.getString(R.string.geo_time_zone_detection_not_allowed_precondition))
    }

    @Test
    fun useLocationTimeZone_set_notSupported_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_location_time_zone_enabled", true)
            }
        assertThat(e)
            .hasMessageThat()
            .contains(
                context.getString(R.string.geo_time_zone_detection_not_supported_precondition)
            )
    }

    @Test
    fun useLocationTimeZone_set_notAllowed_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_location_time_zone_enabled", true)
            }
        assertThat(e)
            .hasMessageThat()
            .contains(context.getString(R.string.geo_time_zone_detection_not_allowed_precondition))
    }

    @Test
    fun useLocationTimeZone_set_autoZoneOff_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_GEO_DETECTION_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_location_time_zone_enabled", true)
            }
        assertThat(e)
            .hasMessageThat()
            .contains(
                context.getString(R.string.use_location_time_zone_auto_tz_disabled_precondition)
            )
    }

    @Test
    fun timeZone_get_returnsValue() {
        shadowTimeManager.setTimeZoneState(TimeZoneState("America/Los_Angeles", false))

        val value = tester.get<String>("prf_timezone_data")

        assertThat(value).isEqualTo("America/Los_Angeles")
    }

    @Test
    fun timeZone_set_updatesConfiguration() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        tester.set("prf_timezone_data", "Europe/London")

        assertThat(shadowTimeManager.lastManualTimeZone).isEqualTo("Europe/London")
    }

    @Test
    fun timeZone_set_autoDetectionEnabled_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_timezone_data", "Europe/London")
            }
        assertThat(e)
            .hasMessageThat()
            .contains(context.getString(R.string.manual_time_zone_auto_tz_enabled_error))
    }

    @Test
    fun timeZone_set_invalidId_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_timezone_data", "Invalid/Time_Zone")
            }
        assertThat(e)
            .hasMessageThat()
            .contains(context.getString(R.string.time_zone_id_invalid_error))
    }

    @Test
    fun timeZone_getPreferenceOptions_returnsValidTimeZones() {
        runBlocking {
            val options = tester.getPreferenceOptions<String>("prf_timezone_data")

            // Assert that the list is not empty and contains some common time zones
            assertThat(options).isNotEmpty()

            val timeZoneIds = options.map { it.first }
            assertThat(timeZoneIds).contains("America/Los_Angeles")
            assertThat(timeZoneIds).contains("Etc/GMT+0")
            assertThat(timeZoneIds).contains("Etc/GMT-14")
            assertThat(timeZoneIds).contains("Etc/GMT+12")

            // Explicitly verify that fixed offsets map properly and don't lose formatting
            val utcOption = options.find { it.first == "Etc/GMT+0" }
            assertThat(utcOption).isNotNull()
            assertThat(utcOption!!.second).contains("Etc/GMT+0")

            // Check that the description uses the expected US Locale format
            val laOption = options.find { it.first == "America/Los_Angeles" }
            assertThat(laOption).isNotNull()
            assertThat(laOption!!.second).contains("GMT-")
        }
    }

    @Test
    fun timeFormat_get_returnsAutomaticForNull() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, null)

        val value = tester.get<String>("prf_24_hour_data")

        assertThat(value).isEqualTo("automatic")
    }

    @Test
    fun timeFormat_get_returns12Hour() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")

        val value = tester.get<String>("prf_24_hour_data")

        assertThat(value).isEqualTo("12")
    }

    @Test
    fun timeFormat_get_returns24Hour() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")

        val value = tester.get<String>("prf_24_hour_data")

        assertThat(value).isEqualTo("24")
    }

    @Test
    fun timeFormat_set_automatic_updatesSettingsAndBroadcasts() {
        assertTimeFormatUpdate(
            setValue = "automatic",
            expectedSettingValue = null,
            expectedBroadcastExtra = Intent.EXTRA_TIME_PREF_VALUE_USE_LOCALE_DEFAULT,
        )
    }

    @Test
    fun timeFormat_set_12hour_updatesSettingsAndBroadcasts() {
        assertTimeFormatUpdate(
            setValue = "12",
            expectedSettingValue = "12",
            expectedBroadcastExtra = Intent.EXTRA_TIME_PREF_VALUE_USE_12_HOUR,
        )
    }

    @Test
    fun timeFormat_set_24hour_updatesSettingsAndBroadcasts() {
        assertTimeFormatUpdate(
            setValue = "24",
            expectedSettingValue = "24",
            expectedBroadcastExtra = Intent.EXTRA_TIME_PREF_VALUE_USE_24_HOUR,
        )
    }

    @Test
    fun timeFormat_getPreferenceOptions_returnsValidOptions() {
        runBlocking {
            val options = tester.getPreferenceOptions<String>("prf_24_hour_data")

            assertThat(options).isNotEmpty()
            val optionValues = options.map { it.first }
            assertThat(optionValues).containsExactly("automatic", "12", "24")
        }
    }

    @Test
    fun timeFormat_set_invalidFormat_throwsException() {
        val e =
            assertThrows(InvalidValueException::class.java) {
                tester.set("prf_24_hour_data", "invalid_format")
            }
        assertThat(e.message).contains("should be among the allowed finite values")
    }

    @Test
    fun timeZoneChangeNotifications_get_returnsValue() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setNotificationsEnabled(true)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        val value = tester.get<Boolean>("prf_time_zone_change_notifications_enabled")

        assertThat(value).isTrue()
    }

    @Test
    fun timeZoneChangeNotifications_set_updatesConfiguration() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .setNotificationsEnabled(false)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        tester.set("prf_time_zone_change_notifications_enabled", true)

        assertThat(
                timeManager.timeZoneCapabilitiesAndConfig.configuration.areNotificationsEnabled()
            )
            .isTrue()
    }

    @Test
    fun timeZoneChangeNotifications_get_notSupported_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_time_zone_change_notifications_enabled")
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_change_notifications_not_supported_precondition
                )
            )
    }

    @Test
    fun timeZoneChangeNotifications_get_notAllowed_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_time_zone_change_notifications_enabled")
            }
        assertThat(e.message)
            .contains(
                context.getString(R.string.time_zone_change_notifications_not_allowed_precondition)
            )
    }

    @Test
    fun timeZoneChangeNotifications_set_notSupported_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_time_zone_change_notifications_enabled", true)
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_change_notifications_not_supported_precondition
                )
            )
    }

    @Test
    fun timeZoneChangeNotifications_set_notAllowed_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_time_zone_change_notifications_enabled", true)
            }
        assertThat(e.message)
            .contains(
                context.getString(R.string.time_zone_change_notifications_not_allowed_precondition)
            )
    }

    @Test
    fun timeZoneChangeNotifications_set_autoZoneOff_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(false).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_time_zone_change_notifications_enabled", true)
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_change_notifications_auto_tz_disabled_precondition
                )
            )
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_get_returnsValue() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setTimeZoneOffsetChangeNotificationsEnabled(true)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        val value = tester.get<Boolean>("prf_time_zone_offset_change_notification_enabled")

        assertThat(value).isTrue()
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_set_updatesConfiguration() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder()
                .setTimeZoneOffsetChangeNotificationsEnabled(false)
                .build()
        )

        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_POSSESSED,
        )

        tester.set("prf_time_zone_offset_change_notification_enabled", true)

        assertThat(
                timeManager.timeZoneCapabilitiesAndConfig.configuration
                    .areTimeZoneOffsetChangeNotificationsEnabled()
            )
            .isTrue()
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_get_notSupported_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_time_zone_offset_change_notification_enabled")
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_offset_change_notification_not_supported_precondition
                )
            )
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_get_notAllowed_throwsException() {
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<Boolean>("prf_time_zone_offset_change_notification_enabled")
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_offset_change_notification_not_allowed_precondition
                )
            )
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_set_notSupported_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_time_zone_offset_change_notification_enabled", true)
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_offset_change_notification_not_supported_precondition
                )
            )
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS)
    fun timeZoneOffsetChangeNotification_set_notAllowed_throwsException() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_ALLOWED,
        )
        timeManager.updateTimeZoneConfiguration(
            TimeZoneConfiguration.Builder().setAutoDetectionEnabled(true).build()
        )

        val e =
            assertThrows(InvalidPreferenceException::class.java) {
                tester.set("prf_time_zone_offset_change_notification_enabled", true)
            }
        assertThat(e.message)
            .contains(
                context.getString(
                    R.string.time_zone_offset_change_notification_not_allowed_precondition
                )
            )
    }

    @Test
    @DisableFlags(
        android.timezone.flags.Flags.FLAG_ENABLE_TIME_ZONE_OFFSET_CHANGE_BROADCAST,
        android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS,
    )
    fun timeZoneOffsetChangeNotification_get_flagDisabled_throwsException() {
        assertThrows(InvalidPreferenceException::class.java) {
            tester.get<Boolean>("prf_time_zone_offset_change_notification_enabled")
        }
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_ENABLE_TIME_ZONE_OFFSET_CHANGE_BROADCAST)
    fun timeZoneOffsetInfo_get_returnsValue() {
        val originalTimeZone = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
            val value = tester.get<String>("prf_time_zone_offset_change_data")
            assertThat(value).isNotNull()
        } finally {
            java.util.TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_ENABLE_TIME_ZONE_OFFSET_CHANGE_BROADCAST)
    fun timeZoneOffsetInfo_get_noNextChange_throwsInvalidPreferenceException() {
        val originalTimeZone = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
            assertThrows(InvalidPreferenceException::class.java) {
                tester.get<String>("prf_time_zone_offset_change_data")
            }
        } finally {
            java.util.TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    @EnableFlags(android.timezone.flags.Flags.FLAG_ENABLE_TIME_ZONE_OFFSET_CHANGE_BROADCAST)
    fun timeZoneOffsetInfo_get_notificationNotSupported_returnsValue() {
        shadowTimeManager.setTimeZoneCapabilityState(
            CONFIGURE_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS_ENABLED_CAPABILITY,
            Capabilities.CAPABILITY_NOT_SUPPORTED,
        )

        val value = tester.get<String>("prf_time_zone_offset_change_data")
        assertThat(value).isNotNull()
    }

    @Test
    @DisableFlags(
        android.timezone.flags.Flags.FLAG_ENABLE_TIME_ZONE_OFFSET_CHANGE_BROADCAST,
        android.timezone.flags.Flags.FLAG_TIME_ZONE_OFFSET_CHANGE_NOTIFICATIONS,
    )
    fun timeZoneOffsetInfo_get_flagsDisabled_throwsException() {
        assertThrows(InvalidPreferenceException::class.java) {
            tester.get<String>("prf_time_zone_offset_change_data")
        }
    }

    private fun assertTimeFormatUpdate(
        setValue: String,
        expectedSettingValue: String?,
        expectedBroadcastExtra: Int,
    ) {
        tester.set("prf_24_hour_data", setValue)

        val settingsValue =
            Settings.System.getString(context.contentResolver, Settings.System.TIME_12_24)
        assertThat(settingsValue).isEqualTo(expectedSettingValue)

        val intents = Shadows.shadowOf(context.applicationContext as Application).broadcastIntents
        assertThat(intents).isNotEmpty()
        val intent = intents.last()
        assertThat(intent.action).isEqualTo(Intent.ACTION_TIME_CHANGED)
        // Unfortunately, Shadows.shadowOf(Application).broadcastIntents doesn't capture the
        // UserHandle
        // of sendBroadcastAsUser easily in Robolectric without deeper inspection.
        // We'll just verify the intent is there.
        assertThat(intent.getIntExtra(Intent.EXTRA_TIME_PREF_24_HOUR_FORMAT, -1))
            .isEqualTo(expectedBroadcastExtra)
    }

    private fun setMockTimeAndZone(timeIso: String, zoneId: String = "UTC") {
        val currentInstant = java.time.Instant.parse(timeIso)
        val unixEpochTime =
            UnixEpochTime(SystemClock.elapsedRealtime(), currentInstant.toEpochMilli())
        shadowTimeManager.setTimeState(TimeState(unixEpochTime, false))
        shadowTimeManager.setTimeZoneState(TimeZoneState(zoneId, false))
    }
}
