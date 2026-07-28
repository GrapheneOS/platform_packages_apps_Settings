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

import android.app.privatecompute.AuditLogDataEntry;
import android.app.privatecompute.AuditLogDataQuery;
import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccAuditException;
import android.app.privatecompute.PccSandboxManager;
import android.content.Context;
import android.os.OutcomeReceiver;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Wrapper around the system {@link PccSandboxManager} service.
 *
 * <p>It is used by the {@link PccDashboardViewModel} to retrieve and modify the PCC logging status,
 * query metadata, and export audit log files for the Settings privacy dashboard.
 */
public class PccSandboxManagerWrapper {
    private static final String TAG = "PccSandboxManagerWrapper";

    @Nullable private final PccSandboxManager mPccSandboxManager;

    public PccSandboxManagerWrapper(@NonNull Context context) {
        PccSandboxManager manager = null;
        try {
            manager = context.getSystemService(PccSandboxManager.class);
        } catch (RuntimeException e) {
            Log.d(TAG, "PccSandboxManager service not accessible", e);
        }
        mPccSandboxManager = manager;
    }

    /**
     * Retrieves the current audit logging mode status asynchronously.
     *
     * @param executor the executor to run the callback.
     * @param callback the callback for status value.
     */
    public void getAuditModeStatus(
            @NonNull Executor executor, @NonNull Consumer<Integer> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            executor.execute(
                    () -> {
                        int status = PccSandboxManager.STATUS_LIMITED;
                        try {
                            status = manager.getAuditModeStatus();
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to get audit mode status", e);
                        }
                        callback.accept(status);
                    });
        } else {
            Log.e(TAG, "Failed to get audit mode status: PccSandboxManager is unavailable");
            executor.execute(() -> callback.accept(PccSandboxManager.STATUS_LIMITED));
        }
    }

    /**
     * Sets the audit logging mode status.
     *
     * @param status the target status value.
     * @param executor the executor to run the callback.
     * @param callback the callback for outcome.
     */
    public void setAuditModeStatus(
            int status,
            @NonNull Executor executor,
            @NonNull OutcomeReceiver<Void, PccAuditException> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            try {
                manager.setAuditModeStatus(status, executor, callback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to set audit mode status", e);
                executor.execute(
                        () ->
                                callback.onError(
                                        new PccAuditException(
                                                PccAuditException.ERROR_UNKNOWN,
                                                "Failed to set status",
                                                e)));
            }
        } else {
            Log.e(TAG, "Failed to set audit mode status: PccSandboxManager is unavailable");

            executor.execute(
                    () ->
                            callback.onError(
                                    new PccAuditException(
                                            PccAuditException.ERROR_UNAVAILABLE,
                                            "PccSandboxManager unavailable")));
        }
    }

    /**
     * Clears all existing audit logs from the sandbox database.
     *
     * @param executor the executor to run the callback.
     * @param callback the callback for outcome.
     */
    public void clearAuditLogs(
            @NonNull Executor executor,
            @NonNull OutcomeReceiver<Void, PccAuditException> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            try {
                manager.clearAuditLogs(executor, callback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to clear audit logs", e);
                executor.execute(
                        () ->
                                callback.onError(
                                        new PccAuditException(
                                                PccAuditException.ERROR_UNKNOWN,
                                                "Failed to clear audit logs",
                                                e)));
            }
        } else {
            Log.e(TAG, "Failed to clear audit logs: PccSandboxManager is unavailable");

            executor.execute(
                    () ->
                            callback.onError(
                                    new PccAuditException(
                                            PccAuditException.ERROR_UNAVAILABLE,
                                            "PccSandboxManager unavailable")));
        }
    }

    /**
     * Exports the audit log data as a stream to a target ParcelFileDescriptor.
     *
     * @param targetPfd the target file descriptor to write to.
     * @param executor the executor to run the callback.
     * @param callback the callback for outcome.
     */
    public void exportAuditLogData(
            @NonNull ParcelFileDescriptor targetPfd,
            @NonNull Executor executor,
            @NonNull OutcomeReceiver<Void, PccAuditException> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            try {
                manager.exportAuditLogData(targetPfd, executor, callback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to export audit logs", e);
                executor.execute(
                        () ->
                                callback.onError(
                                        new PccAuditException(
                                                PccAuditException.ERROR_UNKNOWN,
                                                "Failed to export audit logs",
                                                e)));
            }
        } else {
            Log.e(TAG, "Failed to export audit logs: PccSandboxManager is unavailable");

            executor.execute(
                    () ->
                            callback.onError(
                                    new PccAuditException(
                                            PccAuditException.ERROR_UNAVAILABLE,
                                            "PccSandboxManager unavailable")));
        }
    }

    /**
     * Retrieves metadata statistics about the audit logs database.
     *
     * @param executor the executor to run the callback.
     * @param callback the callback for outcome.
     */
    public void getAuditLogMetadata(
            @NonNull Executor executor,
            @NonNull OutcomeReceiver<AuditLogMetadata, PccAuditException> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            try {
                manager.getAuditLogMetadata(executor, callback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to get audit log metadata", e);
                executor.execute(
                        () ->
                                callback.onError(
                                        new PccAuditException(
                                                PccAuditException.ERROR_UNKNOWN,
                                                "Failed to get audit log metadata",
                                                e)));
            }
        } else {
            Log.e(TAG, "Failed to get audit log metadata: PccSandboxManager is unavailable");

            executor.execute(
                    () ->
                            callback.onError(
                                    new PccAuditException(
                                            PccAuditException.ERROR_UNAVAILABLE,
                                            "PccSandboxManager unavailable")));
        }
    }

    /**
     * Retrieves log entries matching the specified data query.
     *
     * @param query the query filtering the log entries.
     * @param executor the executor to run the callback.
     * @param callback the callback for outcome.
     */
    public void getAuditLogData(
            @NonNull AuditLogDataQuery query,
            @NonNull Executor executor,
            @NonNull OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException> callback) {
        PccSandboxManager manager = mPccSandboxManager;
        if (manager != null) {
            try {
                manager.getAuditLogData(query, executor, callback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to get audit log data", e);
                executor.execute(
                        () ->
                                callback.onError(
                                        new PccAuditException(
                                                PccAuditException.ERROR_UNKNOWN,
                                                "Failed to get audit log data",
                                                e)));
            }
        } else {
            Log.e(TAG, "Failed to get audit log data: PccSandboxManager is unavailable");

            executor.execute(
                    () ->
                            callback.onError(
                                    new PccAuditException(
                                            PccAuditException.ERROR_UNAVAILABLE,
                                            "PccSandboxManager unavailable")));
        }
    }
}
