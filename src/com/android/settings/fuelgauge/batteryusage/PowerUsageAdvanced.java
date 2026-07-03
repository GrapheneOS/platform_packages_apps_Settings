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

import static com.android.settings.fuelgauge.BatteryBroadcastReceiver.BatteryUpdateType;
import static com.android.settings.fuelgauge.batteryusage.BatteryChartPreferenceController.SlotUpdateSource.DATA_UPDATE_REFRESH;
import static com.android.settings.fuelgauge.batteryusage.BatteryChartPreferenceController.SlotUpdateSource.INITIAL_REFRESH;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.SearchIndexableResource;
import android.util.Log;
import android.util.Pair;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.view.MenuProvider;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.Loader;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import com.android.internal.content.PackageMonitor;
import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.fuelgauge.BatteryBroadcastReceiver;
import com.android.settings.fuelgauge.PowerUsageFeatureProvider;
import com.android.settings.overlay.FeatureFactory;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.utils.AsyncLoaderCompat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

/** Advanced power usage. */
// LINT.IfChange
@SearchIndexable(forTarget = SearchIndexable.ALL & ~SearchIndexable.ARC)
public class PowerUsageAdvanced extends PowerUsageBase {
    private static final String TAG = "PowerUsageAdvanced";
    private static final String KEY_REFRESH_TYPE = "refresh_type";
    private static final String KEY_BATTERY_CHART = "battery_chart";
    private static final String KEY_BATTERY_ADVANCE_INFO = "battery_advance_info_category";

    @VisibleForTesting
    BatteryHistoryPreference mHistPref;

    @VisibleForTesting
    final BatteryLevelDataLoaderCallbacks mBatteryLevelDataLoaderCallbacks =
            new BatteryLevelDataLoaderCallbacks();

    private PreferenceGroup mBatteryAdvanceInfoPreferenceGroup;
    private MenuProvider mMenuProvider;
    private boolean mIsChartDataLoaded = false;
    private long mStartTimestampMs;

    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ContentObserver mBatteryObserver =
            new ContentObserver(mHandler) {
                @Override
                public void onChange(boolean selfChange) {
                    Log.d(TAG, "onBatteryContentChange: " + selfChange);
                    mIsChartDataLoaded = false;
                    restartBatteryStatsLoader(BatteryBroadcastReceiver.BatteryUpdateType.MANUAL);
                }
            };
    private final PackageMonitor mPackageMonitor =
            new PackageMonitor() {
                @Override
                public void onPackageRemoved(String packageName, int uid) {
                    Log.d(TAG, "onPackageRemoved: " + packageName + ", uid = " + uid);
                    BatteryDiffEntry.clearCacheForUid(uid);
                }
            };
    private final Object mCallbackLock = new Object();

    @VisibleForTesting BatteryTipsController mBatteryTipsController;
    @VisibleForTesting BatteryChartPreferenceController mBatteryChartPreferenceController;
    @VisibleForTesting ScreenOnTimeController mScreenOnTimeController;
    @VisibleForTesting BatteryUsageBreakdownController mBatteryUsageBreakdownController;
    @VisibleForTesting @Nullable BatteryAdvanceInfoController mBatteryAdvanceInfoController;
    @VisibleForTesting @Nullable Optional<BatteryLevelData> mBatteryLevelData;
    @VisibleForTesting @Nullable Optional<AnomalyEventWrapper> mHighlightEventWrapper;
    @VisibleForTesting @Nullable Optional<Map<Long, BatteryDiffData>> mBatteryDiffDataMapCache;
    @VisibleForTesting @Nullable Map<Integer, Map<Integer, BatteryDiffData>> mBatteryUsageMap;

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);
        mHistPref = findPreference(KEY_BATTERY_CHART);
        mBatteryAdvanceInfoPreferenceGroup = findPreference(KEY_BATTERY_ADVANCE_INFO);
        updateBatteryAdvanceInfoVisibility();
        updateBatteryChartPreferenceController();
        AsyncTask.execute(() -> {
            if (getContext() != null) {
                BootBroadcastReceiver.invokeJobRecheck(getContext());
            }
        });
        BatteryDiffEntry.clearCache();
        mPackageMonitor.register(getContext(), Looper.getMainLooper(), UserHandle.ALL, false);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (getActivity().isChangingConfigurations()) {
            BatteryEntry.clearUidCache();
        }
        mPackageMonitor.unregister();
        mExecutor.shutdown();
        BatteryDiffEntry.clearCache();
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.FUELGAUGE_BATTERY_HISTORY_DETAIL;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.power_usage_advanced;
    }

    @Override
    public void onPause() {
        super.onPause();
        // Resets the flag to reload usage data in onResume() callback.
        mIsChartDataLoaded = false;
        final Uri uri = DatabaseUtils.BATTERY_CONTENT_URI;
        if (uri != null) {
            getContext().getContentResolver().unregisterContentObserver(mBatteryObserver);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        mStartTimestampMs = System.currentTimeMillis();
    }

    @Override
    public void onResume() {
        super.onResume();
        final Uri uri = DatabaseUtils.BATTERY_CONTENT_URI;
        if (uri != null) {
            getContext()
                    .getContentResolver()
                    .registerContentObserver(uri, /*notifyForDescendants*/ true, mBatteryObserver);
        }
        if (mBatteryAdvanceInfoController != null) {
            addMenu();
        }
    }

    @Override
    protected RecyclerView.Adapter onCreateAdapter(PreferenceScreen preferenceScreen) {
        final RecyclerView.Adapter adapter = super.onCreateAdapter(preferenceScreen);
        adapter.setHasStableIds(true);
        return adapter;
    }

    @Override
    protected List<AbstractPreferenceController> createPreferenceControllers(Context context) {
        final List<AbstractPreferenceController> controllers = new ArrayList<>();
        mBatteryTipsController = new BatteryTipsController(context);
        mBatteryChartPreferenceController =
                new BatteryChartPreferenceController(
                        context, getSettingsLifecycle(), (SettingsActivity) getActivity());
        mScreenOnTimeController = new ScreenOnTimeController(context);
        mBatteryUsageBreakdownController =
                new BatteryUsageBreakdownController(
                        context, getSettingsLifecycle(), (SettingsActivity) getActivity(), this);
        final PowerUsageFeatureProvider powerUsageFeatureProvider =
                FeatureFactory.getFeatureFactory().getPowerUsageFeatureProvider();
        mBatteryAdvanceInfoController =
                powerUsageFeatureProvider.getBatteryAdvanceInfoController(
                        context,
                        getSettingsLifecycle(),
                        /* fragment= */ this,
                        this::showBatterySlotChart);
        updateBatteryAdvanceInfoVisibility();

        controllers.add(mBatteryTipsController);
        controllers.add(mBatteryChartPreferenceController);
        controllers.add(mScreenOnTimeController);
        controllers.add(mBatteryUsageBreakdownController);
        if (mBatteryAdvanceInfoController != null) {
                controllers.add(mBatteryAdvanceInfoController);
        }
        updateBatteryChartPreferenceController();
        mBatteryChartPreferenceController.setOnSelectedIndexUpdatedListener(
                this::onSelectedSlotDataUpdated);

        // Force UI refresh if battery usage data was loaded before UI initialization.
        onSelectedSlotDataUpdated(INITIAL_REFRESH);
        return controllers;
    }

    @Override
    protected void refreshUi(@BatteryUpdateType int refreshType) {
        // Do nothing
    }

    @Override
    protected void restartBatteryStatsLoader(int refreshType) {
        final Bundle bundle = new Bundle();
        bundle.putInt(KEY_REFRESH_TYPE, refreshType);
        if (!mIsChartDataLoaded) {
            synchronized (mCallbackLock) {
                mIsChartDataLoaded = true;
                mBatteryLevelData = null;
                mBatteryUsageMap = null;
                mHighlightEventWrapper = null;
                mBatteryDiffDataMapCache = null;
            }
            restartLoader(
                    LoaderIndex.BATTERY_LEVEL_DATA_LOADER,
                    bundle,
                    mBatteryLevelDataLoaderCallbacks);
        }
    }

    @VisibleForTesting
    void onBatteryLevelDataUpdate(BatteryLevelData batteryLevelData) {
        synchronized (mCallbackLock) {
            if (!isFragmentReady()) {
                Log.w(TAG, "onBatteryLevelDataUpdate: fragment not ready");
                return;
            }
            mBatteryLevelData = Optional.ofNullable(batteryLevelData);
        }

        if (mBatteryAdvanceInfoController != null) {
            mBatteryAdvanceInfoController.updateBatteryChartLayoutStatus(/* onInitialized= */ true);
            if (mBatteryAdvanceInfoController.isAllLayoutLoaded()) {
                mBatteryAdvanceInfoController.onBatteryChartRefreshed();
            } else {
                mMetricsFeatureProvider.action(
                        getContext(),
                        SettingsEnums.ACTION_BATTERY_USAGE_CHART_ON_HOLD);
                Log.d(TAG, "Battery chart has been delayed due to advance info");
                return;
            }
        }

        showBatterySlotChart();
        Log.d(
                TAG,
                String.format(
                        "BatteryUsage chart shows in %d millis",
                        System.currentTimeMillis() - mStartTimestampMs));
    }

    @VisibleForTesting
    void onBatteryDiffDataMapUpdate(Map<Long, BatteryDiffData> batteryDiffDataMap) {
        synchronized (mCallbackLock) {
            if (!isFragmentReady()) {
                Log.w(TAG, "onBatteryDiffDataMapUpdate: fragment not ready");
                return;
            }
            if (mBatteryLevelData == null) {
                mBatteryDiffDataMapCache = Optional.of(batteryDiffDataMap);
                Log.w(TAG, "onBatteryDiffDataMapUpdate: batteryLevelData is null, "
                        + "will call this method again in onBatteryLevelDataUpdate().");
                return;
            }
        }

        mHandler.post(() -> {
            mBatteryUsageMap =
                    DataProcessor.generateBatteryUsageMap(
                            getContext(), batteryDiffDataMap, mBatteryLevelData.orElse(null));
            Log.d(TAG, "onBatteryDiffDataMapUpdate: " + mBatteryUsageMap);
            DataProcessor.loadLabelAndIcon(mBatteryUsageMap);
            onSelectedSlotDataUpdated(DATA_UPDATE_REFRESH);
            detectAnomaly();
            logScreenUsageTime();
            if (mBatteryChartPreferenceController != null
                    && mBatteryLevelData.isEmpty()
                    && isBatteryUsageMapNullOrEmpty()) {
                // No available battery usage and battery level data.
                mBatteryChartPreferenceController.showEmptyChart();
            }
        });
    }

    @VisibleForTesting boolean isFragmentReady() {
        return isVisible() || isResumed();
    }

    private void addMenu() {
        if (mMenuProvider != null) {
            return;
        }

        mMenuProvider = new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menu.add(Menu.NONE, Menu.FIRST, /*order=*/ 0, R.string.battery_advance_info_menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == Menu.FIRST) {
                    FeatureFactory.getFeatureFactory().getPowerUsageFeatureProvider()
                            .launchBatteryAdvanceInfoMenu(getContext());
                    return true;
                }
                return false;
            }
        };
        requireActivity().addMenuProvider(mMenuProvider);
    }

    private void showBatterySlotChart() {
        if (mBatteryChartPreferenceController == null || mBatteryLevelData == null) {
            return;
        }

        mBatteryChartPreferenceController.onBatteryLevelDataUpdate(
                mBatteryLevelData.orElse(null));

        Map<Long, BatteryDiffData> batteryDiffDataMap = null;
        synchronized (mCallbackLock) {
            if (mBatteryDiffDataMapCache != null && mBatteryDiffDataMapCache.isPresent()) {
                batteryDiffDataMap = mBatteryDiffDataMapCache.get();
                mBatteryDiffDataMapCache = null;
            }
        }
        if (batteryDiffDataMap != null) {
            onBatteryDiffDataMapUpdate(batteryDiffDataMap);
            Log.d(TAG, "Restart onBatteryDiffDataMapUpdate with cache");
        }
    }

    private void onSelectedSlotDataUpdated(int slotUpdateSource) {
        if (mBatteryChartPreferenceController == null
                || mScreenOnTimeController == null
                || mBatteryUsageBreakdownController == null
                || mBatteryUsageMap == null) {
            return;
        }

        final int dailyIndex = mBatteryChartPreferenceController.getDailyChartIndex();
        final int hourlyIndex = mBatteryChartPreferenceController.getHourlyChartIndex();
        final String slotInformation =
                mBatteryChartPreferenceController.getSlotInformation(
                        /* isAccessibilityText= */ false);
        final String accessibilitySlotInformation =
                mBatteryChartPreferenceController.getSlotInformation(
                        /* isAccessibilityText= */ true);
        final BatteryDiffData slotUsageData = mBatteryUsageMap.get(dailyIndex).get(hourlyIndex);
        mScreenOnTimeController.handleScreenOnTimeUpdated(
                slotUsageData != null ? slotUsageData.getScreenOnTime() : 0L,
                slotInformation,
                accessibilitySlotInformation);
        // Hide card tips if the related highlight slot was clicked.
        if (isAppsAnomalyEventFocused()) {
            mBatteryTipsController.acceptTipsCard();
        }
        mBatteryUsageBreakdownController.handleBatteryUsageUpdated(
                slotUsageData,
                slotInformation,
                accessibilitySlotInformation,
                isBatteryUsageMapNullOrEmpty(),
                isAppsAnomalyEventFocused(),
                mHighlightEventWrapper);
        refreshBatteryAdvanceInfo(
                /* slotUpdateSource= */ slotUpdateSource,
                /* selectedDailyIndex= */ dailyIndex,
                /* selectedSlotText= */ mBatteryChartPreferenceController.getDailyInformation());
        Log.d(
                TAG,
                String.format(
                        "Battery usage list shows in %d millis, slot update source %d",
                        System.currentTimeMillis() - mStartTimestampMs,
                        slotUpdateSource));
    }

    private void detectAnomaly() {
        try {
            mExecutor.execute(this::detectAnomalyInner);
        } catch (Exception e) {
            Log.e(TAG, "detectAnomaly failed: ", e);
        }
    }

    private void detectAnomalyInner() {
        final PowerUsageFeatureProvider powerUsageFeatureProvider =
                FeatureFactory.getFeatureFactory().getPowerUsageFeatureProvider();
        final PowerAnomalyEventList anomalyEventList =
                powerUsageFeatureProvider.detectPowerAnomaly(
                        getContext(),
                        /* displayDrain= */ 0,
                        DetectRequestSourceType.TYPE_USAGE_UI);
        mHandler.post(() -> onAnomalyDetected(anomalyEventList));
    }

    private void refreshBatteryAdvanceInfo(
            int slotUpdateSource, int selectedDailyIndex, @Nullable String selectedSlotText) {
        if (mBatteryAdvanceInfoController == null) {
            Log.d(TAG, "refreshBatteryAdvanceInfo: mBatteryAdvanceInfoController is null");
            return;
        }
        mBatteryAdvanceInfoController.onBatteryUsageUpdated(
                /* batteryDiffDataMap= */ mBatteryUsageMap,
                /* selectedDailyIndex= */ selectedDailyIndex,
                /* slotUpdateSource= */ slotUpdateSource,
                /* description= */ selectedSlotText);
    }

    private void onAnomalyDetected(PowerAnomalyEventList anomalyEventList) {
        if (!isVisible() && !isResumed()) {
            Log.w(TAG, "onAnomalyDetected: fragment not ready");
            return;
        }
        if (anomalyEventList == null) {
            Log.d(TAG, "onAnomalyDetected: anomalyEventList is null");
            return;
        }
        logPowerAnomalyEventList(anomalyEventList);
        final Set<String> dismissedPowerAnomalyKeys =
                DatabaseUtils.getDismissedPowerAnomalyKeys(getContext());
        Log.d(TAG, "dismissedPowerAnomalyKeys = " + dismissedPowerAnomalyKeys);

        // Choose an app anomaly event with highest score to show highlight slot
        final PowerAnomalyEvent highlightEvent =
                getAnomalyEvent(anomalyEventList, PowerAnomalyEvent::hasWarningItemInfo);
        // Choose an event never dismissed to show as card.
        // If the slot is already highlighted, the tips card should be the corresponding app
        // or settings anomaly event.
        final PowerAnomalyEvent tipsCardEvent =
                getAnomalyEvent(
                        anomalyEventList,
                        event ->
                                !dismissedPowerAnomalyKeys.contains(event.getDismissRecordKey())
                                        && (event.equals(highlightEvent)
                                                || !event.hasWarningItemInfo()));
        onDisplayAnomalyEventUpdated(tipsCardEvent, highlightEvent);
    }

    @VisibleForTesting
    void onDisplayAnomalyEventUpdated(
            PowerAnomalyEvent tipsCardEvent, PowerAnomalyEvent highlightEvent) {
        if (mBatteryTipsController == null
                || mBatteryChartPreferenceController == null
                || mBatteryUsageBreakdownController == null) {
            return;
        }

        final boolean isSameAnomalyEvent = (tipsCardEvent == highlightEvent);
        // Update battery tips card preference & behaviour
        mBatteryTipsController.setOnAnomalyConfirmListener(null);
        mBatteryTipsController.setOnAnomalyRejectListener(null);
        final AnomalyEventWrapper tipsCardEventWrapper =
                (tipsCardEvent == null)
                        ? null
                        : new AnomalyEventWrapper(getContext(), tipsCardEvent);
        if (tipsCardEventWrapper != null) {
            tipsCardEventWrapper.setRelatedBatteryDiffEntry(
                    findRelatedBatteryDiffEntry(tipsCardEventWrapper));
        }
        mBatteryTipsController.handleBatteryTipsCardUpdated(
                tipsCardEventWrapper, isSameAnomalyEvent);

        // Update highlight slot effect in battery chart view
        Pair<Integer, Integer> highlightSlotIndexPair =
                Pair.create(
                        BatteryChartViewModel.SELECTED_INDEX_INVALID,
                        BatteryChartViewModel.SELECTED_INDEX_INVALID);
        mHighlightEventWrapper =
                Optional.ofNullable(
                        isSameAnomalyEvent
                                ? tipsCardEventWrapper
                                : ((highlightEvent != null)
                                        ? new AnomalyEventWrapper(getContext(), highlightEvent)
                                        : null));
        if (mBatteryLevelData != null
                && mBatteryLevelData.isPresent()
                && mHighlightEventWrapper.isPresent()
                && mHighlightEventWrapper.get().hasHighlightSlotPair(mBatteryLevelData.get())) {
            highlightSlotIndexPair =
                    mHighlightEventWrapper.get().getHighlightSlotPair(mBatteryLevelData.get());
            if (isSameAnomalyEvent) {
                // For main button, focus on highlight slot when clicked
                mBatteryTipsController.setOnAnomalyConfirmListener(
                        () -> {
                            mBatteryChartPreferenceController.selectHighlightSlotIndex();
                            mBatteryTipsController.acceptTipsCard();
                        });
            }
        }
        mBatteryChartPreferenceController.onHighlightSlotIndexUpdate(
                highlightSlotIndexPair.first, highlightSlotIndexPair.second);
    }

    @VisibleForTesting
    BatteryDiffEntry findRelatedBatteryDiffEntry(AnomalyEventWrapper eventWrapper) {
        if (eventWrapper == null
                || mBatteryLevelData == null
                || mBatteryLevelData.isEmpty()
                || !eventWrapper.hasHighlightSlotPair(mBatteryLevelData.get())
                || !eventWrapper.hasAnomalyEntryKey()
                || mBatteryUsageMap == null) {
            return null;
        }
        final Pair<Integer, Integer> highlightSlotIndexPair =
                eventWrapper.getHighlightSlotPair(mBatteryLevelData.get());
        final BatteryDiffData relatedDiffData =
                mBatteryUsageMap
                        .get(highlightSlotIndexPair.first)
                        .get(highlightSlotIndexPair.second);
        final String anomalyEntryKey = eventWrapper.getAnomalyEntryKey();
        if (relatedDiffData == null || anomalyEntryKey == null) {
            return null;
        }
        for (BatteryDiffEntry entry : relatedDiffData.getAppDiffEntryList()) {
            if (anomalyEntryKey.equals(entry.getKey())) {
                return entry;
            }
        }
        return null;
    }

    private void updateBatteryChartPreferenceController() {
        if (mHistPref != null && mBatteryChartPreferenceController != null) {
            mHistPref.setChartPreferenceController(mBatteryChartPreferenceController);
        }
    }

    private void updateBatteryAdvanceInfoVisibility() {
        if (mBatteryAdvanceInfoPreferenceGroup != null && mBatteryAdvanceInfoController == null) {
            mBatteryAdvanceInfoPreferenceGroup.setVisible(false);
        }
    }

    private boolean isBatteryUsageMapNullOrEmpty() {
        final BatteryDiffData allBatteryDiffData = getAllBatteryDiffData(mBatteryUsageMap);
        // If all data is null or empty, each slot must be null or empty.
        return allBatteryDiffData == null
                || (allBatteryDiffData.getAppDiffEntryList().isEmpty()
                        && allBatteryDiffData.getSystemDiffEntryList().isEmpty());
    }

    private boolean isAppsAnomalyEventFocused() {
        return mBatteryChartPreferenceController != null
                && mBatteryChartPreferenceController.isHighlightSlotFocused();
    }

    private void logScreenUsageTime() {
        final BatteryDiffData allBatteryDiffData = getAllBatteryDiffData(mBatteryUsageMap);
        if (allBatteryDiffData == null) {
            return;
        }
        long totalForegroundUsageTime = 0;
        for (final BatteryDiffEntry entry : allBatteryDiffData.getAppDiffEntryList()) {
            totalForegroundUsageTime += entry.mForegroundUsageTimeInMs;
        }
        mMetricsFeatureProvider.action(
                getContext(),
                SettingsEnums.ACTION_BATTERY_USAGE_SCREEN_ON_TIME,
                (int) allBatteryDiffData.getScreenOnTime());
        mMetricsFeatureProvider.action(
                getContext(),
                SettingsEnums.ACTION_BATTERY_USAGE_FOREGROUND_USAGE_TIME,
                (int) totalForegroundUsageTime);
    }

    @VisibleForTesting
    static PowerAnomalyEvent getAnomalyEvent(
            PowerAnomalyEventList anomalyEventList, Predicate<PowerAnomalyEvent> predicate) {
        if (anomalyEventList == null || anomalyEventList.getPowerAnomalyEventsCount() == 0) {
            return null;
        }

        final PowerAnomalyEvent filterAnomalyEvent =
                anomalyEventList.getPowerAnomalyEventsList().stream()
                        .filter(predicate)
                        .max(Comparator.comparing(PowerAnomalyEvent::getScore))
                        .orElse(null);
        Log.d(TAG, "filterAnomalyEvent = "
                + (filterAnomalyEvent == null ? null : filterAnomalyEvent.getEventId()));
        return filterAnomalyEvent;
    }

    private static void logPowerAnomalyEventList(PowerAnomalyEventList anomalyEventList) {
        final StringBuilder stringBuilder = new StringBuilder();
        for (PowerAnomalyEvent anomalyEvent : anomalyEventList.getPowerAnomalyEventsList()) {
            stringBuilder.append(anomalyEvent.getEventId()).append(", ");
        }
        Log.d(TAG, "anomalyEventList = [" + stringBuilder + "]");
    }

    private static BatteryDiffData getAllBatteryDiffData(
            Map<Integer, Map<Integer, BatteryDiffData>> batteryUsageMap) {
        return batteryUsageMap == null
                ? null
                : batteryUsageMap
                        .get(BatteryChartViewModel.SELECTED_INDEX_ALL)
                        .get(BatteryChartViewModel.SELECTED_INDEX_ALL);
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider() {
                @Override
                public List<SearchIndexableResource> getXmlResourcesToIndex(
                        Context context, boolean enabled) {
                    final SearchIndexableResource sir = new SearchIndexableResource(context);
                    sir.xmlResId = R.xml.power_usage_advanced;
                    return Arrays.asList(sir);
                }

                @Override
                public List<AbstractPreferenceController> createPreferenceControllers(
                        Context context) {
                    final List<AbstractPreferenceController> controllers = new ArrayList<>();
                    controllers.add(
                            new BatteryChartPreferenceController(
                                    context, null /* lifecycle */, null /* activity */));
                    controllers.add((new ScreenOnTimeController(context)));
                    controllers.add(
                            new BatteryUsageBreakdownController(
                                    context,
                                    null /* lifecycle */,
                                    null /* activity */,
                                    null /* fragment */));
                    controllers.add(new BatteryTipsController(context));
                    return controllers;
                }
            };

    private class BatteryLevelDataLoaderCallbacks
            implements LoaderManager.LoaderCallbacks<BatteryLevelData> {
        @Override
        public Loader<BatteryLevelData> onCreateLoader(int id, Bundle bundle) {
            return new AsyncLoaderCompat<BatteryLevelData>(getContext().getApplicationContext()) {
                @Override
                protected void onDiscardResult(BatteryLevelData result) {}

                @Override
                public BatteryLevelData loadInBackground() {
                    Context context = getContext();
                    return DataProcessManager.getBatteryLevelData(
                            context,
                            getLifecycle(),
                            new UserIdsSeries(context, /* isNonUIRequest= */ false),
                            /* isFromPeriodJob= */ false,
                            PowerUsageAdvanced.this::onBatteryDiffDataMapUpdate);
                }
            };
        }

        @Override
        public void onLoadFinished(
                Loader<BatteryLevelData> loader, BatteryLevelData batteryLevelData) {
            PowerUsageAdvanced.this.onBatteryLevelDataUpdate(batteryLevelData);
        }

        @Override
        public void onLoaderReset(Loader<BatteryLevelData> loader) {}
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NonNull Context context) {
        return PowerUsageAdvancedScreen.KEY;
    }
}
// LINT.ThenChange(PowerUsageAdvancedScreen.kt)
