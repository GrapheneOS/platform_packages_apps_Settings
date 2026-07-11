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

package com.android.settings.localepicker;

import static com.google.common.truth.Truth.assertThat;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Set;

@RunWith(RobolectricTestRunner.class)
public class NotificationInfoTest {

    @Test
    public void testConstructorAndGetters() {
        Set<Integer> uidSet = Set.of(101, 102);
        NotificationInfo info = new NotificationInfo(uidSet, 2, 1, 123456789L, 1000);

        assertThat(info.getUidCollection()).isEqualTo(uidSet);
        assertThat(info.getNotificationCount()).isEqualTo(2);
        assertThat(info.getDismissCount()).isEqualTo(1);
        assertThat(info.getLastNotificationTimeMs()).isEqualTo(123456789L);
        assertThat(info.getNotificationId()).isEqualTo(1000);
    }

    @Test
    public void testSetUidCollection() {
        NotificationInfo info = new NotificationInfo(Set.of(), 0, 0, 0L, 0);
        Set<Integer> uidSet = Set.of(201, 202);

        info.setUidCollection(uidSet);
        assertThat(info.getUidCollection()).isEqualTo(uidSet);

        info.setUidCollection(null);
        assertThat(info.getUidCollection()).isNull();
    }

    @Test
    public void testSetNotificationCount() {
        NotificationInfo info = new NotificationInfo(Set.of(), 0, 0, 0L, 0);

        info.setNotificationCount(5);
        assertThat(info.getNotificationCount()).isEqualTo(5);
    }

    @Test
    public void testSetDismissCount() {
        NotificationInfo info = new NotificationInfo(Set.of(), 0, 0, 0L, 0);

        info.setDismissCount(3);
        assertThat(info.getDismissCount()).isEqualTo(3);
    }

    @Test
    public void testSetLastNotificationTimeMs() {
        NotificationInfo info = new NotificationInfo(Set.of(), 0, 0, 0L, 0);

        info.setLastNotificationTimeMs(99999L);
        assertThat(info.getLastNotificationTimeMs()).isEqualTo(99999L);
    }

    @Test
    public void testSetNotificationId() {
        NotificationInfo info = new NotificationInfo(Set.of(), 0, 0, 0L, 0);

        info.setNotificationId(500);
        assertThat(info.getNotificationId()).isEqualTo(500);
    }

    @Test
    public void testEqualsAndHashCode() {
        Set<Integer> uidSet = Set.of(101);
        NotificationInfo info1 = new NotificationInfo(uidSet, 1, 1, 100L, 1000);
        NotificationInfo info2 = new NotificationInfo(uidSet, 1, 1, 100L, 1000);
        NotificationInfo infoDifferentCount = new NotificationInfo(uidSet, 2, 1, 100L, 1000);
        NotificationInfo infoDifferentDismiss = new NotificationInfo(uidSet, 1, 2, 100L, 1000);
        NotificationInfo infoDifferentTime = new NotificationInfo(uidSet, 1, 1, 200L, 1000);
        NotificationInfo infoDifferentId = new NotificationInfo(uidSet, 1, 1, 100L, 2000);
        NotificationInfo infoDifferentUid = new NotificationInfo(Set.of(999), 1, 1, 100L, 1000);

        assertThat(info1.equals(info1)).isTrue();
        assertThat(info1.equals(info2)).isTrue();
        assertThat(info1.hashCode()).isEqualTo(info2.hashCode());

        assertThat(info1.equals(null)).isFalse();
        Object incompatibleObj = "not_a_notification_info";
        assertThat(info1.equals(incompatibleObj)).isFalse();
        assertThat(info1.equals(infoDifferentCount)).isFalse();
        assertThat(info1.equals(infoDifferentDismiss)).isFalse();
        assertThat(info1.equals(infoDifferentTime)).isFalse();
        assertThat(info1.equals(infoDifferentId)).isFalse();
        assertThat(info1.equals(infoDifferentUid)).isFalse();
    }

    @Test
    public void testToJsonObjectAndFromJsonString_validData() throws Exception {
        Set<Integer> uidSet = Set.of(101, 102);
        NotificationInfo info = new NotificationInfo(uidSet, 2, 1, 123456789L, 1000);

        JSONObject jsonObject = info.toJsonObject();
        NotificationInfo deserialized = NotificationInfo.fromJsonString(jsonObject.toString());

        assertThat(deserialized).isEqualTo(info);
    }

    @Test
    public void testToJsonObjectAndFromJsonString_nullUidCollection() throws Exception {
        NotificationInfo info = new NotificationInfo(null, 1, 0, 100L, 100);

        JSONObject jsonObject = info.toJsonObject();
        NotificationInfo deserialized = NotificationInfo.fromJsonString(jsonObject.toString());

        assertThat(deserialized.getUidCollection()).isEmpty();
        assertThat(deserialized.getNotificationCount()).isEqualTo(1);
        assertThat(deserialized.getDismissCount()).isEqualTo(0);
        assertThat(deserialized.getLastNotificationTimeMs()).isEqualTo(100L);
        assertThat(deserialized.getNotificationId()).isEqualTo(100);
    }

    @Test
    public void testFromJsonString_emptyJson() throws Exception {
        NotificationInfo deserialized = NotificationInfo.fromJsonString("{}");

        assertThat(deserialized.getUidCollection()).isEmpty();
        assertThat(deserialized.getNotificationCount()).isEqualTo(0);
        assertThat(deserialized.getDismissCount()).isEqualTo(0);
        assertThat(deserialized.getLastNotificationTimeMs()).isEqualTo(0L);
        assertThat(deserialized.getNotificationId()).isEqualTo(0);
    }
}
