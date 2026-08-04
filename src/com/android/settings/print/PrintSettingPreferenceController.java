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

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.UserManager;
import android.print.PrintJob;
import android.print.PrintJobId;
import android.print.PrintJobInfo;
import android.print.PrintManager;
import android.printservice.PrintServiceInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.utils.DesktopSettingsUtils;
import com.android.settingslib.RestrictedPreference;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;
import com.android.settingslib.utils.StringUtil;
import com.android.settingslib.utils.ThreadUtils;

import java.util.List;

/**
 * {@link BasePreferenceController} for Print settings.
 */
public class PrintSettingPreferenceController extends BasePreferenceController implements
        LifecycleObserver, OnStart, OnStop, PrintManager.PrintJobStateChangeListener {

    public static final String KEY_PRINTING_SETTINGS = "connected_device_printing";
    public static final String KEY_CONNECTED_DEVICE_PRINTING_DESKTOP =
            "connected_device_printing_desktop";
    public static final String KEY_DEVICE_DASHBOARD_PRINT = "device_dashboard_print";

    private @Nullable PackageManager mPackageManager;
    private @Nullable PrintManager mPrintManager;

    private @Nullable Preference mPreference;
    private @Nullable List<PrintJob> mPrintJobs;
    private @Nullable List<PrintServiceInfo> mPrintServices;

    public PrintSettingPreferenceController(@NonNull Context context,
            @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    /**
     * Initializes the controller with the host fragment context.
     *
     * @param fragment Host {@link DashboardFragment} for this controller.
     */
    public void init(DashboardFragment fragment) {
        Context context = fragment.getContext();
        if (context == null) {
            return;
        }
        mPackageManager = context.getPackageManager();
        mPrintManager = ((PrintManager) context.getSystemService(Context.PRINT_SERVICE))
                .getGlobalPrintManagerForUser(context.getUserId());
    }

    @Override
    public int getAvailabilityStatus() {
        if (mPackageManager == null || mPrintManager == null) {
            return UNSUPPORTED_ON_DEVICE;
        }

        boolean hasFeature = mPackageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING);
        if (!hasFeature) {
            return UNSUPPORTED_ON_DEVICE;
        }

        boolean movePrinting = DesktopSettingsUtils
                .shouldMovePrintSettingsToDeviceAccessories(mContext);

        if (getPreferenceKey().equals(KEY_PRINTING_SETTINGS)
                || getPreferenceKey().equals(KEY_CONNECTED_DEVICE_PRINTING_DESKTOP)) {
            return movePrinting ? CONDITIONALLY_UNAVAILABLE : AVAILABLE;
        } else if (getPreferenceKey().equals(KEY_DEVICE_DASHBOARD_PRINT)) {
            return movePrinting ? AVAILABLE : CONDITIONALLY_UNAVAILABLE;
        }

        return AVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
    }

    @Override
    public void onStart() {
        if (mPrintManager != null) {
            mPrintManager.addPrintJobStateChangeListener(this);
            updatePrintJobs();
        }
    }

    @Override
    public void onStop() {
        if (mPrintManager != null) {
            mPrintManager.removePrintJobStateChangeListener(this);
        }
        mPrintJobs = null;
        mPrintServices = null;
    }

    @Override
    public void onPrintJobStateChanged(PrintJobId printJobId) {
        updatePrintJobs();
    }

    private void updatePrintJobs() {
        if (mPreference == null || mPrintManager == null) {
            return;
        }
        updateState(mPreference);
        ThreadUtils.postOnBackgroundThread(
                () -> {
                    final List<PrintJob> printJobs = mPrintManager.getPrintJobs();
                    final List<PrintServiceInfo> printServices =
                            mPrintManager.getPrintServices(PrintManager.ENABLED_SERVICES);
                    ThreadUtils.postOnMainThread(
                            () -> {
                                mPrintJobs = printJobs;
                                mPrintServices = printServices;
                                if (mPreference != null) {
                                    updateState(mPreference);
                                }
                            });
                });
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        ((RestrictedPreference) preference).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_PRINTING);
    }

    @Override
    public CharSequence getSummary() {
        if (mPrintJobs == null) {
            return "";
        }

        int numActivePrintJobs = 0;
        for (PrintJob job : mPrintJobs) {
            if (shouldShowToUser(job.getInfo())) {
                numActivePrintJobs++;
            }
        }

        if (numActivePrintJobs > 0) {
            return StringUtil.getIcuPluralsString(mContext, numActivePrintJobs,
                    R.string.print_jobs_summary);
        } else {
            if (mPrintServices == null || mPrintServices.isEmpty()) {
                return mContext.getText(R.string.print_settings_summary_no_service);
            } else {
                return StringUtil.getIcuPluralsString(mContext, mPrintServices.size(),
                        R.string.print_settings_summary);
            }
        }
    }

    /**
     * Should the print job the shown to the user in the settings app.
     *
     * @param printJob The print job in question.
     * @return true iff the print job should be shown.
     */
    static boolean shouldShowToUser(PrintJobInfo printJob) {
        switch (printJob.getState()) {
            case PrintJobInfo.STATE_QUEUED:
            case PrintJobInfo.STATE_STARTED:
            case PrintJobInfo.STATE_BLOCKED:
            case PrintJobInfo.STATE_FAILED: {
                return true;
            }
        }
        return false;
    }
}
