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
import android.app.privatecompute.AuditLogDataQuery;
import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccAuditException;
import android.app.privatecompute.PccSandboxManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.OutcomeReceiver;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.android.settings.R;
import com.android.settingslib.utils.ThreadUtils;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/**
 * Combined ViewModel and Model for the Private Compute Core (PCC) Audit Log dashboard and log
 * viewer.
 *
 * <p>Exposes observable LiveData for audit logs, log database metadata, and logging status. Handles
 * background operations for querying and exporting audit logs via the {@link
 * PccSandboxManagerWrapper}.
 */
public class PccDashboardViewModel extends AndroidViewModel {
    private static final String TAG = "PccDashboardViewModel";
    private static final long STATUS_MESSAGE_RESET_DELAY_MS = 2000L;

    private final PccSandboxManagerWrapper mSandboxManagerWrapper;

    private final MutableLiveData<Integer> mAuditModeStatusLiveData = new MutableLiveData<>();
    private final MutableLiveData<List<AuditLogDataEntry>> mAuditLogsLiveData =
            new MutableLiveData<>();
    private final MutableLiveData<String> mStatusMessageLiveData = new MutableLiveData<>();
    private final MutableLiveData<AuditLogMetadata> mAuditLogMetadataLiveData =
            new MutableLiveData<>();
    private final MutableLiveData<Boolean> mDownloadButtonEnabledLiveData =
            new MutableLiveData<>(true);
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final Runnable mResetStatusRunnable = () -> mStatusMessageLiveData.setValue(null);
    private volatile boolean mIsCleared = false;

    public PccDashboardViewModel(
            @NonNull Application application, @NonNull PccSandboxManagerWrapper wrapper) {
        super(application);
        mSandboxManagerWrapper = wrapper;
        fetchAuditModeStatus();
    }

    /** Factory class to create instances of {@link PccDashboardViewModel}. */
    public static class Factory extends ViewModelProvider.AndroidViewModelFactory {
        private final Application mApplication;
        private final PccSandboxManagerWrapper mWrapper;

        public Factory(
                @NonNull Application application, @NonNull PccSandboxManagerWrapper wrapper) {
            super(application);
            mApplication = application;
            mWrapper = wrapper;
        }

        @SuppressWarnings("unchecked")
        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass.isAssignableFrom(PccDashboardViewModel.class)) {
                return (T) new PccDashboardViewModel(mApplication, mWrapper);
            }
            throw new IllegalArgumentException("Unknown ViewModel class");
        }
    }

    private void fetchAuditModeStatus() {
        mSandboxManagerWrapper.getAuditModeStatus(
                ThreadUtils.getBackgroundExecutor(),
                status -> mAuditModeStatusLiveData.postValue(status));
        refreshMetadata();
    }

    @NonNull
    public LiveData<Integer> getAuditModeStatusLiveData() {
        return mAuditModeStatusLiveData;
    }

    public boolean isLoggingEnabled() {
        return getAuditModeStatus() != PccSandboxManager.STATUS_OFF;
    }

    /** Gets the current logging status from the LiveData. */
    public @PccSandboxManager.AuditStatus int getAuditModeStatus() {
        Integer status = mAuditModeStatusLiveData.getValue();
        return status != null ? status : PccSandboxManager.STATUS_OFF;
    }

    @NonNull
    public LiveData<List<AuditLogDataEntry>> getAuditLogsLiveData() {
        return mAuditLogsLiveData;
    }

    @NonNull
    public LiveData<String> getStatusMessageLiveData() {
        return mStatusMessageLiveData;
    }

    @NonNull
    public LiveData<AuditLogMetadata> getAuditLogMetadataLiveData() {
        return mAuditLogMetadataLiveData;
    }

    @NonNull
    public LiveData<Boolean> getDownloadButtonEnabledLiveData() {
        return mDownloadButtonEnabledLiveData;
    }

    /** Triggers a refresh of the audit logs. */
    public void refreshAuditLogs() {
        AuditLogDataQuery query = new AuditLogDataQuery.Builder().build();
        mSandboxManagerWrapper.getAuditLogData(
                query,
                getApplication().getMainExecutor(),
                new OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>() {
                    @Override
                    public void onResult(@NonNull List<AuditLogDataEntry> result) {
                        mAuditLogsLiveData.setValue(result);
                    }

                    @Override
                    public void onError(@NonNull PccAuditException error) {
                        postStatusMessage(R.string.pcc_audit_log_load_failed_msg);
                        Log.e(TAG, "getAuditLogData onError", error);
                    }
                });
    }

    /** Triggers a refresh of the audit logs metadata. */
    public void refreshMetadata() {
        mSandboxManagerWrapper.getAuditLogMetadata(
                getApplication().getMainExecutor(),
                new OutcomeReceiver<AuditLogMetadata, PccAuditException>() {
                    @Override
                    public void onResult(@NonNull AuditLogMetadata result) {
                        mAuditLogMetadataLiveData.setValue(result);
                    }

                    @Override
                    public void onError(@NonNull PccAuditException error) {
                        postStatusMessage(R.string.pcc_audit_log_metadata_failed_msg);
                        Log.e(TAG, "getAuditLogMetadata onError", error);
                    }
                });
    }

    /** Sets the audit logging status in the PCC sandbox. */
    public void setAuditModeStatus(int status) {
        mSandboxManagerWrapper.setAuditModeStatus(
                status,
                getApplication().getMainExecutor(),
                new OutcomeReceiver<Void, PccAuditException>() {
                    @Override
                    public void onResult(@Nullable Void result) {
                        mAuditModeStatusLiveData.setValue(status);
                    }

                    @Override
                    public void onError(@NonNull PccAuditException error) {
                        postStatusMessage(R.string.pcc_audit_log_status_failed_msg);
                        Log.e(TAG, "setAuditModeStatus onError", error);
                    }
                });
    }

    /** Checks if there are audit logs available based on the metadata database size. */
    public boolean hasLogs() {
        return mAuditLogMetadataLiveData.getValue() != null
                && mAuditLogMetadataLiveData.getValue().getDatabaseSizeBytes() > 0;
    }

    /** Clears all recorded audit logs in the PCC sandbox. */
    public void clearLogs() {
        mSandboxManagerWrapper.clearAuditLogs(
                getApplication().getMainExecutor(),
                new OutcomeReceiver<Void, PccAuditException>() {
                    @Override
                    public void onResult(@Nullable Void result) {
                        mAuditLogsLiveData.setValue(Collections.emptyList());
                        mAuditLogMetadataLiveData.setValue(null);
                        Log.d(TAG, "clearAuditLogs success");
                    }

                    @Override
                    public void onError(@NonNull PccAuditException error) {
                        postStatusMessage(R.string.pcc_audit_log_clear_failed_msg);
                        Log.e(TAG, "clearAuditLogs onError", error);
                    }
                });
    }

    /** Exports and downloads the audit logs to the selected target URI. */
    public void downloadLogs(@NonNull Uri targetUri) {
        mDownloadButtonEnabledLiveData.setValue(false);
        mStatusMessageLiveData.setValue(
                getApplication().getString(R.string.pcc_audit_log_downloading_msg));

        var unused =
                ThreadUtils.postOnBackgroundThread(
                        () -> {
                            File tempFile = null;
                            ParcelFileDescriptor pfd = null;
                            try {
                                tempFile =
                                        File.createTempFile(
                                                "pcc_audit_logs",
                                                ".json",
                                                getApplication().getCacheDir());
                                pfd =
                                        ParcelFileDescriptor.open(
                                                tempFile,
                                                ParcelFileDescriptor.MODE_WRITE_ONLY
                                                        | ParcelFileDescriptor.MODE_CREATE
                                                        | ParcelFileDescriptor.MODE_TRUNCATE);

                                File cacheFile = tempFile;
                                mSandboxManagerWrapper.exportAuditLogData(
                                        pfd,
                                        ThreadUtils.getBackgroundExecutor(),
                                        new ExportOutcomeReceiver(
                                                this, getApplication(), pfd, targetUri, cacheFile));
                            } catch (Exception e) {
                                Log.e(TAG, "Failed to export audit logs", e);
                                if (pfd != null) {
                                    try {
                                        pfd.close();
                                    } catch (IOException ioException) {
                                        Log.e(TAG, "Failed to close PFD on failure", ioException);
                                    }
                                }
                                if (tempFile != null) {
                                    tempFile.delete();
                                }
                                mDownloadButtonEnabledLiveData.postValue(true);
                                postStatusMessage(R.string.pcc_audit_log_download_failed_msg);
                            }
                        });
    }

    void postStatusMessage(int messageResId) {
        String message = getApplication().getString(messageResId);
        mStatusMessageLiveData.postValue(message);
        resetStatusMessage();
    }

    private void resetStatusMessage() {
        if (mIsCleared) {
            return;
        }
        mMainHandler.removeCallbacks(mResetStatusRunnable);
        mMainHandler.postDelayed(mResetStatusRunnable, STATUS_MESSAGE_RESET_DELAY_MS);
    }

    /** Clears the status message immediately. */
    public void clearStatusMessage() {
        mMainHandler.removeCallbacks(mResetStatusRunnable);
        mStatusMessageLiveData.setValue(null);
    }

    @Override
    protected void onCleared() {
        mIsCleared = true;
        mMainHandler.removeCallbacks(mResetStatusRunnable);
    }

    private static class ExportOutcomeReceiver implements OutcomeReceiver<Void, PccAuditException> {
        private final WeakReference<PccDashboardViewModel> mViewModelRef;
        private final Application mApplication;
        private final ParcelFileDescriptor mPfd;
        private final Uri mTargetUri;
        private final File mCacheFile;

        ExportOutcomeReceiver(
                PccDashboardViewModel viewModel,
                Application application,
                ParcelFileDescriptor pfd,
                Uri targetUri,
                File cacheFile) {
            mViewModelRef = new WeakReference<>(viewModel);
            mApplication = application;
            mPfd = pfd;
            mTargetUri = targetUri;
            mCacheFile = cacheFile;
        }

        @Override
        public void onResult(@Nullable Void result) {
            try (ParcelFileDescriptor pfd = mPfd) {
                try (OutputStream out =
                        mApplication.getContentResolver().openOutputStream(mTargetUri)) {
                    if (out == null) {
                        throw new IOException("Failed to open output stream (returned null)");
                    }
                    Files.copy(mCacheFile.toPath(), out);
                    postStatusMessage(R.string.pcc_audit_log_downloaded_msg);
                } catch (Exception e) {
                    Log.e(TAG, "Failed to copy logs to target Uri", e);
                    deleteTargetUri();
                    postStatusMessage(R.string.pcc_audit_log_copy_failed_msg);
                }
            } catch (IOException e) {
                Log.e(TAG, "Failed to close PFD", e);
            } finally {
                mCacheFile.delete();
                setDownloadButtonEnabled(true);
            }
        }

        @Override
        public void onError(@NonNull PccAuditException error) {
            try (ParcelFileDescriptor pfd = mPfd) {
                Log.e(TAG, "exportAuditLogData onError", error);
                deleteTargetUri();
                postStatusMessage(R.string.pcc_audit_log_download_failed_msg);
            } catch (IOException e) {
                Log.e(TAG, "Failed to close PFD", e);
            } finally {
                mCacheFile.delete();
                setDownloadButtonEnabled(true);
            }
        }

        private void deleteTargetUri() {
            if (mApplication != null && mTargetUri != null) {
                try {
                    DocumentsContract.deleteDocument(mApplication.getContentResolver(), mTargetUri);
                } catch (Exception e) {
                    try {
                        mApplication.getContentResolver().delete(mTargetUri, null, null);
                    } catch (Exception fallbackEx) {
                        Log.e(TAG, "Failed to delete Uri", fallbackEx);
                    }
                }
            }
        }

        private void postStatusMessage(int messageResId) {
            PccDashboardViewModel viewModel = mViewModelRef.get();
            if (viewModel != null) {
                viewModel.postStatusMessage(messageResId);
            }
        }

        private void setDownloadButtonEnabled(boolean enabled) {
            PccDashboardViewModel viewModel = mViewModelRef.get();
            if (viewModel != null) {
                viewModel.mDownloadButtonEnabledLiveData.postValue(enabled);
            }
        }
    }
}
