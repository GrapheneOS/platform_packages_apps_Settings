/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.settings.regionalpreferences;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.os.LocaleList;
import android.provider.Settings;

import androidx.core.text.util.LocalePreferences;
import androidx.test.core.app.ApplicationProvider;

import com.android.internal.app.LocalePicker;
import com.android.settings.testutils.ResourcesUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;

import java.util.Locale;

public class RegionalPreferencesDataUtilsTest {
    private Context mApplicationContext;
    private String mCacheProviderContent = "";
    private Locale mCacheLocale;
    private LocaleList mCacheLocaleList;

    @Before
    public void setUp() throws Exception {
        mApplicationContext = ApplicationProvider.getApplicationContext();
        mCacheProviderContent = Settings.System.getString(
                mApplicationContext.getContentResolver(), Settings.System.LOCALE_PREFERENCES);
        mCacheLocale = Locale.getDefault(Locale.Category.FORMAT);
        mCacheLocaleList = LocaleList.getDefault();
    }

    @After
    public void tearDown() throws Exception {
        RegionalPreferenceTestUtils.setSettingsProviderContent(
                mApplicationContext, mCacheProviderContent);
        Locale.setDefault(mCacheLocale);
        LocalePicker.updateLocales(mCacheLocaleList);
    }

    @Test
    public void getDefaultUnicodeExtensionData_hasProviderValue_resultIsCelsius() {
        RegionalPreferenceTestUtils.setSettingsProviderContent(
                mApplicationContext, "und-u-mu-celsius");

        String unit = RegionalPreferencesDataUtils.getDefaultUnicodeExtensionData(
                mApplicationContext, ExtensionTypes.TEMPERATURE_UNIT);

        assertEquals(LocalePreferences.TemperatureUnit.CELSIUS, unit);
    }

    @Test
    public void getDefaultUnicodeExtensionData_hasDefaultLocaleSubtag_resultIsCelsius() {
        RegionalPreferenceTestUtils.setSettingsProviderContent(
                mApplicationContext, "und");
        Locale.setDefault(Locale.forLanguageTag("en-US-u-mu-celsius"));

        String unit = RegionalPreferencesDataUtils.getDefaultUnicodeExtensionData(
                mApplicationContext, ExtensionTypes.TEMPERATURE_UNIT);

        assertEquals(LocalePreferences.TemperatureUnit.CELSIUS, unit);
    }

    @Test
    public void getDefaultUnicodeExtensionData_noSubtag_resultIsDefault() {
        RegionalPreferenceTestUtils.setSettingsProviderContent(
                mApplicationContext, "und");
        Locale.setDefault(Locale.forLanguageTag("en-US"));

        String unit = RegionalPreferencesDataUtils.getDefaultUnicodeExtensionData(
                mApplicationContext, ExtensionTypes.TEMPERATURE_UNIT);

        assertEquals(RegionalPreferencesDataUtils.DEFAULT_VALUE, unit);
    }

    @Test
    @Ignore("b/265733270")
    public void savePreference_saveCalendarIsDangi_success() {
        RegionalPreferencesDataUtils.savePreference(
                mApplicationContext,
                ExtensionTypes.CALENDAR,
                LocalePreferences.CalendarType.DANGI
        );
        String providerContent = Settings.System.getString(
                mApplicationContext.getContentResolver(), Settings.System.LOCALE_PREFERENCES);
        Locale locale = Locale.forLanguageTag(providerContent);


        String result1 = locale.getUnicodeLocaleType(ExtensionTypes.CALENDAR);

        assertEquals(LocalePreferences.CalendarType.DANGI, result1);

        String result2 = Locale.getDefault(Locale.Category.FORMAT)
                .getUnicodeLocaleType(ExtensionTypes.CALENDAR);

        assertEquals(LocalePreferences.CalendarType.DANGI, result2);

    }

    @Test
    public void temperatureUnitsConverter_inputFahrenheit_resultIsFahrenheitString() {
        String result = RegionalPreferencesDataUtils.temperatureUnitsConverter(mApplicationContext,
                LocalePreferences.TemperatureUnit.FAHRENHEIT);

        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "fahrenheit_temperature_unit"), result);
    }

    @Test
    public void temperatureUnitsConverter_inputDefault_resultIsDefaultString() {
        String result = RegionalPreferencesDataUtils.temperatureUnitsConverter(mApplicationContext,
                RegionalPreferencesDataUtils.DEFAULT_VALUE);

        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "default_string_of_regional_preference"), result);
    }

    @Test
    public void dayConverter_inputWed_resultIsWedString() {
        String result = RegionalPreferencesDataUtils.dayConverter(mApplicationContext,
                LocalePreferences.FirstDayOfWeek.WEDNESDAY);

        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "wednesday_first_day_of_week"), result);
    }

    @Test
    public void dayConverter_inputDefault_resultIsDefaultString() {
        String result = RegionalPreferencesDataUtils.dayConverter(mApplicationContext,
                RegionalPreferencesDataUtils.DEFAULT_VALUE);

        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "default_string_of_regional_preference"), result);
    }

    @Test
    public void calendarConverter_inputDefault_resultIsDefaultString() {
        String result = RegionalPreferencesDataUtils.dayConverter(mApplicationContext,
                RegionalPreferencesDataUtils.DEFAULT_VALUE);

        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "default_string_of_regional_preference"), result);
    }

    @Test
    public void hasNumberingSystems_nullLocale_returnsFalse() {
        boolean result =
                RegionalPreferencesDataUtils.hasNumberingSystems(null, mApplicationContext);
        assertEquals(false, result);
    }

    @Test
    public void getNumberingSystemLocales_returnsSet() {
        java.util.Set<Locale> locales =
                RegionalPreferencesDataUtils.getNumberingSystemLocales(mApplicationContext);
        org.junit.Assert.assertNotNull(locales);
    }

    @Test
    public void hasNumberingSystems_supportedLocaleWithNu_returnsTrue() {
        String[] supported = LocalePicker.getSupportedLocales(mApplicationContext);
        Locale target = null;
        for (String localeId : supported) {
            Locale l = Locale.forLanguageTag(localeId);
            if (l.getUnicodeLocaleType("nu") != null) {
                target = l;
                break;
            }
        }
        if (target != null) {
            Locale baseLocale = target.stripExtensions();
            boolean result =
                    RegionalPreferencesDataUtils.hasNumberingSystems(
                            baseLocale, mApplicationContext);
            assertEquals(true, result);
        }
    }

    @Test
    public void sameLanguageAndScript_sameLanguageAndScript_returnsTrue() {
        Locale locale1 = Locale.forLanguageTag("zh-Hant-TW");
        Locale locale2 = Locale.forLanguageTag("zh-Hant-HK");
        boolean result = RegionalPreferencesDataUtils.sameLanguageAndScript(locale1, locale2);
        assertEquals(true, result);
    }

    @Test
    public void sameLanguageAndScript_sameLanguageNoScript_returnsTrue() {
        Locale locale1 = Locale.forLanguageTag("en-US");
        Locale locale2 = Locale.forLanguageTag("en-GB");
        boolean result = RegionalPreferencesDataUtils.sameLanguageAndScript(locale1, locale2);
        assertEquals(true, result);
    }

    @Test
    public void sameLanguageAndScript_differentLanguage_returnsFalse() {
        Locale locale1 = Locale.forLanguageTag("en-US");
        Locale locale2 = Locale.forLanguageTag("fr-FR");
        boolean result = RegionalPreferencesDataUtils.sameLanguageAndScript(locale1, locale2);
        assertEquals(false, result);
    }

    @Test
    public void sameLanguageAndScript_differentScript_returnsFalse() {
        Locale locale1 = Locale.forLanguageTag("zh-Hans-CN");
        Locale locale2 = Locale.forLanguageTag("zh-Hant-TW");
        boolean result = RegionalPreferencesDataUtils.sameLanguageAndScript(locale1, locale2);
        assertEquals(false, result);
    }

    @Test
    public void appendLocaleExtension_appendsExtensions() {
        Locale originalDefault = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("en-US-u-mu-celsius-nu-arab"));
            Locale target = Locale.forLanguageTag("fr-FR");
            Locale result = RegionalPreferencesDataUtils.appendLocaleExtension(target);
            assertEquals("fr", result.getLanguage());
            assertEquals("FR", result.getCountry());
            assertEquals("celsius", result.getUnicodeLocaleType("mu"));
            assertEquals("arab", result.getUnicodeLocaleType("nu"));
        } finally {
            Locale.setDefault(originalDefault);
        }
    }

    @Test
    public void measurementSystemConverter_inputMetric_resultIsMetricString() {
        String result = RegionalPreferencesDataUtils.measurementSystemConverter(mApplicationContext,
                RegionalPreferencesDataUtils.MEASUREMENT_SYSTEM_METRIC);
        assertEquals(ResourcesUtils.getResourcesString(
                mApplicationContext, "metric_measurement_system"), result);
    }

    @Test
    public void hasNumberingSystems_nonNullLocaleWithoutNu_returnsFalse() {
        boolean result =
                RegionalPreferencesDataUtils.hasNumberingSystems(
                        Locale.US, mApplicationContext);
        assertEquals(false, result);
    }
}
