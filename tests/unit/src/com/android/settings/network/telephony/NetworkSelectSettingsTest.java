/*
 * Copyright (C) 2021 The Android Open Source Project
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
package com.android.settings.network.telephony;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Message;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;
import android.telephony.CellIdentity;
import android.telephony.CellIdentityGsm;
import android.telephony.CellIdentityLte;
import android.telephony.CellInfo;
import android.telephony.CellInfoGsm;
import android.telephony.CellInfoLte;
import android.telephony.CellSignalStrength;
import android.telephony.CellSignalStrengthGsm;
import android.telephony.CellSignalStrengthLte;
import android.telephony.TelephonyManager;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceManager;
import androidx.test.annotation.UiThreadTest;
import androidx.test.core.app.ApplicationProvider;

import com.android.internal.telephony.OperatorInfo;
import com.android.settings.network.telephony.scan.NetworkScanRepository;
import com.android.settings.network.telephony.scan.NetworkScanRepository.NetworkScanResult;
import com.android.settings.testutils.ResourcesUtils;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;

import com.google.common.collect.ImmutableList;

import kotlinx.coroutines.Job;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class NetworkSelectSettingsTest {
    private static final int SUB_ID = 2;
    private static final String CARRIER_NAME1 = "CarrierName1";
    private static final String CARRIER_NAME2 = "CarrierName2";

    @Mock
    public Resources mResources;
    @Mock
    public TelephonyManager mTelephonyManager;
    @Mock
    public CarrierConfigManager mCarrierConfigManager;
    @Mock
    public MetricsFeatureProvider mMetricsFeatureProvider;
    @Mock
    private CellInfo mCellInfo1;
    @Mock
    private CellIdentity mCellId1;
    @Mock
    private CellInfo mCellInfo2;
    @Mock
    private CellIdentity mCellId2;

    @Mock
    public PreferenceManager mPreferenceManager;
    @Mock
    public NetworkSelectRepository mNetworkSelectRepository;
    public LifecycleOwner mLifecycleOwner;
    public LifecycleRegistry mLifecycleRegistry;

    public Context mContext;
    public PreferenceCategory mPreferenceCategory;

    private TargetClass mNetworkSelectSettings;
    private int mConnectedResId;
    private int mCouldNotConnectResId;

    @Before
    @UiThreadTest
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mLifecycleOwner = mock(LifecycleOwner.class);
        mLifecycleRegistry = new LifecycleRegistry(mLifecycleOwner);
        mLifecycleRegistry.setCurrentState(Lifecycle.State.RESUMED);
        when(mLifecycleOwner.getLifecycle()).thenReturn(mLifecycleRegistry);

        Context realContext = ApplicationProvider.getApplicationContext();
        mConnectedResId = ResourcesUtils.getResourcesId(realContext, "string", "network_connected");
        mCouldNotConnectResId = ResourcesUtils.getResourcesId(realContext, "string",
                "network_could_not_connect");

        mContext = spy(realContext);
        doReturn(mResources).when(mContext).getResources();
        doReturn(mContext).when(mPreferenceManager).getContext();

        mPreferenceCategory = spy(new PreferenceCategory(mContext));
        doReturn(mPreferenceManager).when(mPreferenceCategory).getPreferenceManager();
        doReturn(mCellId1).when(mCellInfo1).getCellIdentity();
        doReturn(mock(CellSignalStrength.class)).when(mCellInfo1).getCellSignalStrength();
        doReturn(CARRIER_NAME1).when(mCellId1).getOperatorAlphaLong();
        doReturn(mCellId2).when(mCellInfo2).getCellIdentity();
        doReturn(mock(CellSignalStrength.class)).when(mCellInfo2).getCellSignalStrength();
        doReturn(CARRIER_NAME2).when(mCellId2).getOperatorAlphaLong();
        mNetworkSelectSettings = new TargetClass(this);

        PersistableBundle config = new PersistableBundle();
        config.putBoolean(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL, true);
        doReturn(config).when(mCarrierConfigManager).getConfigForSubId(SUB_ID,
                CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL,
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL);

        doReturn(TelephonyManager.DATA_CONNECTED).when(mTelephonyManager).getDataState();
        doReturn(true).when(mTelephonyManager)
                .setNetworkSelectionModeManual(any(OperatorInfo.class), eq(true));
    }

    public static class TargetClass extends NetworkSelectSettings {
        private final NetworkSelectSettingsTest mTestEnv;
        public boolean mIsPreferenceScreenEnabled;
        public boolean mIsProgressBarVisible;

        public TargetClass(NetworkSelectSettingsTest env) {
            mTestEnv = env;
        }

        @Override
        public Context getContext() {
            return mTestEnv.mContext;
        }

        @Override
        public PreferenceManager getPreferenceManager() {
            return mTestEnv.mPreferenceManager;
        }

        @Override
        protected PreferenceCategory getPreferenceCategory(String preferenceKey) {
            return mTestEnv.mPreferenceCategory;
        }

        @Override
        protected TelephonyManager getTelephonyManager(Context context, int subscriptionId) {
            return mTestEnv.mTelephonyManager;
        }

        @Override
        protected CarrierConfigManager getCarrierConfigManager(Context context) {
            return mTestEnv.mCarrierConfigManager;
        }

        @Override
        protected MetricsFeatureProvider getMetricsFeatureProvider(Context context) {
            return mTestEnv.mMetricsFeatureProvider;
        }

        @Override
        protected boolean isPreferenceScreenEnabled() {
            return mIsPreferenceScreenEnabled;
        }

        @Override
        protected void enablePreferenceScreen(boolean enable) {
            mIsPreferenceScreenEnabled = enable;
        }

        @Override
        protected void setProgressBarVisible(boolean visible) {
            mIsProgressBarVisible = visible;
        }

        public List<String> mMockSatellitePlmns = new ArrayList<>();

        @Override
        protected List<String> getSatellitePlmnsForCarrierWrapper() {
            return mMockSatellitePlmns;
        }

        @Override
        protected NetworkOperatorPreference createNetworkOperatorPreference(CellInfo cellInfo) {
            NetworkOperatorPreference pref = super.createNetworkOperatorPreference(cellInfo);
            if (cellInfo == mTestEnv.mCellInfo1) {
                pref.updateCell(cellInfo, mTestEnv.mCellId1);
            } else if (cellInfo == mTestEnv.mCellInfo2) {
                pref.updateCell(cellInfo, mTestEnv.mCellId2);
            }
            return pref;
        }

        @Override
        protected int getSubId() {
            return SUB_ID;
        }

        @Override
        protected NetworkSelectRepository getNetworkSelectRepository(Context context, int subId) {
            return mTestEnv.mNetworkSelectRepository;
        }

        @Override
        protected LifecycleOwner getLifecycleOwner() {
            return mTestEnv.mLifecycleOwner;
        }
    }

    @Test
    @UiThreadTest
    public void updateAllPreferenceCategory_correctOrderingPreference() {
        NetworkScanResult result = new NetworkScanResult(
                NetworkScanRepository.NetworkScanState.COMPLETE,
                ImmutableList.of(mCellInfo1, mCellInfo2));
        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        mNetworkSelectSettings.scanResultHandler(result);

        assertThat(mPreferenceCategory.getPreferenceCount()).isEqualTo(2);
        final NetworkOperatorPreference preference =
                (NetworkOperatorPreference) mPreferenceCategory.getPreference(1);
        assertThat(preference.getOperatorName()).isEqualTo(mCellId2.getOperatorAlphaLong());
    }

    @Test
    @UiThreadTest
    public void updateForbiddenPlmns_forbiddenPlmnsNull_shouldNotCrash() {
        when(mTelephonyManager.getForbiddenPlmns()).thenReturn(null);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // Should not Crash
        mNetworkSelectSettings.updateForbiddenPlmns();
    }

    @Test
    public void filterOutSatellitePlmn_filterOutSatellitePlmn_whenKeyIsTrue() {
        PersistableBundle config = new PersistableBundle();
        config.putBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL, true);
        doReturn(config).when(mCarrierConfigManager).getConfigForSubId(eq(SUB_ID),
                eq(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL),
                eq(CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL));

        List<String> testSatellitePlmn = new ArrayList<>(Arrays.asList("123232", "123235"));
        mNetworkSelectSettings.mMockSatellitePlmns = testSatellitePlmn;

        /* Expect filter out satellite plmns when
           KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL is true, and there is available
           satellite plmns. */
        mNetworkSelectSettings.onCreateInitialization();
        List<CellInfo> testList = Arrays.asList(
                createLteCellInfo(true, 123, "123", "232", "CarrierA"),
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"),
                createGsmCellInfo(false, 1234, "123", "235", "CarrierD"));
        List<CellInfo> expected = Arrays.asList(
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"));
        assertThat(mNetworkSelectSettings.filterOutSatellitePlmn(testList)).isEqualTo(expected);
    }

    @Test
    public void filterOutSatellitePlmn_filterOutSatellitePlmn_whenNoSatellitePlmnIsAvailable() {
        PersistableBundle config = new PersistableBundle();
        config.putBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL, true);
        doReturn(config).when(mCarrierConfigManager).getConfigForSubId(eq(SUB_ID),
                eq(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL),
                eq(CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL));

        List<String> testSatellitePlmn = new ArrayList<>(Arrays.asList("123232", "123235"));
        mNetworkSelectSettings.mMockSatellitePlmns = testSatellitePlmn;

        // Expect no filter out when there is no available satellite plmns.
        mNetworkSelectSettings.onCreateInitialization();
        testSatellitePlmn = new ArrayList<>();
        mNetworkSelectSettings.mMockSatellitePlmns = testSatellitePlmn;
        mNetworkSelectSettings.onCreateInitialization();
        List<CellInfo> testList = Arrays.asList(
                createLteCellInfo(true, 123, "123", "232", "CarrierA"),
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"),
                createGsmCellInfo(false, 12345, "123", "235", "CarrierD"));
        List<CellInfo> expected = Arrays.asList(
                createLteCellInfo(true, 123, "123", "232", "CarrierA"),
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"),
                createGsmCellInfo(false, 12345, "123", "235", "CarrierD"));
        assertThat(mNetworkSelectSettings.filterOutSatellitePlmn(testList)).isEqualTo(expected);

        // Expect no filter out when KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL is false.
        config.putBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL, false);
        mNetworkSelectSettings.onCreateInitialization();
        assertThat(mNetworkSelectSettings.filterOutSatellitePlmn(testList)).isEqualTo(expected);
    }

    @Test
    public void filterOutSatellitePlmn_filterOutSatellitePlmn_whenKeyIsFalse() {
        PersistableBundle config = new PersistableBundle();
        config.putBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL, true);
        doReturn(config).when(mCarrierConfigManager).getConfigForSubId(eq(SUB_ID),
                eq(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL),
                eq(CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL));

        List<String> testSatellitePlmn = new ArrayList<>(Arrays.asList("123232", "123235"));
        mNetworkSelectSettings.mMockSatellitePlmns = testSatellitePlmn;

        // Expect no filter out when KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL is false.
        config.putBoolean(
                CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL, false);
        mNetworkSelectSettings.onCreateInitialization();
        List<CellInfo> testList = Arrays.asList(
                createLteCellInfo(true, 123, "123", "232", "CarrierA"),
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"),
                createGsmCellInfo(false, 12345, "123", "235", "CarrierD"));
        List<CellInfo> expected = Arrays.asList(
                createLteCellInfo(true, 123, "123", "232", "CarrierA"),
                createGsmCellInfo(false, 123, "123", "233", "CarrierB"),
                createLteCellInfo(false, 1234, "123", "234", "CarrierC"),
                createGsmCellInfo(false, 12345, "123", "235", "CarrierD"));
        assertThat(mNetworkSelectSettings.filterOutSatellitePlmn(testList)).isEqualTo(expected);
    }

    private CellInfoLte createLteCellInfo(boolean registered, int cellId, String mcc, String mnc,
            String plmnName) {
        CellIdentityLte cil = new CellIdentityLte(
                cellId, 5, 200, 2000, new int[]{1, 2}, 10000, mcc, mnc, plmnName, plmnName,
                Collections.emptyList(), null);
        CellSignalStrengthLte cssl = new CellSignalStrengthLte(15, 16, 17, 18, 19, 20);

        CellInfoLte cellInfoLte = new CellInfoLte();
        cellInfoLte.setRegistered(registered);
        cellInfoLte.setTimeStamp(22);
        cellInfoLte.setCellIdentity(cil);
        cellInfoLte.setCellSignalStrength(cssl);
        return cellInfoLte;
    }

    private CellInfoGsm createGsmCellInfo(boolean registered, int cellId, String mcc, String mnc,
            String plmnName) {
        CellIdentityGsm cig = new CellIdentityGsm(1, cellId, 40, 5, mcc, mnc, plmnName, plmnName,
                Collections.emptyList());
        CellSignalStrengthGsm cssg = new CellSignalStrengthGsm(5, 6, 7);
        CellInfoGsm cellInfoGsm = new CellInfoGsm();
        cellInfoGsm.setRegistered(registered);
        cellInfoGsm.setTimeStamp(9);
        cellInfoGsm.setCellIdentity(cig);
        cellInfoGsm.setCellSignalStrength(cssg);
        return cellInfoGsm;
    }

    @Test
    @UiThreadTest
    public void onPreferenceTreeClick_notNetworkOperatorPreference_noCrash() {
        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        mNetworkSelectSettings.onPreferenceTreeClick(new Preference(mContext));
    }

    @Test
    @UiThreadTest
    public void onPreferenceTreeClick_nullOperatorInfo_returnsFalse() {
        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        when(mockPref.getOperatorInfo()).thenReturn(null);

        boolean result = mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        assertThat(result).isFalse();
    }

    @Test
    @UiThreadTest
    public void onPreferenceTreeClick_emptyOperatorNumeric_returnsFalse() {
        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        boolean result = mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        assertThat(result).isFalse();
    }

    @Test
    @UiThreadTest
    public void onPreferenceTreeClick_validOperator_callsRepository() {
        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        boolean result = mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        assertThat(result).isTrue();

        verify(mNetworkSelectRepository).launchWaitForRegistrationChange(
                org.mockito.Mockito.any(), eq("12345"), org.mockito.Mockito.any());
    }

    @Test
    @UiThreadTest
    public void testAsyncRegistration_successUpdatesUI() throws Exception {
        Job mockJob = mock(Job.class);
        ArgumentCaptor<kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit>>
                callbackCaptor =
                ArgumentCaptor.forClass(kotlin.jvm.functions.Function1.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), callbackCaptor.capture())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 1. Click preference (launches job)
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit> callback =
                callbackCaptor.getValue();

        // 2. Trigger async registration success callback
        callback.invoke(true);

        // Fetch private handler
        java.lang.reflect.Field handlerField =
                NetworkSelectSettings.class.getDeclaredField("mHandler");
        handlerField.setAccessible(true);
        Handler handler = (Handler) handlerField.get(mNetworkSelectSettings);

        // Process registration outcome event
        Message reportMsg = handler.obtainMessage(3); // EVENT_REGISTRATION_CHANGE_REPORTED = 3
        reportMsg.obj = true;
        handler.handleMessage(reportMsg);

        // ASSERT: UI is NOT updated to success yet, as RIL command has not completed!
        verify(mockPref, never()).setSummary(mConnectedResId);
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isTrue();
        assertThat(mNetworkSelectSettings.mIsPreferenceScreenEnabled).isFalse();

        // 3. Post EVENT_MANUAL_NETWORK_SELECT_DONE = 1 success (RIL returns success)
        Message msg = handler.obtainMessage(1);
        msg.obj = true;
        handler.handleMessage(msg);

        // Verify UI states reset to success
        verify(mockPref).setSummary(mConnectedResId);
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isFalse();
        assertThat(mNetworkSelectSettings.mIsPreferenceScreenEnabled).isTrue();

        // Verify job reference nulled out
        java.lang.reflect.Field jobField =
                NetworkSelectSettings.class.getDeclaredField("mRegistrationChangeJob");
        jobField.setAccessible(true);
        Job activeJob = (Job) jobField.get(mNetworkSelectSettings);
        assertThat(activeJob).isNull();
    }

    @Test
    @UiThreadTest
    public void testGatedTimeout_doesNotOverwriteSuccess() throws Exception {
        Job mockJob = mock(Job.class);
        ArgumentCaptor<kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit>>
                callbackCaptor =
                ArgumentCaptor.forClass(kotlin.jvm.functions.Function1.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), callbackCaptor.capture())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 1. Click preference
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit> callback =
                callbackCaptor.getValue();

        // 2. Simulate registration success (resets UI, nulls job reference)
        callback.invoke(true);

        // Get private mHandler
        java.lang.reflect.Field handlerField =
                NetworkSelectSettings.class.getDeclaredField("mHandler");
        handlerField.setAccessible(true);
        Handler handler = (Handler) handlerField.get(mNetworkSelectSettings);

        // Process registration outcome
        Message reportMsg = handler.obtainMessage(3); // EVENT_REGISTRATION_CHANGE_REPORTED = 3
        reportMsg.obj = true;
        handler.handleMessage(reportMsg);

        // 3. Post EVENT_MANUAL_NETWORK_SELECT_DONE = 1 success
        Message msg = handler.obtainMessage(1);
        msg.obj = true;
        handler.handleMessage(msg);

        // Verify summary is Connected
        verify(mockPref).setSummary(mConnectedResId);

        // 4. Force post late timeout EVENT_WAIT_FOR_REGISTRATION_TIMEOUT = 2
        Message timeoutMsg = handler.obtainMessage(2);
        handler.handleMessage(timeoutMsg);

        // EXPECTATION: Gated timeout MUST NOT overwrite UI connected state to failed
        verify(mockPref, never()).setSummary(mCouldNotConnectResId);
        verify(mockPref).setSummary(mConnectedResId);
    }

    @Test
    @UiThreadTest
    public void testGatedTimeout_resetsUIIfStillWaiting() throws Exception {
        Job mockJob = mock(Job.class);
        ArgumentCaptor<kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit>>
                callbackCaptor =
                ArgumentCaptor.forClass(kotlin.jvm.functions.Function1.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), callbackCaptor.capture())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 1. Click preference
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);

        java.lang.reflect.Field handlerField =
                NetworkSelectSettings.class.getDeclaredField("mHandler");
        handlerField.setAccessible(true);
        Handler handler = (Handler) handlerField.get(mNetworkSelectSettings);

        // 2. Post EVENT_MANUAL_NETWORK_SELECT_DONE = 1 success
        // Since mRegistrationChangeJob is active, this schedules the timeout!
        Message msg = handler.obtainMessage(1);
        msg.obj = true;
        handler.handleMessage(msg);

        // Verify UI remains connecting
        verify(mockPref, times(1)).setSummary(anyInt());
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isTrue();

        // 3. Post EVENT_WAIT_FOR_REGISTRATION_TIMEOUT = 2
        Message timeoutMsg = handler.obtainMessage(2);
        handler.handleMessage(timeoutMsg);

        // EXPECTATION: Gated timeout cancels job and resets UI to could_not_connect
        verify(mockJob).cancel(null);
        verify(mockPref).setSummary(mCouldNotConnectResId);
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isFalse();
        assertThat(mNetworkSelectSettings.mIsPreferenceScreenEnabled).isTrue();
    }

    @Test
    @UiThreadTest
    public void testGracePeriodCompletion_succeedsOnDelayedResponse() throws Exception {
        Job mockJob = mock(Job.class);
        ArgumentCaptor<kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit>>
                callbackCaptor =
                ArgumentCaptor.forClass(kotlin.jvm.functions.Function1.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), callbackCaptor.capture())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 1. Click preference
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);
        kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit> callback =
                callbackCaptor.getValue();

        java.lang.reflect.Field handlerField =
                NetworkSelectSettings.class.getDeclaredField("mHandler");
        handlerField.setAccessible(true);
        Handler handler = (Handler) handlerField.get(mNetworkSelectSettings);

        // 2. Post EVENT_MANUAL_NETWORK_SELECT_DONE = 1 success -> Enters Grace Period (schedules
        // timeout)
        Message msg = handler.obtainMessage(1);
        msg.obj = true;
        handler.handleMessage(msg);

        // Verify UI remains connecting
        verify(mockPref, times(1)).setSummary(anyInt());
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isTrue();

        // 3. Simulate delayed registration success (during grace period)
        callback.invoke(true);

        // Process registration outcome message
        Message reportMsg = handler.obtainMessage(3); // EVENT_REGISTRATION_CHANGE_REPORTED = 3
        reportMsg.obj = true;
        handler.handleMessage(reportMsg);

        // EXPECTATION: UI updates to Connected, progress stops, screen enabled
        verify(mockPref).setSummary(mConnectedResId);
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isFalse();
        assertThat(mNetworkSelectSettings.mIsPreferenceScreenEnabled).isTrue();

        // 4. Force post late timeout (simulating a timeout event that was in flight)
        Message timeoutMsg = handler.obtainMessage(2);
        handler.handleMessage(timeoutMsg);

        // ASSERT: Late timeout does not overwrite success
        verify(mockPref, never()).setSummary(mCouldNotConnectResId);
    }

    @Test
    @UiThreadTest
    public void testManualSelectionFailure_failsImmediately() throws Exception {
        // 1. Stub RIL to return false
        doReturn(false).when(mTelephonyManager)
                .setNetworkSelectionModeManual(any(OperatorInfo.class), eq(true));

        // Mock the registration job
        Job mockJob = mock(Job.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), any())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 2. Click preference
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);

        // Fetch private handler
        java.lang.reflect.Field handlerField =
                NetworkSelectSettings.class.getDeclaredField("mHandler");
        handlerField.setAccessible(true);
        Handler handler = (Handler) handlerField.get(mNetworkSelectSettings);

        // 3. Post EVENT_MANUAL_NETWORK_SELECT_DONE = 1 failure (RIL returns failure)
        Message msg = handler.obtainMessage(1);
        msg.obj = false;
        handler.handleMessage(msg);

        // EXPECTATION: RIL failure cancels job and resets UI to could_not_connect immediately
        verify(mNetworkSelectRepository).launchWaitForRegistrationChange(any(), eq("12345"), any());
        verify(mockPref).setSummary(mCouldNotConnectResId);
        verify(mockJob).cancel(null);
        assertThat(mNetworkSelectSettings.mIsProgressBarVisible).isFalse();
        assertThat(mNetworkSelectSettings.mIsPreferenceScreenEnabled).isTrue();
    }

    @Test
    @UiThreadTest
    public void testOnDestroyView_clearsJobsAndTimeouts() throws Exception {
        Job mockJob = mock(Job.class);
        when(mNetworkSelectRepository.launchWaitForRegistrationChange(
                any(), eq("12345"), any())).thenReturn(mockJob);

        NetworkOperatorPreference mockPref = mock(NetworkOperatorPreference.class);
        OperatorInfo mockOperator = mock(OperatorInfo.class);
        when(mockOperator.getOperatorNumeric()).thenReturn("12345");
        when(mockPref.getOperatorInfo()).thenReturn(mockOperator);

        mNetworkSelectSettings.onCreateInitialization();
        mNetworkSelectSettings.enablePreferenceScreen(true);

        // 1. Click preference (creates job)
        mNetworkSelectSettings.onPreferenceTreeClick(mockPref);

        java.lang.reflect.Field jobField =
                NetworkSelectSettings.class.getDeclaredField("mRegistrationChangeJob");
        jobField.setAccessible(true);
        Job activeJobBefore = (Job) jobField.get(mNetworkSelectSettings);
        assertThat(activeJobBefore).isNotNull();

        // 2. Trigger onDestroyView
        mNetworkSelectSettings.onDestroyView();

        // EXPECTATION: job cancelled, reference nulled, timeout cleared
        verify(mockJob).cancel(null);
        Job activeJobAfter = (Job) jobField.get(mNetworkSelectSettings);
        assertThat(activeJobAfter).isNull();
    }
}
