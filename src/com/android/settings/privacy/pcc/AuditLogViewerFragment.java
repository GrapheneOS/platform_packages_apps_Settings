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

package com.android.settings.privacy.pcc;

import android.app.Application;
import android.app.privatecompute.AuditLogDataEntry;
import android.app.settings.SettingsEnums;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;

import java.util.List;

/**
 * Fragment displaying the full list of PCC audit logs using a single combined Preference per entry
 * containing vertical rows for each field.
 */
public class AuditLogViewerFragment extends DashboardFragment {

    private static final String TAG = "AuditLogViewerFragment";

    @VisibleForTesting PccSandboxManagerWrapper mWrapper;
    @VisibleForTesting ViewModelProvider.Factory mViewModelFactory;

    private PccDashboardViewModel mViewModel;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PCC_AUDIT_LOG_VIEWER;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.pcc_audit_log_viewer_details;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public void onCreate(@Nullable Bundle icicle) {
        super.onCreate(icicle);
        if (mViewModelFactory == null) {
            if (mWrapper == null) {
                mWrapper = new PccSandboxManagerWrapper(getContext());
            }
            mViewModelFactory =
                    new PccDashboardViewModelImpl.Factory(
                            (Application) getContext().getApplicationContext(), mWrapper);
        }
        mViewModel =
                new ViewModelProvider(this, mViewModelFactory).get(PccDashboardViewModelImpl.class);
        mViewModel.getAuditLogsLiveData().observe(this, this::refreshLogs);
        mViewModel.refreshAuditLogs();
    }

    private void refreshLogs(List<AuditLogDataEntry> logs) {
        PreferenceScreen screen = getPreferenceScreen();
        if (screen == null) {
            return;
        }
        PreferenceCategory category = screen.findPreference("pcc_log_viewer_details_category");
        if (category != null) {
            category.removeAll();
        }

        if (logs == null || logs.isEmpty()) {
            if (category != null) {
                category.setVisible(false);
            }
            return;
        }

        if (category != null) {
            category.setVisible(true);
            int index = 1;
            for (AuditLogDataEntry entry : logs) {
                AuditLogEntryPreference pref = new AuditLogEntryPreference(getPrefContext(), entry);
                pref.setKey("audit_log_entry_" + index);
                category.addPreference(pref);
                index++;
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().finishAfterTransition();
            }
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
