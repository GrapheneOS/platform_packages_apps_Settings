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

package com.android.settings.privacy.pcc

import android.app.privatecompute.AuditLogDataEntry
import android.app.privatecompute.AuditLogDataQuery
import android.app.privatecompute.AuditLogMetadata
import android.app.privatecompute.PccAuditException
import android.app.privatecompute.PccSandboxManager
import android.content.Context
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import android.util.Log
import java.util.concurrent.Executor
import java.util.function.Consumer

/**
 * Wrapper around the system [PccSandboxManager] service.
 *
 * It is used by [PccDashboardViewModel] to retrieve and modify the PCC logging status, query
 * metadata, and export audit log files for the Settings privacy dashboard.
 */
open class PccSandboxManagerWrapper(context: Context) {

    private val pccSandboxManager: PccSandboxManager? =
        try {
            context.getSystemService(PccSandboxManager::class.java)
        } catch (e: RuntimeException) {
            Log.d(TAG, "PccSandboxManager service not accessible", e)
            null
        }

    /**
     * Retrieves the current audit logging mode status asynchronously.
     *
     * @param executor The executor to run the callback.
     * @param callback The callback for status value.
     */
    open fun getAuditModeStatus(executor: Executor, callback: Consumer<Int>) {
        val manager = pccSandboxManager
        if (manager != null) {
            executor.execute {
                var status = PccSandboxManager.STATUS_LIMITED
                try {
                    status = manager.auditModeStatus
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to get audit mode status", e)
                }
                callback.accept(status)
            }
        } else {
            Log.e(TAG, "Failed to get audit mode status: PccSandboxManager is unavailable")
            executor.execute { callback.accept(PccSandboxManager.STATUS_LIMITED) }
        }
    }

    /**
     * Sets the audit logging mode status.
     *
     * @param status The target status value.
     * @param executor The executor to run the callback.
     * @param callback The callback for outcome.
     */
    open fun setAuditModeStatus(
        status: Int,
        executor: Executor,
        callback: OutcomeReceiver<Void?, PccAuditException>,
    ) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.setAuditModeStatus(status, executor, callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to set audit mode status", e)
                executor.execute {
                    callback.onError(
                        PccAuditException(
                            PccAuditException.ERROR_UNKNOWN,
                            "Failed to set status",
                            e,
                        )
                    )
                }
            }
        } else {
            Log.e(TAG, "Failed to set audit mode status: PccSandboxManager is unavailable")
            executor.execute {
                callback.onError(
                    PccAuditException(
                        PccAuditException.ERROR_UNAVAILABLE,
                        "PccSandboxManager unavailable",
                    )
                )
            }
        }
    }

    /**
     * Clears all existing audit logs from the sandbox database.
     *
     * @param executor The executor to run the callback.
     * @param callback The callback for outcome.
     */
    open fun clearAuditLogs(
        executor: Executor,
        callback: OutcomeReceiver<Void?, PccAuditException>,
    ) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.clearAuditLogs(executor, callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear audit logs", e)
                executor.execute {
                    callback.onError(
                        PccAuditException(
                            PccAuditException.ERROR_UNKNOWN,
                            "Failed to clear audit logs",
                            e,
                        )
                    )
                }
            }
        } else {
            Log.e(TAG, "Failed to clear audit logs: PccSandboxManager is unavailable")
            executor.execute {
                callback.onError(
                    PccAuditException(
                        PccAuditException.ERROR_UNAVAILABLE,
                        "PccSandboxManager unavailable",
                    )
                )
            }
        }
    }

    /**
     * Exports the audit log data as a stream to a target ParcelFileDescriptor.
     *
     * @param targetPfd The target file descriptor to write to.
     * @param executor The executor to run the callback.
     * @param callback The callback for outcome.
     */
    open fun exportAuditLogData(
        targetPfd: ParcelFileDescriptor,
        executor: Executor,
        callback: OutcomeReceiver<Void?, PccAuditException>,
    ) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.exportAuditLogData(targetPfd, executor, callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to export audit logs", e)
                executor.execute {
                    callback.onError(
                        PccAuditException(
                            PccAuditException.ERROR_UNKNOWN,
                            "Failed to export audit logs",
                            e,
                        )
                    )
                }
            }
        } else {
            Log.e(TAG, "Failed to export audit logs: PccSandboxManager is unavailable")
            executor.execute {
                callback.onError(
                    PccAuditException(
                        PccAuditException.ERROR_UNAVAILABLE,
                        "PccSandboxManager unavailable",
                    )
                )
            }
        }
    }

    /**
     * Retrieves metadata statistics about the audit logs database.
     *
     * @param executor The executor to run the callback.
     * @param callback The callback for outcome.
     */
    open fun getAuditLogMetadata(
        executor: Executor,
        callback: OutcomeReceiver<AuditLogMetadata, PccAuditException>,
    ) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.getAuditLogMetadata(executor, callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get audit log metadata", e)
                executor.execute {
                    callback.onError(
                        PccAuditException(
                            PccAuditException.ERROR_UNKNOWN,
                            "Failed to get audit log metadata",
                            e,
                        )
                    )
                }
            }
        } else {
            Log.e(TAG, "Failed to get audit log metadata: PccSandboxManager is unavailable")
            executor.execute {
                callback.onError(
                    PccAuditException(
                        PccAuditException.ERROR_UNAVAILABLE,
                        "PccSandboxManager unavailable",
                    )
                )
            }
        }
    }

    /**
     * Retrieves log entries matching the specified data query.
     *
     * @param query The query filtering the log entries.
     * @param executor The executor to run the callback.
     * @param callback The callback for outcome.
     */
    open fun getAuditLogData(
        query: AuditLogDataQuery,
        executor: Executor,
        callback: OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>,
    ) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.getAuditLogData(query, executor, callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get audit log data", e)
                executor.execute {
                    callback.onError(
                        PccAuditException(
                            PccAuditException.ERROR_UNKNOWN,
                            "Failed to get audit log data",
                            e,
                        )
                    )
                }
            }
        } else {
            Log.e(TAG, "Failed to get audit log data: PccSandboxManager is unavailable")
            executor.execute {
                callback.onError(
                    PccAuditException(
                        PccAuditException.ERROR_UNAVAILABLE,
                        "PccSandboxManager unavailable",
                    )
                )
            }
        }
    }

    /**
     * Registers a listener to be notified when the audit mode status changes.
     *
     * @param executor The executor to run the callback.
     * @param listener The listener for status value updates.
     */
    open fun registerAuditModeStatusListener(executor: Executor, listener: Consumer<Int>) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.registerAuditModeStatusListener(executor, listener)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register audit mode status listener", e)
            }
        } else {
            Log.e(TAG, "Failed to register listener: PccSandboxManager is unavailable")
        }
    }

    /**
     * Unregisters a previously registered audit mode status listener.
     *
     * @param listener The listener to unregister.
     */
    open fun unregisterAuditModeStatusListener(listener: Consumer<Int>) {
        val manager = pccSandboxManager
        if (manager != null) {
            try {
                manager.unregisterAuditModeStatusListener(listener)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unregister audit mode status listener", e)
            }
        } else {
            Log.e(TAG, "Failed to unregister listener: PccSandboxManager is unavailable")
        }
    }

    companion object {
        private const val TAG = "PccSandboxManagerWrapper"
    }
}
