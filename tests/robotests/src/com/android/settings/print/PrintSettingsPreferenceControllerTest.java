/*
 * Copyright (C) 2018 The Android Open Source Project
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

package com.android.settings.print;

import static androidx.lifecycle.Lifecycle.Event.ON_START;
import static androidx.lifecycle.Lifecycle.Event.ON_STOP;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;
import static com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE;
import static com.android.settings.print.PrintSettingPreferenceController.KEY_DEVICE_DASHBOARD_PRINT;
import static com.android.settings.print.PrintSettingPreferenceController.KEY_PRINTING_SETTINGS;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.UserManager;
import android.print.PrintJob;
import android.print.PrintJobId;
import android.print.PrintJobInfo;
import android.print.PrintManager;
import android.printservice.PrintServiceInfo;

import androidx.lifecycle.LifecycleOwner;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.testutils.shadow.ShadowDesktopSettingsUtils;
import com.android.settings.testutils.shadow.ShadowThreadUtils;
import com.android.settingslib.RestrictedPreference;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.utils.StringUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowThreadUtils.class, ShadowDesktopSettingsUtils.class})
public class PrintSettingsPreferenceControllerTest {

    @Mock
    private PrintManager mPrintManager;
    @Mock
    private UserManager mUserManager;
    @Mock
    private RestrictedPreference mPreference;
    @Mock
    private PackageManager mPackageManager;

    private Context mContext;
    private PrintSettingPreferenceController mController;
    private LifecycleOwner mLifecycleOwner;
    private Lifecycle mLifecycle;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getSystemService(Context.USER_SERVICE)).thenReturn(mUserManager);
        mPreference = spy(new RestrictedPreference(mContext));
        mController = new PrintSettingPreferenceController(mContext, KEY_PRINTING_SETTINGS);
        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = new Lifecycle(mLifecycleOwner);
        ReflectionHelpers.setField(mController, "mPrintManager", mPrintManager);
        ReflectionHelpers.setField(mController, "mPackageManager", mPackageManager);
        ReflectionHelpers.setField(mController, "mPreference", mPreference);
        mLifecycle.addObserver(mController);
    }

    @Test
    public void onStartStop_shouldRegisterPrintStateListener() {
        mLifecycle.handleLifecycleEvent(ON_START);
        mLifecycle.handleLifecycleEvent(ON_STOP);

        verify(mPrintManager).addPrintJobStateChangeListener(mController);
        verify(mPrintManager).removePrintJobStateChangeListener(mController);
    }

    @Test
    public void onStartStop_printManagerIsNull_doNothing() {
        ReflectionHelpers.setField(mController, "mPrintManager", null);

        mLifecycle.handleLifecycleEvent(ON_START);
        mLifecycle.handleLifecycleEvent(ON_STOP);

        verify(mPrintManager, never()).addPrintJobStateChangeListener(mController);
        verify(mPrintManager, never()).removePrintJobStateChangeListener(mController);
    }

    @Test
    public void updateState_hasActiveJob_shouldSetSummaryToNumberOfJobs() {
        final List<PrintJob> printJobs = new ArrayList<>();
        final PrintJob job = mock(PrintJob.class, Mockito.RETURNS_DEEP_STUBS);
        printJobs.add(job);
        when(job.getInfo().getState()).thenReturn(PrintJobInfo.STATE_STARTED);
        when(mPrintManager.getPrintJobs()).thenReturn(printJobs);

        mController.onStart();

        assertThat(mPreference.getSummary())
                .isEqualTo(StringUtil.getIcuPluralsString(mContext, 1,
                        R.string.print_jobs_summary));
    }

    @Test
    public void onPrintJobStateChanged_shouldUpdateSummaryAsynchronously() {
        final List<PrintJob> printJobs = new ArrayList<>();
        when(mPrintManager.getPrintJobs()).thenReturn(printJobs);

        // Initial state: no jobs
        mController.onStart();

        // Mock a new job appearing
        final PrintJob job = mock(PrintJob.class, Mockito.RETURNS_DEEP_STUBS);
        printJobs.add(job);
        when(job.getInfo().getState()).thenReturn(PrintJobInfo.STATE_STARTED);

        // Trigger the listener
        mController.onPrintJobStateChanged(mock(PrintJobId.class));

        // Verify the summary was updated with the new data
        verify(mPreference, atLeastOnce()).setSummary(StringUtil.getIcuPluralsString(mContext, 1,
                R.string.print_jobs_summary));
    }

    @Test
    public void updateState_shouldSetSummaryToNumberOfPrintServices() {
        final List<PrintServiceInfo> printServices = new ArrayList<>();
        final PrintServiceInfo service = mock(PrintServiceInfo.class);
        printServices.add(service);
        printServices.add(service);

        // 2 services
        when(mPrintManager.getPrintServices(PrintManager.ENABLED_SERVICES))
                .thenReturn(printServices);

        mController.onStart();

        assertThat(mPreference.getSummary())
                .isEqualTo(StringUtil.getIcuPluralsString(mContext, 2,
                        R.string.print_settings_summary));

        // No service
        printServices.clear();
        mController.onStart();

        assertThat(mPreference.getSummary())
                .isEqualTo(mContext.getString(R.string.print_settings_summary_no_service));
    }

    @Test
    public void onStop_shouldClearCache() {
        final List<PrintJob> printJobs = new ArrayList<>();
        when(mPrintManager.getPrintJobs()).thenReturn(printJobs);
        final List<PrintServiceInfo> printServices = new ArrayList<>();
        when(mPrintManager.getPrintServices(PrintManager.ENABLED_SERVICES))
                .thenReturn(printServices);

        mController.onStart();

        assertThat((Object) ReflectionHelpers.getField(mController, "mPrintJobs")).isNotNull();
        assertThat((Object) ReflectionHelpers.getField(mController, "mPrintServices")).isNotNull();

        mController.onStop();

        assertThat((Object) ReflectionHelpers.getField(mController, "mPrintJobs")).isNull();
        assertThat((Object) ReflectionHelpers.getField(mController, "mPrintServices")).isNull();
    }

    @Test
    public void updateState_shouldCheckRestriction() {
        mController.updateState(mPreference);
        verify(mPreference).checkRestrictionAndSetDisabled(UserManager.DISALLOW_PRINTING);
    }

    @Test
    public void getAvailabilityStatus_hasFeature_returnsAvailable() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING))
                .thenReturn(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_noFeature_returnsUnsupported() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING))
                .thenReturn(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }

    @Test
    public void getAvailabilityStatus_printManagerIsNull_returnsUnsupported() {
        ReflectionHelpers.setField(mController, "mPrintManager", null);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING))
                .thenReturn(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }

    @Test
    public void getAvailabilityStatus_connectedDevice_movePrintingTrue_returnsUnavailable() {
        mController = new PrintSettingPreferenceController(mContext, KEY_PRINTING_SETTINGS);
        ReflectionHelpers.setField(mController, "mPackageManager", mPackageManager);
        ReflectionHelpers.setField(mController, "mPrintManager", mPrintManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)).thenReturn(true);
        ShadowDesktopSettingsUtils.setShouldMovePrint(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_connectedDevice_movePrintingFalse_returnsAvailable() {
        mController = new PrintSettingPreferenceController(mContext, KEY_PRINTING_SETTINGS);
        ReflectionHelpers.setField(mController, "mPackageManager", mPackageManager);
        ReflectionHelpers.setField(mController, "mPrintManager", mPrintManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)).thenReturn(true);
        ShadowDesktopSettingsUtils.setShouldMovePrint(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_deviceDashboard_movePrintingTrue_returnsAvailable() {
        mController = new PrintSettingPreferenceController(mContext, KEY_DEVICE_DASHBOARD_PRINT);
        ReflectionHelpers.setField(mController, "mPackageManager", mPackageManager);
        ReflectionHelpers.setField(mController, "mPrintManager", mPrintManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)).thenReturn(true);
        ShadowDesktopSettingsUtils.setShouldMovePrint(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_deviceDashboard_movePrintingFalse_returnsUnavailable() {
        mController = new PrintSettingPreferenceController(mContext, KEY_DEVICE_DASHBOARD_PRINT);
        ReflectionHelpers.setField(mController, "mPackageManager", mPackageManager);
        ReflectionHelpers.setField(mController, "mPrintManager", mPrintManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)).thenReturn(true);
        ShadowDesktopSettingsUtils.setShouldMovePrint(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void init_validFragmentContext_initializesManagers() {
        DashboardFragment fragment = mock(DashboardFragment.class);
        when(fragment.getContext()).thenReturn(mContext);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        PrintManager printManagerService = mock(PrintManager.class);
        when(printManagerService.getGlobalPrintManagerForUser(anyInt())).thenReturn(mPrintManager);
        when(mContext.getSystemService(Context.PRINT_SERVICE)).thenReturn(printManagerService);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)).thenReturn(true);

        PrintSettingPreferenceController controller =
                new PrintSettingPreferenceController(mContext, KEY_PRINTING_SETTINGS);
        controller.init(fragment);

        assertThat(controller.getAvailabilityStatus()).isNotEqualTo(UNSUPPORTED_ON_DEVICE);
    }

    @Test
    public void init_nullFragmentContext_doesNotCrash() {
        DashboardFragment fragment = mock(DashboardFragment.class);
        when(fragment.getContext()).thenReturn(null);

        PrintSettingPreferenceController controller =
                new PrintSettingPreferenceController(mContext, KEY_PRINTING_SETTINGS);
        controller.init(fragment);

        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }
}
