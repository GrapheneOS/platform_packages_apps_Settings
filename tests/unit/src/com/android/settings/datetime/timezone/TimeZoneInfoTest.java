/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.settings.datetime.timezone;

import static com.google.common.truth.Truth.assertThat;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import android.icu.util.TimeZone;

import com.android.settings.datetime.timezone.TimeZoneInfo.Formatter;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Date;
import java.util.Locale;

@RunWith(AndroidJUnit4.class)
public class TimeZoneInfoTest {

    @Test
    public void testFormat() {
        Date now = new Date(0L); // 00:00 1/1/1970
        Formatter formatter = new Formatter(Locale.US, now);

        TimeZoneInfo timeZoneInfo = formatter.format("America/Los_Angeles");
        assertThat(timeZoneInfo.getId()).isEqualTo("America/Los_Angeles");
        assertThat(timeZoneInfo.getExemplarLocation()).isEqualTo("Los Angeles");
        assertThat(timeZoneInfo.getGmtOffset().toString()).isEqualTo("GMT-08:00");
        assertThat(timeZoneInfo.getGenericName()).isEqualTo("Pacific Time");
        assertThat(timeZoneInfo.getStandardName()).isEqualTo("Pacific Standard Time");
        assertThat(timeZoneInfo.getDaylightName()).isEqualTo("Pacific Daylight Time");
        assertThat(timeZoneInfo.isInDaylightTime()).isFalse();
        assertThat(timeZoneInfo.getName()).isEqualTo("Los Angeles");
    }

    @Test
    public void testFormat_isInDaylightTime() {
        Date date = new Date(1530489600000L); // America/Los_Angeles is in DST on 2018-07-01
        Formatter formatter = new Formatter(Locale.US, date);

        TimeZoneInfo timeZoneInfo = formatter.format("America/Los_Angeles");
        assertThat(timeZoneInfo.isInDaylightTime()).isTrue();
    }

    @Test
    public void getName_fallbackOrder() {
        TimeZone androidTimeZone = TimeZone.getFrozenTimeZone("America/Los_Angeles");

        // 1. Has exemplar location
        TimeZoneInfo tzInfo1 = new TimeZoneInfo.Builder(androidTimeZone)
                .setExemplarLocation("Los Angeles")
                .setGenericName("Pacific Time")
                .setDaylightName("Pacific Daylight Time")
                .setStandardName("Pacific Standard Time")
                .setGmtOffset("GMT-08:00")
                .build();
        assertThat(tzInfo1.getName()).isEqualTo("Los Angeles");

        // 2. No exemplar, has generic name
        TimeZoneInfo tzInfo2 = new TimeZoneInfo.Builder(androidTimeZone)
                .setGenericName("Pacific Time")
                .setDaylightName("Pacific Daylight Time")
                .setStandardName("Pacific Standard Time")
                .setGmtOffset("GMT-08:00")
                .build();
        assertThat(tzInfo2.getName()).isEqualTo("Pacific Time");

        // 3. No exemplar, no generic name, isInDaylightTime is true, has daylight name
        TimeZoneInfo tzInfo3 = new TimeZoneInfo.Builder(androidTimeZone)
                .setDaylightName("Pacific Daylight Time")
                .setStandardName("Pacific Standard Time")
                .setGmtOffset("GMT-08:00")
                .setIsInDaylightTime(true)
                .build();
        assertThat(tzInfo3.getName()).isEqualTo("Pacific Daylight Time");

        // 4. No exemplar, no generic name, isInDaylightTime is false, returns standard name
        TimeZoneInfo tzInfo4 = new TimeZoneInfo.Builder(androidTimeZone)
                .setDaylightName("Pacific Daylight Time")
                .setStandardName("Pacific Standard Time")
                .setGmtOffset("GMT-08:00")
                .setIsInDaylightTime(false)
                .build();
        assertThat(tzInfo4.getName()).isEqualTo("Pacific Standard Time");
    }

    @Test
    public void getGmtOffset_zoneLordHowe_correctGmtOffset() {
        Date date = new Date(1514764800000L); // 00:00 1/1/2018 GMT
        Formatter formatter = new Formatter(Locale.US, date);

        TimeZoneInfo timeZoneInfo = formatter.format("Australia/Lord_Howe");
        assertThat(timeZoneInfo.getGmtOffset().toString()).isEqualTo("GMT+11:00");
    }
}
