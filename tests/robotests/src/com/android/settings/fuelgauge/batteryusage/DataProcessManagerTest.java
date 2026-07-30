/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.fuelgauge.batteryusage;

import static androidx.lifecycle.Lifecycle.Event.ON_RESUME;
import static androidx.lifecycle.Lifecycle.Event.ON_STOP;

import static com.android.settings.fuelgauge.batteryusage.BatteryHistEntry.KEY_TIMESTAMP;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.robolectric.Shadows.shadowOf;

import android.app.usage.IUsageStatsManager;
import android.app.usage.UsageEvents;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.BatteryManager;
import android.os.BatteryStatsManager;
import android.os.BatteryUsageStats;
import android.os.BatteryUsageStatsQuery;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.UserManager;
import android.text.format.DateUtils;

import androidx.lifecycle.LifecycleOwner;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.fuelgauge.batteryusage.db.AppUsageEventEntity;
import com.android.settingslib.core.lifecycle.Lifecycle;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.util.concurrent.PausedExecutorService;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPausedAsyncTask;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@RunWith(RobolectricTestRunner.class)
public final class DataProcessManagerTest {
    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    private static final String FAKE_ENTRY_KEY = "fake_entry_key";

    private Context mContext;
    private DataProcessManager mDataProcessManager;
    private PausedExecutorService mExecutorService;
    private LifecycleOwner mLifecycleOwner;
    private Lifecycle mLifecycle;

    @Mock
    private UserIdsSeries mUserIdsSeries;
    @Mock
    private IUsageStatsManager mUsageStatsManager;
    @Mock
    private UserManager mUserManager;
    @Mock
    private BatteryStatsManager mBatteryStatsManager;
    @Mock
    private BatteryUsageStats mBatteryUsageStats;
    @Mock
    private Intent mIntent;
    @Captor
    private ArgumentCaptor<BatteryUsageStatsQuery> mBatteryUsageStatsQueryCaptor;

    @Before
    public void setUp() {
        mExecutorService = new PausedExecutorService();
        ShadowPausedAsyncTask.overrideExecutor(mExecutorService);
        mContext = spy(ApplicationProvider.getApplicationContext());
        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = spy(new Lifecycle(mLifecycleOwner));
        DataProcessor.sTestSystemAppsPackageNames = Set.of();
        DataProcessor.sUsageStatsManager = mUsageStatsManager;
        doReturn(mContext).when(mContext).getApplicationContext();
        doReturn(mUserManager).when(mContext).getSystemService(UserManager.class);
        doReturn(mBatteryStatsManager)
                .when(mContext)
                .getSystemService(Context.BATTERY_STATS_SERVICE);
        doReturn(mBatteryUsageStats)
                .when(mBatteryStatsManager)
                .getBatteryUsageStats(mBatteryUsageStatsQueryCaptor.capture());
        doReturn(mIntent).when(mContext).registerReceiver(any(), any());
        doReturn(100).when(mIntent).getIntExtra(eq(BatteryManager.EXTRA_SCALE), anyInt());
        doReturn(66).when(mIntent).getIntExtra(eq(BatteryManager.EXTRA_LEVEL), anyInt());
        doReturn(true).when(mUserIdsSeries).canLoadFromUsageSlotDatabase();

        mDataProcessManager =
                new DataProcessManager(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* rawStartTimestamp= */ 0L,
                        /* lastFullChargeTimestamp= */ 0L,
                        /* callbackFunction= */ null,
                        /* hourlyBatteryLevelsPerDay= */ new ArrayList<>(),
                        /* batteryHistoryMap= */ new HashMap<>());
    }

    @After
    public void cleanUp() {
        ShadowDatabaseUtils.cleanBatteryEvents();
        DatabaseUtils.sFakeSupplier = null;
        DataProcessManager.sFakeBatteryHistoryMap = null;
    }

    @Test
    public void constructor_noLevelData() {
        final DataProcessManager dataProcessManager =
                new DataProcessManager(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* callbackFunction= */ null);
        assertThat(dataProcessManager.getShowScreenOnTime()).isFalse();
    }

    @Test
    public void start_loadEmptyDatabaseAppUsageData() {
        final MatrixCursor cursor =
                new MatrixCursor(
                        new String[]{
                                AppUsageEventEntity.KEY_UID,
                                AppUsageEventEntity.KEY_PACKAGE_NAME,
                                AppUsageEventEntity.KEY_TIMESTAMP
                        });
        DatabaseUtils.sFakeSupplier = () -> cursor;
        doReturn(true).when(mUserManager).isUserUnlocked(anyInt());

        mDataProcessManager.start();
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        assertThat(mDataProcessManager.getIsCurrentAppUsageLoaded()).isTrue();
        assertThat(mDataProcessManager.getIsDatabaseAppUsageLoaded()).isTrue();
        assertThat(mDataProcessManager.getIsCurrentBatteryHistoryLoaded()).isTrue();
        assertThat(mDataProcessManager.getShowScreenOnTime()).isTrue();
        assertThat(mDataProcessManager.getAppUsageEventList()).isEmpty();
        assertThat(mDataProcessManager.getAppUsagePeriodMap()).isNull();
    }

    @Test
    public void start_loadExpectedAppUsageData() throws RemoteException {
        final String packageName = "package";
        final List<BatteryLevelData.PeriodBatteryLevelData> hourlyBatteryLevelsPerDay =
                prepareUsageDataForSeveralDays(packageName);

        final DataProcessManager dataProcessManager =
                new DataProcessManager(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* rawStartTimestamp= */ 2L,
                        /* lastFullChargeTimestamp= */ 1L,
                        /* callbackFunction= */ null,
                        hourlyBatteryLevelsPerDay,
                        /* batteryHistoryMap= */ new HashMap<>());
        dataProcessManager.start();
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        assertResultForSeveralDays(dataProcessManager, packageName);
    }

    @Test
    public void start_withLifecycleAlive_loadExpectedAppUsageData() throws RemoteException {
        final String packageName = "package";
        final List<BatteryLevelData.PeriodBatteryLevelData> hourlyBatteryLevelsPerDay =
                prepareUsageDataForSeveralDays(packageName);

        mLifecycle.handleLifecycleEvent(ON_RESUME);
        final DataProcessManager dataProcessManager =
                new DataProcessManager(
                        mContext,
                        mLifecycle,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* rawStartTimestamp= */ 2L,
                        /* lastFullChargeTimestamp= */ 1L,
                        /* callbackFunction= */ null,
                        hourlyBatteryLevelsPerDay,
                        /* batteryHistoryMap= */ new HashMap<>());
        dataProcessManager.start();
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        assertResultForSeveralDays(dataProcessManager, packageName);
    }

    @Test
    public void start_withLifecycleEnd_loadExpectedAppUsageData() throws RemoteException {
        final String packageName = "package";
        final List<BatteryLevelData.PeriodBatteryLevelData> hourlyBatteryLevelsPerDay =
                prepareUsageDataForSeveralDays(packageName);

        mLifecycle.handleLifecycleEvent(ON_RESUME);
        final DataProcessManager dataProcessManager =
                new DataProcessManager(
                        mContext,
                        mLifecycle,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* rawStartTimestamp= */ 2L,
                        /* lastFullChargeTimestamp= */ 1L,
                        /* callbackFunction= */ null,
                        hourlyBatteryLevelsPerDay,
                        /* batteryHistoryMap= */ new HashMap<>());
        dataProcessManager.start();
        mLifecycle.handleLifecycleEvent(ON_STOP);
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        assertThat(dataProcessManager.getIsCurrentAppUsageLoaded()).isFalse();
        assertThat(dataProcessManager.getIsDatabaseAppUsageLoaded()).isFalse();
        assertThat(dataProcessManager.getIsCurrentBatteryHistoryLoaded()).isFalse();
    }

    @Test
    public void start_currentUserLocked_emptyAppUsageList() throws RemoteException {
        final UsageEvents.Event event =
                getUsageEvent(UsageEvents.Event.ACTIVITY_RESUMED, /* timestamp= */ 1, "package");
        final List<UsageEvents.Event> events = new ArrayList<>();
        events.add(event);
        doReturn(getUsageEvents(events))
                .when(mUsageStatsManager)
                .queryEventsWithFilter(any(), anyString());
        doReturn(true).when(mUserIdsSeries).isCurrentUserLocked();
        final MatrixCursor cursor =
                new MatrixCursor(
                        new String[]{
                                AppUsageEventEntity.KEY_UID,
                                AppUsageEventEntity.KEY_PACKAGE_NAME,
                                AppUsageEventEntity.KEY_TIMESTAMP
                        });
        // Adds fake data into the cursor.
        cursor.addRow(new Object[]{101L, "app name1", 1001L});
        DatabaseUtils.sFakeSupplier = () -> cursor;

        mDataProcessManager.start();
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        assertThat(mDataProcessManager.getAppUsageEventList()).isEmpty();
        assertThat(mDataProcessManager.getAppUsagePeriodMap()).isNull();
        assertThat(mDataProcessManager.getShowScreenOnTime()).isFalse();
        // Verify that the loading flags are set to true for early return.
        assertThat(mDataProcessManager.getIsCurrentAppUsageLoaded()).isTrue();
        assertThat(mDataProcessManager.getIsDatabaseAppUsageLoaded()).isTrue();
    }

    @Test
    public void start_loadCurrentAppUsageFails_setsFlagAndReturns() throws RemoteException {
        // Arrange: Mock setup to simulate null UsageEvents for the current user,
        // which should trigger an early return in loadCurrentAppUsageList.
        doReturn(null)
                .when(mUsageStatsManager)
                .queryEventsWithFilter(any(), anyString());
        doReturn(false).when(mUserIdsSeries).isCurrentUserLocked();
        doReturn(true).when(mUserManager).isUserUnlocked(anyInt());
        final int currentUserId = 123;
        doReturn(currentUserId).when(mUserIdsSeries).getCurrentUserId();
        doReturn(List.of(currentUserId)).when(mUserIdsSeries).getVisibleUserIds();

        // Act: Start the data processing.
        mDataProcessManager.start();
        mExecutorService.runAll();
        ShadowLooper.idleMainLooper();

        // Assert: Verify that the loading flag is set to true despite the early return,
        // ensuring the final callback is not blocked.
        assertThat(mDataProcessManager.getIsCurrentAppUsageLoaded()).isTrue();
        // Also assert that no app usage events were added from the current load.
        assertThat(mDataProcessManager.getAppUsageEventList()).isEmpty();
    }

    @Test
    public void getBatteryLevelData_emptyHistoryMap_returnNull() {
        assertThat(
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* asyncResponseDelegate= */ null))
                .isNull();
        assertThat(
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ true,
                        /* asyncResponseDelegate= */ null))
                .isNull();
    }

    @Test
    public void getBatteryLevelData_allDataInOneHour_returnExpectedResult() {
        // The timestamps and the current time are within half hour before an even hour.
        final long[] timestamps = {
                DateUtils.HOUR_IN_MILLIS * 2 - 300L,
                DateUtils.HOUR_IN_MILLIS * 2 - 200L,
                DateUtils.HOUR_IN_MILLIS * 2 - 100L
        };
        final int[] levels = {100, 99, 98};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = timestamps[timestamps.length - 1];

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(DateUtils.HOUR_IN_MILLIS * 2 - 300L, DateUtils.HOUR_IN_MILLIS * 2 - 100L);
        final List<Integer> expectedDailyLevels = List.of(100, 66);
        final List<List<Long>> expectedHourlyTimestamps = List.of(expectedDailyTimestamps);
        final List<List<Integer>> expectedHourlyLevels = List.of(expectedDailyLevels);
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    public void getBatteryLevelData_fromUIRequest_returnExpectedResult() {
        // Timezone GMT+8: 2022-01-01 00:00:00, 2022-01-01 01:00:00
        final long[] timestamps = {1640966400000L, 1640970000000L};
        final int[] levels = {100, 99};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = timestamps[timestamps.length - 1];

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640966400000L, // 2022-01-01 00:00:00
                        1640970000000L); // 2022-01-01 01:00:00
        final List<Integer> expectedDailyLevels = List.of(100, 66); // current battery level
        final List<List<Long>> expectedHourlyTimestamps = List.of(expectedDailyTimestamps);
        final List<List<Integer>> expectedHourlyLevels = List.of(expectedDailyLevels);
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromUIRequestCannotLoadSlotDB_returnExpectedResult() {
        doReturn(false).when(mUserIdsSeries).canLoadFromUsageSlotDatabase();
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);
        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01, 03:00:01]
        final long[] timestamps = {1640970001000L, 1640973601000L, 1640977201000L};
        final int[] levels = {100, 80, 60};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640977210000L; // 2022-01-01 03:00:10

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ false,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640970001000L,     // 2022-01-01 01:00:01
                        1640977210000L);    // 2022-01-01 03:00:10
        final List<Integer> expectedDailyLevels = List.of(100, 66); // current battery level
        final List<List<Long>> expectedHourlyTimestamps = List.of(List.of(
                1640970001000L,     // 2022-01-01 01:00:01
                1640973600000L,     // 2022-01-01 02:00:00
                1640977210000L));   // 2022-01-01 03:00:10
        final List<List<Integer>> expectedHourlyLevels = List.of(List.of(100, 80, 66));
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromPeriodJobAtEvenHour_returnExpectedResult() {
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);

        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01, 03:00:01, 04:00:01]
        final long[] timestamps = {1640970001000L, 1640973601000L, 1640977201000L, 1640980801000L};
        final int[] levels = {100, 80, 60, 40};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640980810000L; // 2022-01-01 04:00:10

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ true,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640973600000L, // 2022-01-01 02:00:00
                        1640980800000L); // 2022-01-01 04:00:00
        final List<Integer> expectedDailyLevels = List.of(80, 40);
        final List<List<Long>> expectedHourlyTimestamps = List.of(expectedDailyTimestamps);
        final List<List<Integer>> expectedHourlyLevels = List.of(expectedDailyLevels);
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromPeriodJobAtEvenHourMissingStateData_returnExpectedResult() {
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);

        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01]
        // BatteryStates since 02:00:01 were lost
        final long[] timestamps = {1640970001000L, 1640973601000L};
        final int[] levels = {100, 80};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640988001000L; // 2022-01-01 06:00:10

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ true,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640973600000L,     // 2022-01-01 02:00:00
                        1640988000000L);    // 2022-01-01 06:00:00
        final List<Integer> expectedDailyLevels = List.of(80, -1); // current battery level
        final List<List<Long>> expectedHourlyTimestamps = List.of(List.of(
                1640973600000L,     // 2022-01-01 02:00:00
                1640980800000L,     // 2022-01-01 04:00:00
                1640988000000L));   // 2022-01-01 06:00:00
        final List<List<Integer>> expectedHourlyLevels = List.of(List.of(80, -1, -1));
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromPeriodJobAtEvenHourMissingSlotData_returnExpectedResult() {
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);

        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01,... 06:00:01]
        final long[] timestamps = {1640970001000L, 1640973601000L, 1640977201000L,
                1640980801000L, 1640984401000L, 1640988001000L};
        final int[] levels = {100, 80, 75, 70, 60, 50};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640988001000L; // 2022-01-01 06:00:10

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ true,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640973600000L,     // 2022-01-01 02:00:00
                        1640988000000L);    // 2022-01-01 06:00:00
        final List<Integer> expectedDailyLevels = List.of(80, 50); // current battery level
        final List<List<Long>> expectedHourlyTimestamps = List.of(List.of(
                1640973600000L,     // 2022-01-01 02:00:00
                1640980800000L,     // 2022-01-01 04:00:00
                1640988000000L));   // 2022-01-01 06:00:00
        final List<List<Integer>> expectedHourlyLevels = List.of(List.of(80, 70, 50));
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromPeriodJobAtOddHourWithoutMissingSlotData_returnNull() {
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);

        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01, 03:00:01]
        final long[] timestamps = {1640970001000L, 1640973601000L, 1640977201000L};
        final int[] levels = {100, 80, 60};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640977210000L; // 2022-01-01 03:00:10

        assertThat(DataProcessManager.getBatteryLevelData(
                mContext,
                null,
                mUserIdsSeries,
                /* isFromPeriodJob= */ true,
                /* asyncResponseDelegate= */ null)).isNull();
    }

    @Test
    @Config(shadows = DataProcessManagerTest.ShadowDatabaseUtils.class)
    public void getBatteryLevelData_fromPeriodJobAtOddHourMissingSlotData_returnExpectedResult() {
        // 2022-01-01 Timezone GMT+8
        ShadowDatabaseUtils.addBatteryEvent(
                1640970001000L/* 01:00:01 */, BatteryEventType.FULL_CHARGED, 100);
        ShadowDatabaseUtils.addBatteryEvent(
                1640973600000L/* 02:00:00 */, BatteryEventType.EVEN_HOUR, 80);

        // Timezone GMT+8: 2022-01-01 [01:00:01, 02:00:01, 03:00:01, 05:00:01]
        // BatteryState at 04:00:01 was lost.
        final long[] timestamps =
                {1640970001000L, 1640973601000L, 1640977201000L, 1640984401000L};
        final int[] levels = {100, 80, 60, 20};
        DataProcessManager.sFakeBatteryHistoryMap = createHistoryMap(timestamps, levels);
        TimestampUtils.sTestCurrentTimeMillis = 1640984410000L; // 2022-01-01 05:00:10

        final BatteryLevelData resultData =
                DataProcessManager.getBatteryLevelData(
                        mContext,
                        null,
                        mUserIdsSeries,
                        /* isFromPeriodJob= */ true,
                        /* asyncResponseDelegate= */ null);

        final List<Long> expectedDailyTimestamps =
                List.of(
                        1640973600000L,     // 2022-01-01 02:00:00
                        1640980800000L);    // 2022-01-01 04:00:00
        final List<Integer> expectedDailyLevels = List.of(80, -1);
        final List<List<Long>> expectedHourlyTimestamps = List.of(expectedDailyTimestamps);
        final List<List<Integer>> expectedHourlyLevels = List.of(expectedDailyLevels);
        verifyExpectedBatteryLevelData(
                resultData,
                expectedDailyTimestamps,
                expectedDailyLevels,
                expectedHourlyTimestamps,
                expectedHourlyLevels);
    }

    private UsageEvents getUsageEvents(final List<UsageEvents.Event> events) {
        UsageEvents usageEvents = new UsageEvents(events, new String[]{"package"});
        Parcel parcel = Parcel.obtain();
        parcel.setDataPosition(0);
        usageEvents.writeToParcel(parcel, 0);
        parcel.setDataPosition(0);
        return UsageEvents.CREATOR.createFromParcel(parcel);
    }

    private UsageEvents.Event getUsageEvent(
            final int eventType, final long timestamp, final String packageName) {
        final UsageEvents.Event event = new UsageEvents.Event();
        event.mEventType = eventType;
        event.mPackage = packageName;
        event.mTimeStamp = timestamp;
        return event;
    }

    private static Map<Long, Map<String, BatteryHistEntry>> createHistoryMap(
            final long[] timestamps, final int[] levels) {
        final Map<Long, Map<String, BatteryHistEntry>> batteryHistoryMap = new HashMap<>();
        for (int index = 0; index < timestamps.length; index++) {
            final Map<String, BatteryHistEntry> entryMap = new HashMap<>();
            final ContentValues values = getContentValuesWithBatteryLevel(levels[index]);
            values.put(KEY_TIMESTAMP, timestamps[index]);
            final BatteryHistEntry entry = new BatteryHistEntry(values);
            entryMap.put(FAKE_ENTRY_KEY, entry);
            batteryHistoryMap.put(timestamps[index], entryMap);
        }
        return batteryHistoryMap;
    }

    private static ContentValues getContentValuesWithBatteryLevel(final int level) {
        final ContentValues values = new ContentValues();
        final DeviceBatteryState deviceBatteryState =
                DeviceBatteryState.newBuilder().setBatteryLevel(level).build();
        final BatteryInformation batteryInformation =
                BatteryInformation.newBuilder().setDeviceBatteryState(deviceBatteryState).build();
        values.put(
                BatteryHistEntry.KEY_BATTERY_INFORMATION,
                ConvertUtils.convertBatteryInformationToString(batteryInformation));
        return values;
    }

    private List<BatteryLevelData.PeriodBatteryLevelData> prepareUsageDataForSeveralDays(
            final String packageName) throws RemoteException {
        final PackageInfo packageInfo = new PackageInfo();
        packageInfo.packageName = packageName;
        shadowOf(mContext.getPackageManager()).installPackage(packageInfo);

        final List<BatteryLevelData.PeriodBatteryLevelData> hourlyBatteryLevelsPerDay =
                new ArrayList<>();
        // Adds the day 1 data.
        final List<Long> timestamps1 = List.of(2L, 3L, 4L);
        final Map<Long, Integer> batteryLevelMap1 =
                Map.of(timestamps1.get(0), 100, timestamps1.get(1), 100, timestamps1.get(2), 100);
        hourlyBatteryLevelsPerDay.add(
                new BatteryLevelData.PeriodBatteryLevelData(
                        batteryLevelMap1, timestamps1, /* isStartTimestamp= */ false));
        // Adds the day 2 data.
        hourlyBatteryLevelsPerDay.add(null);
        // Adds the day 3 data.
        final List<Long> timestamps2 = List.of(5L, 6L);
        final Map<Long, Integer> batteryLevelMap2 =
                Map.of(timestamps2.get(0), 100, timestamps2.get(1), 100);
        hourlyBatteryLevelsPerDay.add(
                new BatteryLevelData.PeriodBatteryLevelData(
                        batteryLevelMap2, timestamps2, /* isStartTimestamp= */ false));
        // Fake current usage data.
        final UsageEvents.Event event1 =
                getUsageEvent(UsageEvents.Event.ACTIVITY_RESUMED, /* timestamp= */ 1, packageName);
        final UsageEvents.Event event2 =
                getUsageEvent(UsageEvents.Event.ACTIVITY_STOPPED, /* timestamp= */ 2, packageName);
        final List<UsageEvents.Event> events = new ArrayList<>();
        events.add(event1);
        events.add(event2);
        doReturn(getUsageEvents(events))
                .when(mUsageStatsManager)
                .queryEventsWithFilter(any(), anyString());
        doReturn(true).when(mUserManager).isUserUnlocked(anyInt());
        // Assign current user id.
        doReturn(1).when(mContext).getUserId();
        // No work profile.
        doReturn(new ArrayList<>()).when(mUserManager).getUserProfiles();
        doReturn(new ArrayList<>(List.of(1))).when(mUserIdsSeries).getVisibleUserIds();

        // Fake database usage data.
        final MatrixCursor cursor =
                new MatrixCursor(
                        new String[]{
                                AppUsageEventEntity.KEY_APP_USAGE_EVENT_TYPE,
                                AppUsageEventEntity.KEY_TIMESTAMP,
                                AppUsageEventEntity.KEY_USER_ID,
                                AppUsageEventEntity.KEY_INSTANCE_ID,
                                AppUsageEventEntity.KEY_PACKAGE_NAME
                        });
        // Adds fake data into the cursor.
        cursor.addRow(
                new Object[]{
                        AppUsageEventType.ACTIVITY_RESUMED.getNumber(),
                        /* timestamp= */ 3,
                        /* userId= */ 1,
                        /* instanceId= */ 2,
                        packageName
                });
        cursor.addRow(
                new Object[]{
                        AppUsageEventType.ACTIVITY_STOPPED.getNumber(),
                        /* timestamp= */ 4,
                        /* userId= */ 1,
                        /* instanceId= */ 2,
                        packageName
                });
        cursor.addRow(
                new Object[]{
                        AppUsageEventType.ACTIVITY_RESUMED.getNumber(),
                        /* timestamp= */ 5,
                        /* userId= */ 1,
                        /* instanceId= */ 2,
                        packageName
                });
        cursor.addRow(
                new Object[]{
                        AppUsageEventType.ACTIVITY_STOPPED.getNumber(),
                        /* timestamp= */ 6,
                        /* userId= */ 1,
                        /* instanceId= */ 2,
                        packageName
                });
        DatabaseUtils.sFakeSupplier =
                new Supplier<>() {
                    private int mTimes = 0;

                    @Override
                    public Cursor get() {
                        mTimes++;
                        return mTimes <= 2 ? null : cursor;
                    }
                };
        return hourlyBatteryLevelsPerDay;
    }

    private void assertResultForSeveralDays(final DataProcessManager dataProcessManager,
            final String packageName) {
        assertThat(dataProcessManager.getIsCurrentAppUsageLoaded()).isTrue();
        assertThat(dataProcessManager.getIsDatabaseAppUsageLoaded()).isTrue();
        assertThat(dataProcessManager.getIsCurrentBatteryHistoryLoaded()).isTrue();
        assertThat(dataProcessManager.getShowScreenOnTime()).isTrue();
        final List<AppUsageEvent> appUsageEventList = dataProcessManager.getAppUsageEventList();
        Collections.sort(appUsageEventList, DataProcessor.APP_USAGE_EVENT_TIMESTAMP_COMPARATOR);
        assertThat(appUsageEventList.size()).isEqualTo(6);
        assertAppUsageEvent(
                appUsageEventList.get(0), AppUsageEventType.ACTIVITY_RESUMED, /* timestamp= */ 1);
        assertAppUsageEvent(
                appUsageEventList.get(1), AppUsageEventType.ACTIVITY_STOPPED, /* timestamp= */ 2);
        assertAppUsageEvent(
                appUsageEventList.get(2), AppUsageEventType.ACTIVITY_RESUMED, /* timestamp= */ 3);
        assertAppUsageEvent(
                appUsageEventList.get(3), AppUsageEventType.ACTIVITY_STOPPED, /* timestamp= */ 4);
        assertAppUsageEvent(
                appUsageEventList.get(4), AppUsageEventType.ACTIVITY_RESUMED, /* timestamp= */ 5);
        assertAppUsageEvent(
                appUsageEventList.get(5), AppUsageEventType.ACTIVITY_STOPPED, /* timestamp= */ 6);

        final Map<Integer, Map<Integer, Map<Long, Map<String, List<AppUsagePeriod>>>>>
                appUsagePeriodMap = dataProcessManager.getAppUsagePeriodMap();
        assertThat(appUsagePeriodMap.size()).isEqualTo(3);
        // Day 1
        assertThat(appUsagePeriodMap.get(0).size()).isEqualTo(2);
        Map<Long, Map<String, List<AppUsagePeriod>>> hourlyMap = appUsagePeriodMap.get(0).get(0);
        assertThat(hourlyMap).isNull();
        hourlyMap = appUsagePeriodMap.get(0).get(1);
        assertThat(hourlyMap.size()).isEqualTo(1);
        Map<String, List<AppUsagePeriod>> userMap = hourlyMap.get(1L);
        assertThat(userMap.size()).isEqualTo(1);
        assertThat(userMap.get(packageName).size()).isEqualTo(1);
        assertAppUsagePeriod(userMap.get(packageName).get(0), 3, 4);
        // Day 2
        assertThat(appUsagePeriodMap.get(1).size()).isEqualTo(0);
        // Day 3
        assertThat(appUsagePeriodMap.get(2).size()).isEqualTo(1);
        hourlyMap = appUsagePeriodMap.get(2).get(0);
        assertThat(hourlyMap.size()).isEqualTo(1);
        userMap = hourlyMap.get(1L);
        assertThat(userMap.size()).isEqualTo(1);
        assertThat(userMap.get(packageName).size()).isEqualTo(1);
        assertAppUsagePeriod(userMap.get(packageName).get(0), 5, 6);
    }

    private void assertAppUsageEvent(
            final AppUsageEvent event, final AppUsageEventType eventType, final long timestamp) {
        assertThat(event.getType()).isEqualTo(eventType);
        assertThat(event.getTimestamp()).isEqualTo(timestamp);
    }

    private void assertAppUsagePeriod(
            final AppUsagePeriod period, final long startTime, final long endTime) {
        assertThat(period.getStartTime()).isEqualTo(startTime);
        assertThat(period.getEndTime()).isEqualTo(endTime);
    }

    private static void verifyExpectedBatteryLevelData(
            final BatteryLevelData resultData,
            final List<Long> expectedDailyTimestamps,
            final List<Integer> expectedDailyLevels,
            final List<List<Long>> expectedHourlyTimestamps,
            final List<List<Integer>> expectedHourlyLevels) {
        final BatteryLevelData.PeriodBatteryLevelData dailyResultData =
                resultData.getDailyBatteryLevels();
        final List<BatteryLevelData.PeriodBatteryLevelData> hourlyResultData =
                resultData.getHourlyBatteryLevelsPerDay();
        verifyExpectedDailyBatteryLevelData(
                dailyResultData, expectedDailyTimestamps, expectedDailyLevels);
        verifyExpectedHourlyBatteryLevelData(
                hourlyResultData, expectedHourlyTimestamps, expectedHourlyLevels);
    }

    private static void verifyExpectedDailyBatteryLevelData(
            final BatteryLevelData.PeriodBatteryLevelData dailyResultData,
            final List<Long> expectedDailyTimestamps,
            final List<Integer> expectedDailyLevels) {
        assertThat(dailyResultData.getTimestamps()).isEqualTo(expectedDailyTimestamps);
        assertThat(dailyResultData.getLevels()).isEqualTo(expectedDailyLevels);
    }

    private static void verifyExpectedHourlyBatteryLevelData(
            final List<BatteryLevelData.PeriodBatteryLevelData> hourlyResultData,
            final List<List<Long>> expectedHourlyTimestamps,
            final List<List<Integer>> expectedHourlyLevels) {
        final int expectedHourlySize = expectedHourlyTimestamps.size();
        assertThat(hourlyResultData).hasSize(expectedHourlySize);
        for (int dailyIndex = 0; dailyIndex < expectedHourlySize; dailyIndex++) {
            assertThat(hourlyResultData.get(dailyIndex).getTimestamps())
                    .isEqualTo(expectedHourlyTimestamps.get(dailyIndex));
            assertThat(hourlyResultData.get(dailyIndex).getLevels())
                    .isEqualTo(expectedHourlyLevels.get(dailyIndex));
        }
    }

    @Implements(DatabaseUtils.class)
    public static class ShadowDatabaseUtils {
        private static List<BatteryEvent> sBatteryEvents = null;

        /** Shadow implementation of getBatteryEvents */
        @Implementation
        public static List<BatteryEvent> getBatteryEvents(
                Context context,
                final Calendar calendar,
                final long rawStartTimestamp,
                final List<BatteryEventType> queryBatteryEventTypes) {
            return sBatteryEvents.stream()
                    .filter(event -> queryBatteryEventTypes.contains(event.getType())
                            && event.getTimestamp() >= rawStartTimestamp)
                    .sorted(Comparator.comparingLong(BatteryEvent::getTimestamp).reversed())
                    .collect(Collectors.toList());
        }

        /** Shadow implementation of getLastFullChargeTime */
        @Implementation
        public static long getLastFullChargeTime(Context context) {
            return sBatteryEvents.stream()
                    .filter(event -> event.getType() == BatteryEventType.FULL_CHARGED)
                    .mapToLong(BatteryEvent::getTimestamp)
                    .max().orElse(0L);
        }

        static void cleanBatteryEvents() {
            sBatteryEvents = null;
        }

        static void addBatteryEvent(
                final long timestamp, final BatteryEventType type, final int level
        ) {
            if (sBatteryEvents == null) {
                sBatteryEvents = new ArrayList<>();
            }
            sBatteryEvents.add(BatteryEvent.newBuilder()
                    .setTimestamp(timestamp).setType(type).setBatteryLevel(level).build());
        }
    }
}
