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

package com.android.settings.localepicker;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.spy;

import android.content.Context;
import android.content.SharedPreferences;

import com.android.settingslib.datastore.SharedPreferencesStorage;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Map;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
public class LocaleNotificationDataManagerTest {
    private Context mContext;
    private LocaleNotificationDataManager mDataManager;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mDataManager = new LocaleNotificationDataManager(mContext);
    }

    @After
    public void tearDown() {
        mDataManager.clearLocaleNotificationMap();
    }

    @Test
    public void testGetSharedPreferencesStorage() {
        SharedPreferencesStorage storage =
                LocaleNotificationDataManager.getSharedPreferencesStorage(mContext);
        assertThat(storage).isNotNull();
    }

    @Test
    public void testPutGetNotificationInfo() {
        String locale = "en-US";
        Set<Integer> uidSet = Set.of(101);
        NotificationInfo info = new NotificationInfo(uidSet, 1, 1, 100L, 1000);

        mDataManager.putNotificationInfo(locale, info);
        NotificationInfo expected = mDataManager.getNotificationInfo(locale);

        assertThat(info.equals(expected)).isTrue();
        assertThat(expected.getNotificationId()).isEqualTo(info.getNotificationId());
        assertThat(expected.getDismissCount()).isEqualTo(info.getDismissCount());
        assertThat(expected.getNotificationCount()).isEqualTo(info.getNotificationCount());
        assertThat(expected.getUidCollection()).isEqualTo(info.getUidCollection());
        assertThat(expected.getLastNotificationTimeMs()).isEqualTo(
                info.getLastNotificationTimeMs());
    }

    @Test
    public void testPutNotificationInfo_nullInfo_doesNothing() {
        String locale = "en-US";
        mDataManager.putNotificationInfo(locale, null);

        assertThat(mDataManager.getNotificationInfo(locale)).isNull();
    }

    @Test
    public void testGetNotificationInfo_nonExistentLocale_returnsNull() {
        assertThat(mDataManager.getNotificationInfo("non-existent")).isNull();
    }

    @Test
    public void testGetNotificationInfo_invalidJson_returnsNull() {
        String locale = "broken-locale";
        SharedPreferences prefs = mContext.getSharedPreferences(
                LocaleNotificationDataManager.LOCALE_NOTIFICATION, Context.MODE_PRIVATE);
        prefs.edit().putString(locale, "{invalid-json-content").apply();

        assertThat(mDataManager.getNotificationInfo(locale)).isNull();
    }

    @Test
    public void testRemoveNotificationInfo() {
        String locale = "en-US";
        Set<Integer> uidSet = Set.of(101);
        NotificationInfo info = new NotificationInfo(uidSet, 1, 1, 100L, 1000);

        mDataManager.putNotificationInfo(locale, info);
        assertThat(mDataManager.getNotificationInfo(locale)).isEqualTo(info);
        mDataManager.removeNotificationInfo(locale);
        assertThat(mDataManager.getNotificationInfo(locale)).isNull();
    }

    @Test
    public void testGetNotificationMap() {
        String enUS = "en-US";
        Set<Integer> uidSet1 = Set.of(101, 102);
        NotificationInfo info1 = new NotificationInfo(uidSet1, 1, 1, 1000L, 1234);
        String jaJP = "ja-JP";
        Set<Integer> uidSet2 = Set.of(103, 104);
        NotificationInfo info2 = new NotificationInfo(uidSet2, 1, 0, 2000L, 5678);
        mDataManager.putNotificationInfo(enUS, info1);
        mDataManager.putNotificationInfo(jaJP, info2);

        Map<String, NotificationInfo> map = mDataManager.getLocaleNotificationInfoMap();

        assertThat(map.size()).isEqualTo(2);
        assertThat(mDataManager.getNotificationInfo(enUS).equals(map.get(enUS))).isTrue();
        assertThat(mDataManager.getNotificationInfo(jaJP).equals(map.get(jaJP))).isTrue();
    }

    @Test
    public void testGetNotificationMap_withInvalidJsonEntry_skipsInvalidEntry() {
        String validLocale = "en-US";
        NotificationInfo validInfo = new NotificationInfo(Set.of(101), 1, 1, 1000L, 1234);
        mDataManager.putNotificationInfo(validLocale, validInfo);

        SharedPreferences prefs = mContext.getSharedPreferences(
                LocaleNotificationDataManager.LOCALE_NOTIFICATION, Context.MODE_PRIVATE);
        prefs.edit().putString("broken-locale", "{invalid-json-content").apply();

        Map<String, NotificationInfo> map = mDataManager.getLocaleNotificationInfoMap();

        assertThat(map.size()).isEqualTo(1);
        assertThat(map.get(validLocale)).isEqualTo(validInfo);
        assertThat(map.containsKey("broken-locale")).isFalse();
    }

    @Test
    public void testClearLocaleNotificationMap() {
        String locale = "en-US";
        NotificationInfo info = new NotificationInfo(Set.of(101), 1, 1, 100L, 1000);
        mDataManager.putNotificationInfo(locale, info);
        assertThat(mDataManager.getNotificationInfo(locale)).isNotNull();

        mDataManager.clearLocaleNotificationMap();

        assertThat(mDataManager.getNotificationInfo(locale)).isNull();
        assertThat(mDataManager.getLocaleNotificationInfoMap()).isEmpty();
    }
}
