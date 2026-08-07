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

import android.app.Application
import android.app.privatecompute.AuditLogDataEntry
import android.app.privatecompute.AuditLogDataQuery
import android.app.privatecompute.AuditLogMetadata
import android.app.privatecompute.PccAuditException
import android.app.privatecompute.PccSandboxManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.android.settings.R
import com.android.settingslib.utils.ThreadUtils
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.nio.file.Files
import java.util.function.Consumer

/** Kotlin implementation of [PccDashboardViewModel]. */
open class PccDashboardViewModelKotlinImpl(
    application: Application,
    private val sandboxManagerWrapper: PccSandboxManagerWrapper,
) : AndroidViewModel(application), PccDashboardViewModel {

    private val _auditModeStatusLiveData = MutableLiveData<Int>()
    override val auditModeStatusLiveData: LiveData<Int>
        get() = _auditModeStatusLiveData

    private val _auditLogsLiveData = MutableLiveData<List<AuditLogDataEntry>>()
    override val auditLogsLiveData: LiveData<List<AuditLogDataEntry>>
        get() = _auditLogsLiveData

    private val _statusMessageLiveData = MutableLiveData<String?>()
    override val statusMessageLiveData: LiveData<String?>
        get() = _statusMessageLiveData

    private val _auditLogMetadataLiveData = MutableLiveData<AuditLogMetadata?>()
    override val auditLogMetadataLiveData: LiveData<AuditLogMetadata?>
        get() = _auditLogMetadataLiveData

    private val _downloadButtonEnabledLiveData = MutableLiveData<Boolean>(true)
    override val downloadButtonEnabledLiveData: LiveData<Boolean>
        get() = _downloadButtonEnabledLiveData

    private val mainHandler = Handler(Looper.getMainLooper())
    private val resetStatusRunnable = Runnable { _statusMessageLiveData.setValue(null) }
    private val auditModeStatusListener =
        Consumer<Int> { status -> _auditModeStatusLiveData.postValue(status) }

    @Volatile private var isCleared = false

    init {
        sandboxManagerWrapper.registerAuditModeStatusListener(
            getApplication<Application>().mainExecutor,
            auditModeStatusListener,
        )
        fetchAuditModeStatus()
    }

    private fun fetchAuditModeStatus() {
        sandboxManagerWrapper.getAuditModeStatus(ThreadUtils.getBackgroundExecutor()) { status ->
            _auditModeStatusLiveData.postValue(status)
        }
        refreshMetadata()
    }

    override val isLoggingEnabled: Boolean
        get() = auditModeStatus != PccSandboxManager.STATUS_OFF

    override val auditModeStatus: Int
        @PccSandboxManager.AuditStatus
        get() = _auditModeStatusLiveData.value ?: PccSandboxManager.STATUS_OFF

    /** Triggers a refresh of the audit logs. */
    override fun refreshAuditLogs() {
        val query =
            AuditLogDataQuery.Builder()
                .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                .build()
        sandboxManagerWrapper.getAuditLogData(
            query,
            getApplication<Application>().mainExecutor,
            object : OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException> {
                override fun onResult(result: List<AuditLogDataEntry>) {
                    _auditLogsLiveData.value = result
                }

                override fun onError(error: PccAuditException) {
                    postStatusMessage(R.string.pcc_audit_log_load_failed_msg)
                    Log.e(TAG, "getAuditLogData onError", error)
                }
            },
        )
    }

    /** Triggers a refresh of the audit logs metadata. */
    override fun refreshMetadata() {
        sandboxManagerWrapper.getAuditLogMetadata(
            getApplication<Application>().mainExecutor,
            object : OutcomeReceiver<AuditLogMetadata, PccAuditException> {
                override fun onResult(result: AuditLogMetadata) {
                    _auditLogMetadataLiveData.value = result
                }

                override fun onError(error: PccAuditException) {
                    postStatusMessage(R.string.pcc_audit_log_metadata_failed_msg)
                    Log.e(TAG, "getAuditLogMetadata onError", error)
                }
            },
        )
    }

    /** Sets the audit logging status in the PCC sandbox. */
    override fun setAuditModeStatus(status: Int) {
        sandboxManagerWrapper.setAuditModeStatus(
            status,
            getApplication<Application>().mainExecutor,
            object : OutcomeReceiver<Void?, PccAuditException> {
                override fun onResult(result: Void?) {
                    _auditModeStatusLiveData.value = status
                    refreshMetadata()
                }

                override fun onError(error: PccAuditException) {
                    postStatusMessage(R.string.pcc_audit_log_status_failed_msg)
                    Log.e(TAG, "setAuditModeStatus onError", error)
                }
            },
        )
    }

    /** Checks if there are audit logs available based on the metadata database size. */
    override fun hasLogs(): Boolean {
        val metadata = _auditLogMetadataLiveData.value
        return metadata != null &&
            metadata.databaseSizeBytes > 0 &&
            metadata.lastAuditTimestampMillis > 0
    }

    /** Clears all recorded audit logs in the PCC sandbox. */
    override fun clearLogs() {
        sandboxManagerWrapper.clearAuditLogs(
            getApplication<Application>().mainExecutor,
            object : OutcomeReceiver<Void?, PccAuditException> {
                override fun onResult(result: Void?) {
                    refreshMetadata()
                    refreshAuditLogs()
                    postStatusMessage(R.string.pcc_audit_log_cleared_msg)
                    Log.d(TAG, "clearAuditLogs success")
                }

                override fun onError(error: PccAuditException) {
                    postStatusMessage(R.string.pcc_audit_log_clear_failed_msg)
                    Log.e(TAG, "clearAuditLogs onError", error)
                }
            },
        )
    }

    /** Exports and downloads the audit logs to the selected target URI. */
    override fun downloadLogs(targetUri: Uri) {
        _downloadButtonEnabledLiveData.value = false
        _statusMessageLiveData.value =
            getApplication<Application>().getString(R.string.pcc_audit_log_downloading_msg)

        ThreadUtils.postOnBackgroundThread {
            var tempFile: File? = null
            var pfd: ParcelFileDescriptor? = null
            try {
                tempFile =
                    File.createTempFile(
                        TEMP_FILE_PREFIX,
                        ".json",
                        getApplication<Application>().cacheDir,
                    )
                pfd =
                    ParcelFileDescriptor.open(
                        tempFile,
                        ParcelFileDescriptor.MODE_WRITE_ONLY or
                            ParcelFileDescriptor.MODE_CREATE or
                            ParcelFileDescriptor.MODE_TRUNCATE,
                    )

                val cacheFile = tempFile
                sandboxManagerWrapper.exportAuditLogData(
                    pfd,
                    ThreadUtils.getBackgroundExecutor(),
                    ExportOutcomeReceiver(this, getApplication(), pfd, targetUri, cacheFile),
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to export audit logs", e)
                pfd?.let {
                    try {
                        it.close()
                    } catch (ioException: IOException) {
                        Log.e(TAG, "Failed to close PFD on failure", ioException)
                    }
                }
                tempFile?.delete()
                _downloadButtonEnabledLiveData.postValue(true)
                postStatusMessage(R.string.pcc_audit_log_download_failed_msg)
            }
        }
    }

    open fun postStatusMessage(messageResId: Int) {
        val message = getApplication<Application>().getString(messageResId)
        _statusMessageLiveData.postValue(message)
        resetStatusMessage()
    }

    private fun resetStatusMessage() {
        if (isCleared) {
            return
        }
        mainHandler.removeCallbacks(resetStatusRunnable)
        mainHandler.postDelayed(resetStatusRunnable, STATUS_MESSAGE_RESET_DELAY_MS)
    }

    /** Clears the status message immediately. */
    override fun clearStatusMessage() {
        mainHandler.removeCallbacks(resetStatusRunnable)
        _statusMessageLiveData.value = null
    }

    override fun onCleared() {
        isCleared = true
        mainHandler.removeCallbacks(resetStatusRunnable)
        sandboxManagerWrapper.unregisterAuditModeStatusListener(auditModeStatusListener)
    }

    private class ExportOutcomeReceiver(
        viewModel: PccDashboardViewModelKotlinImpl,
        private val application: Application,
        private val pfd: ParcelFileDescriptor,
        private val targetUri: Uri,
        private val cacheFile: File,
    ) : OutcomeReceiver<Void?, PccAuditException> {

        private val viewModelRef = WeakReference(viewModel)

        override fun onResult(result: Void?) {
            try {
                pfd.use {
                    application.contentResolver.openOutputStream(targetUri).use { out ->
                        if (out == null) {
                            throw IOException("Failed to open output stream (returned null)")
                        }
                        Files.copy(cacheFile.toPath(), out)
                        postStatusMessage(R.string.pcc_audit_log_downloaded_msg)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to copy logs to target Uri", e)
                deleteTargetUri()
                postStatusMessage(R.string.pcc_audit_log_copy_failed_msg)
            } finally {
                cacheFile.delete()
                setDownloadButtonEnabled(true)
            }
        }

        override fun onError(error: PccAuditException) {
            try {
                pfd.use {
                    Log.e(TAG, "exportAuditLogData onError", error)
                    deleteTargetUri()
                    postStatusMessage(R.string.pcc_audit_log_download_failed_msg)
                }
            } catch (e: IOException) {
                Log.e(TAG, "Failed to close PFD", e)
            } finally {
                cacheFile.delete()
                setDownloadButtonEnabled(true)
            }
        }

        private fun deleteTargetUri() {
            try {
                DocumentsContract.deleteDocument(application.contentResolver, targetUri)
            } catch (e: Exception) {
                try {
                    application.contentResolver.delete(targetUri, null, null)
                } catch (fallbackEx: Exception) {
                    Log.e(TAG, "Failed to delete Uri", fallbackEx)
                }
            }
        }

        private fun postStatusMessage(messageResId: Int) {
            viewModelRef.get()?.postStatusMessage(messageResId)
        }

        private fun setDownloadButtonEnabled(enabled: Boolean) {
            viewModelRef.get()?._downloadButtonEnabledLiveData?.postValue(enabled)
        }
    }

    /** Factory class to create instances of [PccDashboardViewModelKotlinImpl]. */
    class Factory(
        private val application: Application,
        private val wrapper: PccSandboxManagerWrapper,
    ) : ViewModelProvider.AndroidViewModelFactory(application) {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(PccDashboardViewModelKotlinImpl::class.java)) {
                return PccDashboardViewModelKotlinImpl(application, wrapper) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }

    companion object {
        private const val TAG = "PccDashboardViewModelKotlinImpl"
        private const val STATUS_MESSAGE_RESET_DELAY_MS = 2000L
        const val TEMP_FILE_PREFIX = "pcc_audit_logs"
    }
}
