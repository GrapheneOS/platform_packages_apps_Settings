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

import android.app.ActionBar;
import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccSandboxManager;
import android.app.settings.SettingsEnums;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceCategory;
import androidx.preference.TwoStatePreference;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.flags.Flags;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.widget.BannerMessagePreference;
import com.android.settingslib.widget.FooterPreference;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;

/**
 * Fragment for displaying controls for PCC (Private Compute Core) audit logs backed by
 * PccDashboardViewModel.
 */
@SearchIndexable
public class PccDashboardFragment extends DashboardFragment {

    private static final String TAG = "PccDashboardFragment";

    @VisibleForTesting
    public static final String PREF_KEY_ENABLE_TOGGLE = "pcc_audit_log_enable_toggle";

    @VisibleForTesting
    public static final String PREF_KEY_SCOPE_CATEGORY = "pcc_audit_log_scope_category";

    @VisibleForTesting
    public static final String PREF_KEY_SCOPE_LIMITED = "pcc_audit_log_scope_limited";

    @VisibleForTesting
    public static final String PREF_KEY_SCOPE_EXTENSIVE = "pcc_audit_log_scope_extensive";

    @VisibleForTesting
    public static final String PREF_KEY_DOWNLOAD_CATEGORY = "pcc_audit_log_download_category";

    @VisibleForTesting
    public static final String PREF_KEY_SUMMARY_CATEGORY = "pcc_audit_log_summary_category";

    @VisibleForTesting
    public static final String PREF_KEY_SUMMARY_ENTRY = "pcc_audit_log_summary_entry";

    @VisibleForTesting
    public static final String PREF_KEY_NO_LOGS = "pcc_log_viewer_no_logs";

    @VisibleForTesting
    public static final String PREF_KEY_BANNER = "pcc_audit_log_download_banner";
    private static final String EXPORT_FILE_NAME_FORMAT = "pcc_audit_logs_%s.json";
    private static final String TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss";
    private static final String MIME_TYPE_JSON = "application/json";

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PCC_AUDIT_LOG_VIEWER;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.pcc_audit_log_dashboard;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @VisibleForTesting ViewModelProvider.Factory mViewModelFactory;

    private PccDashboardViewModel mDashboardViewModel;
    private TwoStatePreference mTogglePref;
    private PreferenceCategory mScopeCategory;
    private SelectorWithWidgetPreference mLimitedPref;
    private SelectorWithWidgetPreference mDetailedPref;
    private PreferenceCategory mDownloadCategory;
    private PreferenceCategory mSummaryCategory;
    private BannerMessagePreference mDownloadBannerMessage;
    private FooterPreference mNoLogsPreference;

    @Override
    public void onStart() {
        super.onStart();
        requireActivity().setTitle(R.string.pcc_audit_log_dashboard_title);
    }

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);
        ActionBar ab = requireActivity().getActionBar();
        if (ab != null) {
            ab.setDisplayHomeAsUpEnabled(true);
        }

        if (mViewModelFactory == null) {
            PccSandboxManagerWrapper wrapper = new PccSandboxManagerWrapper(getContext());
            mViewModelFactory =
                    new PccDashboardViewModelImpl.Factory(
                            requireActivity().getApplication(), wrapper);
        }
        mDashboardViewModel =
                new ViewModelProvider(this, mViewModelFactory).get(PccDashboardViewModelImpl.class);

        setupPreferences();
        observeViewModel();
    }

    private void setupPreferences() {
        mTogglePref = findPreference(PREF_KEY_ENABLE_TOGGLE);
        if (mTogglePref != null) {
            mTogglePref.setOnPreferenceChangeListener(
                    (pref, newValue) -> {
                        boolean isChecked = Boolean.TRUE.equals(newValue);
                        if (!isChecked) {
                            new AlertDialog.Builder(requireContext())
                                    .setTitle(R.string.pcc_audit_log_disable_confirm_title)
                                    .setMessage(R.string.pcc_audit_log_disable_confirm_message)
                                    .setPositiveButton(
                                            R.string.pcc_audit_log_disable_confirm_positive,
                                            (dialog, which) -> {
                                                mDashboardViewModel.setAuditModeStatus(
                                                        PccSandboxManager.STATUS_OFF);
                                            })
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .show();
                            return false;
                        }
                        mDashboardViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
                        // Only update value once the state change is committed.
                        return false;
                    });
        }

        mScopeCategory = findPreference(PREF_KEY_SCOPE_CATEGORY);
        mLimitedPref = findPreference(PREF_KEY_SCOPE_LIMITED);
        mDetailedPref = findPreference(PREF_KEY_SCOPE_EXTENSIVE);
        if (mLimitedPref != null && mDetailedPref != null) {
            mLimitedPref.setOnClickListener(
                    pref -> {
                        if (mLimitedPref.isChecked()) {
                            return;
                        }
                        mDashboardViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
                    });

            mDetailedPref.setOnClickListener(
                    pref -> {
                        if (mDetailedPref.isChecked()) {
                            return;
                        }
                        showDetailedScopeConfirmationDialog();
                    });
        }

        mDownloadCategory = findPreference(PREF_KEY_DOWNLOAD_CATEGORY);
        mSummaryCategory = findPreference(PREF_KEY_SUMMARY_CATEGORY);
        mDownloadBannerMessage = findPreference(PREF_KEY_BANNER);
        mNoLogsPreference = findPreference(PREF_KEY_NO_LOGS);
        if (mDownloadBannerMessage != null) {
            mDownloadBannerMessage.setNegativeButtonText(
                    R.string.pcc_audit_log_viewer_download_button_text);
            mDownloadBannerMessage.setNegativeButtonOnClickListener(
                    v -> downloadLogsToDownloadsDirectory());
            mDownloadBannerMessage.setNegativeButtonVisible(true);

            mDownloadBannerMessage.setPositiveButtonText(
                    R.string.pcc_audit_log_dashboard_clear_menu);
            mDownloadBannerMessage.setPositiveButtonOnClickListener(
                    v -> mDashboardViewModel.clearLogs());
            mDownloadBannerMessage.setPositiveButtonVisible(true);
        }
    }

    private void showDetailedScopeConfirmationDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.pcc_audit_log_detailed_confirm_title)
                .setMessage(R.string.pcc_audit_log_detailed_confirm_message)
                .setPositiveButton(
                        R.string.pcc_audit_log_detailed_confirm_positive,
                        (dialog, which) -> {
                            mDashboardViewModel.setAuditModeStatus(PccSandboxManager.STATUS_ALL);
                        })
                .setNegativeButton(
                        android.R.string.cancel,
                        (dialog, which) -> {
                            mDashboardViewModel.setAuditModeStatus(
                                    PccSandboxManager.STATUS_LIMITED);
                        })
                .setOnCancelListener(
                        dialog -> {
                            mDashboardViewModel.setAuditModeStatus(
                                    PccSandboxManager.STATUS_LIMITED);
                        })
                .show();
    }

    private void observeViewModel() {
        mDashboardViewModel.getAuditModeStatusLiveData().observe(this, enabled -> refreshViews());
        mDashboardViewModel.getAuditLogsLiveData().observe(this, logs -> refreshViews());
        mDashboardViewModel.getAuditLogMetadataLiveData().observe(this, metadata -> refreshViews());
        mDashboardViewModel
                .getDownloadButtonEnabledLiveData()
                .observe(
                        this,
                        enabled -> {
                            if (mDownloadBannerMessage != null) {
                                mDownloadBannerMessage.setPositiveButtonEnabled(enabled);
                            }
                        });
        mDashboardViewModel
                .getStatusMessageLiveData()
                .observe(
                        this,
                        message -> {
                            if (!TextUtils.isEmpty(message)) {
                                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                                mDashboardViewModel.clearStatusMessage();
                            }
                        });
    }

    private void refreshViews() {
        if (mTogglePref != null) {
            mTogglePref.setChecked(mDashboardViewModel.isLoggingEnabled());
        }
        boolean enabled = mDashboardViewModel.isLoggingEnabled();

        if (mScopeCategory != null && mLimitedPref != null && mDetailedPref != null) {
            mScopeCategory.setVisible(enabled);
            if (enabled) {
                mLimitedPref.setEnabled(true);
                mDetailedPref.setEnabled(true);
                int scope = mDashboardViewModel.getAuditModeStatus();
                mLimitedPref.setChecked(scope == PccSandboxManager.STATUS_LIMITED);
                mDetailedPref.setChecked(scope == PccSandboxManager.STATUS_ALL);
            }
        }

        boolean hasLogs = mDashboardViewModel.hasLogs();

        if (mDownloadCategory != null) {
            mDownloadCategory.setVisible(enabled && hasLogs);
        }
        if (mSummaryCategory != null) {
            mSummaryCategory.setVisible(enabled && hasLogs);
        }
        if (mNoLogsPreference != null) {
            mNoLogsPreference.setVisible(enabled && !hasLogs);
        }

        if (enabled && hasLogs && mDownloadBannerMessage != null) {
            AuditLogMetadata metadata =
                    mDashboardViewModel.getAuditLogMetadataLiveData().getValue();
            if (metadata != null && metadata.getLastAuditTimestampMillis() > 0) {
                long lastAuditTime = metadata.getLastAuditTimestampMillis();
                Date date = Date.from(Instant.ofEpochMilli(lastAuditTime));
                String dateStr = DateFormat.getTimeFormat(getContext()).format(date);
                mDownloadBannerMessage.setSummary(
                        getString(
                                R.string.pcc_audit_log_metadata_info,
                                dateStr,
                                Formatter.formatFileSize(
                                        getContext(), metadata.getDatabaseSizeBytes())));
            } else {
                mDownloadBannerMessage.setTitle(getString(R.string.pcc_audit_log_no_entries));
                mDownloadBannerMessage.setSummary(getString(R.string.pcc_audit_log_zero_bytes));
            }
        }
    }

    /** Downloads the audit logs directly into the public Downloads directory. */
    public void downloadLogsToDownloadsDirectory() {
        String timestamp = new SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(new Date());
        String filename = String.format(EXPORT_FILE_NAME_FORMAT, timestamp);

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
        values.put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_JSON);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

        Uri uri =
                requireContext()
                        .getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);

        if (uri != null && mDashboardViewModel != null) {
            mDashboardViewModel.downloadLogs(uri);
        } else {
            if (mDownloadBannerMessage != null) {
                mDownloadBannerMessage.setPositiveButtonEnabled(true);
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            requireActivity().finishAfterTransition();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.pcc_audit_log_dashboard) {
                @Override
                protected boolean isPageSearchEnabled(Context context) {
                    return !Flags.pccKotlinMigrationEnabled()
                            && Flags.privacyDashboardPccAuditLogsEnabled()
                            && android.app.privatecompute.flags.Flags
                                    .enablePccAuditabilityUpdates();
                }
            };
}
