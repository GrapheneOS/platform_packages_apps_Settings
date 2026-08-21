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
import android.content.ContentResolver
import android.net.Uri
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settingslib.utils.ThreadUtils
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.Consumer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Captor
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class PccDashboardViewModelKotlinTest {

    private lateinit var application: Application
    private lateinit var viewModel: PccDashboardViewModelKotlinImpl
    private lateinit var closeable: AutoCloseable

    @Mock private lateinit var sandboxManagerWrapper: PccSandboxManagerWrapper

    @Mock private lateinit var metadata: AuditLogMetadata

    @Captor
    private lateinit var outcomeReceiverCaptor:
        ArgumentCaptor<OutcomeReceiver<Void?, PccAuditException>>

    @Captor
    private lateinit var metadataReceiverCaptor:
        ArgumentCaptor<OutcomeReceiver<AuditLogMetadata, PccAuditException>>

    @Mock private lateinit var mockLogs: List<AuditLogDataEntry>

    @Captor
    private lateinit var logsReceiverCaptor:
        ArgumentCaptor<OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>>

    @Captor private lateinit var statusListenerCaptor: ArgumentCaptor<Consumer<Int>>

    // Pre-created dummy instances to avoid NullPointerException and matcher stack issues
    private lateinit var dummyExecutor: Executor
    private lateinit var dummyConsumer: Consumer<Int>
    private lateinit var dummyOutcomeReceiver: OutcomeReceiver<Void?, PccAuditException>
    private lateinit var dummyMetadataReceiver: OutcomeReceiver<AuditLogMetadata, PccAuditException>
    private lateinit var dummyLogsReceiver:
        OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>
    private lateinit var dummyPfd: ParcelFileDescriptor
    private lateinit var dummyQuery: AuditLogDataQuery

    private fun <T : Any> captureSafe(captor: ArgumentCaptor<T>, dummy: T): T {
        var unused = captor.capture()
        return dummy
    }

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        application = ApplicationProvider.getApplicationContext()

        dummyExecutor = Executor {}
        dummyConsumer = Consumer {}
        dummyOutcomeReceiver =
            object : OutcomeReceiver<Void?, PccAuditException> {
                override fun onResult(result: Void?) {}

                override fun onError(error: PccAuditException) {}
            }
        dummyMetadataReceiver =
            object : OutcomeReceiver<AuditLogMetadata, PccAuditException> {
                override fun onResult(result: AuditLogMetadata) {}

                override fun onError(error: PccAuditException) {}
            }
        dummyLogsReceiver =
            object : OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException> {
                override fun onResult(result: List<AuditLogDataEntry>) {}

                override fun onError(error: PccAuditException) {}
            }
        dummyPfd = mock(ParcelFileDescriptor::class.java)
        dummyQuery = AuditLogDataQuery.Builder().build()

        doAnswer { invocation ->
                val callback = invocation.getArgument<Consumer<Int>>(1)
                callback.accept(PccSandboxManager.STATUS_OFF)
                null
            }
            .`when`(sandboxManagerWrapper)
            .getAuditModeStatus(any(), any())

        viewModel =
            PccDashboardViewModelKotlinImpl.Factory(application, sandboxManagerWrapper)
                .create(PccDashboardViewModelKotlinImpl::class.java)
        ShadowLooper.idleMainLooper()
        Mockito.clearInvocations(sandboxManagerWrapper)
    }

    @After
    fun tearDown() {
        if (::closeable.isInitialized) {
            closeable.close()
        }
    }

    @Test
    fun initialStatus_shouldDefaultToOff() {
        assertThat(viewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_OFF)
        assertThat(viewModel.isLoggingEnabled).isFalse()
    }

    @Test
    fun setAuditModeStatus_onResult_shouldUpdateStatusAndLoggingEnabled() {
        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)

        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_LIMITED),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_LIMITED)
        assertThat(viewModel.isLoggingEnabled).isTrue()
    }

    @Test
    fun setAuditModeStatus_all_onResult_shouldUpdateStatusAndEnableLogging() {
        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_ALL)

        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_ALL),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_ALL)
        assertThat(viewModel.isLoggingEnabled).isTrue()
    }

    @Test
    fun setAuditModeStatus_off_onResult_shouldUpdateStatusAndDisableLogging() {
        // 1. Transition from OFF to LIMITED
        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_LIMITED),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.isLoggingEnabled).isTrue()

        // 2. Transition from LIMITED to OFF
        Mockito.clearInvocations(sandboxManagerWrapper)
        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_OFF)
        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_OFF),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_OFF)
        assertThat(viewModel.isLoggingEnabled).isFalse()
    }

    @Test
    fun setAuditModeStatus_onResult_shouldRefreshMetadata() {
        val metadata = TEST_METADATA

        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)

        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_LIMITED),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))
        metadataReceiverCaptor.value.onResult(metadata)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.auditLogMetadataLiveData.value).isEqualTo(metadata)
    }

    @Test
    fun setAuditModeStatus_onFailure_shouldNotPostValue() {
        viewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)

        verify(sandboxManagerWrapper)
            .setAuditModeStatus(
                eq(PccSandboxManager.STATUS_LIMITED),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Unspecified error")
        )
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_OFF)
        assertThat(viewModel.isLoggingEnabled).isFalse()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_status_failed_msg))
        verify(sandboxManagerWrapper, Mockito.never()).getAuditLogMetadata(any(), any())
    }

    @Test
    fun initialLogs_shouldHaveLogsBasedOnMetadata() {
        assertThat(viewModel.hasLogs()).isFalse()

        viewModel.refreshMetadata()
        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))

        val metadata = TEST_METADATA
        metadataReceiverCaptor.value.onResult(metadata)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.hasLogs()).isTrue()
    }

    @Test
    fun clearLogs_shouldClearAuditLogsAndRefreshMetadata() {
        viewModel.clearLogs()

        verify(sandboxManagerWrapper, Mockito.times(1))
            .clearAuditLogs(any(), captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver))
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))

        val metadata =
            AuditLogMetadata.Builder()
                .setLastAuditTimestampMillis(0L)
                .setDatabaseSizeBytes(0L)
                .build()
        metadataReceiverCaptor.value.onResult(metadata)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.hasLogs()).isFalse()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_cleared_msg))
    }

    @Test
    fun clearLogs_onError_shouldShowFailedStatusMessage() {
        viewModel.clearLogs()

        verify(sandboxManagerWrapper, Mockito.times(1))
            .clearAuditLogs(any(), captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver))
        outcomeReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Clear failed")
        )
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_clear_failed_msg))
        verify(sandboxManagerWrapper, Mockito.never()).getAuditLogMetadata(any(), any())
        verify(sandboxManagerWrapper, Mockito.never()).getAuditLogData(any(), any(), any())
    }

    @Test
    fun clearLogs_onResult_shouldRefreshAuditLogs() {
        val emptyLogs = emptyList<AuditLogDataEntry>()

        viewModel.clearLogs()

        verify(sandboxManagerWrapper)
            .clearAuditLogs(any(), captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver))
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        verify(sandboxManagerWrapper)
            .getAuditLogData(any(), any(), captureSafe(logsReceiverCaptor, dummyLogsReceiver))
        logsReceiverCaptor.value.onResult(emptyLogs)
        ShadowLooper.idleMainLooper()
        assertThat(viewModel.auditLogsLiveData.value).isEqualTo(emptyLogs)
    }

    @Test
    fun clearLogs_success_shouldNotifyDatabaseSizeChangedAndClearStaleData() {
        val initialMetadata = TEST_METADATA
        val initialLogs = TEST_LOGS
        setupInitialLogsAndMetadata(initialMetadata, initialLogs)
        assertThat(viewModel.hasLogs()).isTrue()
        assertThat(viewModel.auditLogsLiveData.value).isEqualTo(initialLogs)

        Mockito.clearInvocations(sandboxManagerWrapper)
        viewModel.clearLogs()

        verify(sandboxManagerWrapper)
            .clearAuditLogs(any(), captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver))
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()

        val clearedMetadata =
            AuditLogMetadata.Builder()
                .setLastAuditTimestampMillis(0L)
                .setDatabaseSizeBytes(0L)
                .build()
        completeRefreshCallbacks(clearedMetadata, emptyList())

        assertThat(viewModel.hasLogs()).isFalse()
        assertThat(viewModel.auditLogsLiveData.value).isEmpty()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_cleared_msg))
    }

    @Test
    fun clearLogs_error_shouldKeepExistingDataAndNotifyFailure() {
        val initialMetadata = TEST_METADATA
        val initialLogs = TEST_LOGS
        setupInitialLogsAndMetadata(initialMetadata, initialLogs)

        Mockito.clearInvocations(sandboxManagerWrapper)
        viewModel.clearLogs()

        verify(sandboxManagerWrapper)
            .clearAuditLogs(any(), captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver))
        outcomeReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Clear failed")
        )
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.hasLogs()).isTrue()
        assertThat(viewModel.auditLogsLiveData.value).isEqualTo(initialLogs)
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_clear_failed_msg))

        verify(sandboxManagerWrapper, Mockito.never()).getAuditLogMetadata(any(), any())
        verify(sandboxManagerWrapper, Mockito.never()).getAuditLogData(any(), any(), any())
    }

    @Test
    fun downloadLogs_shouldUseBackgroundExecutorAndCreateTempFile() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))
        val pfdCaptor = ArgumentCaptor.forClass(ParcelFileDescriptor::class.java)

        viewModel.downloadLogs(dummyUri)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                captureSafe(pfdCaptor, dummyPfd),
                eq(ThreadUtils.getBackgroundExecutor()),
                any(),
            )

        assertThat(pfdCaptor.value).isNotNull()
        assertThat(pfdCaptor.value.fileDescriptor.valid()).isTrue()
    }

    @Test
    fun downloadLogs_shouldShowDownloadingThenDownloadedThenNull() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isTrue()
        viewModel.downloadLogs(dummyUri)

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isFalse()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_downloading_msg))

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                any(),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isTrue()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_downloaded_msg))

        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertThat(viewModel.statusMessageLiveData.value).isNull()
    }

    @Test
    fun downloadLogs_onError_shouldShowFailedStatusMessage() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isTrue()
        viewModel.downloadLogs(dummyUri)

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isFalse()
        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                any(),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Export failed")
        )
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.downloadButtonEnabledLiveData.value).isTrue()
        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_download_failed_msg))

        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertThat(viewModel.statusMessageLiveData.value).isNull()
    }

    @Test
    fun downloadLogs_copyFailure_shouldDeleteTargetUriAndShowCopyFailedStatusMessage() {
        val spyApplication = spy(ApplicationProvider.getApplicationContext<Application>())
        val mockContentResolver = mock(ContentResolver::class.java)
        Mockito.`when`(spyApplication.contentResolver).thenReturn(mockContentResolver)
        Mockito.`when`(mockContentResolver.openAssetFileDescriptor(any(), any(), any()))
            .thenThrow(java.io.FileNotFoundException("Test Copy Failure"))
        Mockito.`when`(
                mockContentResolver.call(any<String>(), any<String>(), anyOrNull(), anyOrNull())
            )
            .thenThrow(UnsupportedOperationException("Test fallback"))
        val localViewModel =
            PccDashboardViewModelKotlinImpl.Factory(spyApplication, sandboxManagerWrapper)
                .create(PccDashboardViewModelKotlinImpl::class.java)
        ShadowLooper.idleMainLooper()
        val dummyUri =
            Uri.parse("content://com.android.settings.privacy.pcc.testprovider/logs.json")

        localViewModel.downloadLogs(dummyUri)

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                any(),
                any(),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()
        verify(mockContentResolver).delete(eq(dummyUri), anyOrNull(), anyOrNull())
        assertThat(localViewModel.downloadButtonEnabledLiveData.value).isTrue()
        assertThat(localViewModel.statusMessageLiveData.value)
            .isEqualTo(spyApplication.getString(R.string.pcc_audit_log_copy_failed_msg))
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertThat(localViewModel.statusMessageLiveData.value).isNull()
    }

    @Test
    fun downloadLogs_tempFileCreationFailure_shouldShowFailedStatusMessage() {
        val spyApplication = spy(ApplicationProvider.getApplicationContext<Application>())
        Mockito.`when`(spyApplication.cacheDir).thenReturn(File("/non_existent_directory_for_test"))
        val localViewModel =
            PccDashboardViewModelKotlinImpl.Factory(spyApplication, sandboxManagerWrapper)
                .create(PccDashboardViewModelKotlinImpl::class.java)
        ShadowLooper.idleMainLooper()
        val dummyUri =
            Uri.parse("content://com.android.settings.privacy.pcc.testprovider/logs.json")

        localViewModel.downloadLogs(dummyUri)
        ShadowLooper.idleMainLooper()

        assertThat(localViewModel.downloadButtonEnabledLiveData.value).isTrue()
        assertThat(localViewModel.statusMessageLiveData.value)
            .isEqualTo(spyApplication.getString(R.string.pcc_audit_log_download_failed_msg))
    }

    @Test
    fun downloadLogs_onResult_shouldClosePfdAndCleanUpTempFile() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))
        val pfdCaptor = ArgumentCaptor.forClass(ParcelFileDescriptor::class.java)

        viewModel.downloadLogs(dummyUri)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                captureSafe(pfdCaptor, dummyPfd),
                eq(ThreadUtils.getBackgroundExecutor()),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )

        val capturedPfd = pfdCaptor.value
        assertThat(capturedPfd.fileDescriptor.valid()).isTrue()

        // Verify temp file exists in cache directory before callback
        val cacheFilesBefore =
            application.cacheDir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) }
        assertThat(cacheFilesBefore).isNotEmpty()

        // Trigger success callback
        outcomeReceiverCaptor.value.onResult(null)
        ShadowLooper.idleMainLooper()

        // Verify PFD is closed
        assertThat(capturedPfd.fileDescriptor.valid()).isFalse()

        // Verify temp file is deleted after callback
        val cacheFilesAfter =
            application.cacheDir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) }
        assertThat(cacheFilesAfter).isEmpty()
    }

    @Test
    fun downloadLogs_onError_shouldClosePfdAndCleanUpTempFile() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))
        val pfdCaptor = ArgumentCaptor.forClass(ParcelFileDescriptor::class.java)

        viewModel.downloadLogs(dummyUri)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                captureSafe(pfdCaptor, dummyPfd),
                eq(ThreadUtils.getBackgroundExecutor()),
                captureSafe(outcomeReceiverCaptor, dummyOutcomeReceiver),
            )

        val capturedPfd = pfdCaptor.value
        assertThat(capturedPfd.fileDescriptor.valid()).isTrue()

        // Verify temp file exists in cache directory before callback
        val cacheFilesBefore =
            application.cacheDir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) }
        assertThat(cacheFilesBefore).isNotEmpty()

        // Trigger error callback
        outcomeReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Export failed")
        )
        ShadowLooper.idleMainLooper()

        // Verify PFD is closed
        assertThat(capturedPfd.fileDescriptor.valid()).isFalse()

        // Verify temp file is deleted after callback
        val cacheFilesAfter =
            application.cacheDir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) }
        assertThat(cacheFilesAfter).isEmpty()
    }

    @Test
    fun downloadLogs_onSynchronousException_shouldClosePfdAndCleanUpTempFile() {
        val dummyUri = Uri.fromFile(File(application.cacheDir, DUMMY_FILE_NAME))
        val pfdCaptor = ArgumentCaptor.forClass(ParcelFileDescriptor::class.java)

        // Make the wrapper throw a synchronous exception
        Mockito.`when`(sandboxManagerWrapper.exportAuditLogData(any(), any(), any()))
            .thenThrow(RuntimeException("Sync export exception"))

        viewModel.downloadLogs(dummyUri)
        ShadowLooper.idleMainLooper()

        verify(sandboxManagerWrapper)
            .exportAuditLogData(
                captureSafe(pfdCaptor, dummyPfd),
                eq(ThreadUtils.getBackgroundExecutor()),
                any(),
            )

        // Verify PFD is closed
        val capturedPfd = pfdCaptor.value
        assertThat(capturedPfd.fileDescriptor.valid()).isFalse()

        // Verify temp file is cleaned up/deleted
        val cacheFilesAfter =
            application.cacheDir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) }
        assertThat(cacheFilesAfter).isEmpty()
    }

    @Test
    fun refreshMetadata_onResult_shouldPostValue() {
        viewModel.refreshMetadata()

        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))
        metadataReceiverCaptor.value.onResult(metadata)
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.auditLogMetadataLiveData.value).isEqualTo(metadata)
    }

    @Test
    fun refreshMetadata_onError_shouldShowFailedStatusMessage() {
        viewModel.refreshMetadata()

        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))
        metadataReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Metadata failed")
        )
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_metadata_failed_msg))
    }

    @Test
    fun refreshAuditLogs_onResult_shouldPostValue() {
        viewModel.refreshAuditLogs()

        verify(sandboxManagerWrapper)
            .getAuditLogData(any(), any(), captureSafe(logsReceiverCaptor, dummyLogsReceiver))
        logsReceiverCaptor.value.onResult(mockLogs)
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.auditLogsLiveData.value).isEqualTo(mockLogs)
    }

    @Test
    fun refreshAuditLogs_onError_shouldShowFailedStatusMessage() {
        viewModel.refreshAuditLogs()

        verify(sandboxManagerWrapper)
            .getAuditLogData(any(), any(), captureSafe(logsReceiverCaptor, dummyLogsReceiver))
        logsReceiverCaptor.value.onError(
            PccAuditException(PccAuditException.ERROR_UNKNOWN, "Logs failed")
        )
        ShadowLooper.idleMainLooper()

        assertThat(viewModel.statusMessageLiveData.value)
            .isEqualTo(application.getString(R.string.pcc_audit_log_load_failed_msg))
    }

    @Test
    fun clearStatusMessage_shouldClearStatusMessageImmediately() {
        viewModel.downloadLogs(mock(Uri::class.java))
        assertThat(viewModel.statusMessageLiveData.value).isNotNull()
        viewModel.clearStatusMessage()
        assertThat(viewModel.statusMessageLiveData.value).isNull()
    }

    @Test
    fun viewModelCreation_shouldRegisterAuditModeStatusListener() {
        val localSandboxWrapper = mock(PccSandboxManagerWrapper::class.java)
        PccDashboardViewModelKotlinImpl.Factory(application, localSandboxWrapper)
            .create(PccDashboardViewModelKotlinImpl::class.java)

        verify(localSandboxWrapper).registerAuditModeStatusListener(any(), any())
    }

    @Test
    fun viewModelCreation_shouldFetchAuditModeStatusAndRefreshMetadata() {
        val localSandboxWrapper = mock(PccSandboxManagerWrapper::class.java)
        doAnswer { invocation ->
                val callback = invocation.getArgument<Consumer<Int>>(1)
                callback.accept(PccSandboxManager.STATUS_ALL)
                null
            }
            .`when`(localSandboxWrapper)
            .getAuditModeStatus(any(), any())

        val localViewModel =
            PccDashboardViewModelKotlinImpl.Factory(application, localSandboxWrapper)
                .create(PccDashboardViewModelKotlinImpl::class.java)
        ShadowLooper.idleMainLooper()

        verify(localSandboxWrapper).getAuditModeStatus(any(), any())
        assertThat(localViewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_ALL)
        assertThat(localViewModel.isLoggingEnabled).isTrue()
        verify(localSandboxWrapper).getAuditLogMetadata(any(), any())
    }

    @Test
    fun onCleared_shouldUnregisterAuditModeStatusListener() {
        val onClearedMethod = ViewModel::class.java.getDeclaredMethod("onCleared")
        onClearedMethod.isAccessible = true
        onClearedMethod.invoke(viewModel)

        verify(sandboxManagerWrapper).unregisterAuditModeStatusListener(any())
    }

    @Test
    fun statusListener_onStatusChanged_shouldUpdateAuditModeStatus() {
        val localSandboxWrapper = mock(PccSandboxManagerWrapper::class.java)
        val localViewModel =
            PccDashboardViewModelKotlinImpl.Factory(application, localSandboxWrapper)
                .create(PccDashboardViewModelKotlinImpl::class.java)
        ShadowLooper.idleMainLooper()

        assertThat(localViewModel.isLoggingEnabled).isFalse()

        verify(localSandboxWrapper)
            .registerAuditModeStatusListener(
                any(),
                captureSafe(statusListenerCaptor, dummyConsumer),
            )

        statusListenerCaptor.value.accept(PccSandboxManager.STATUS_ALL)
        ShadowLooper.idleMainLooper()

        assertThat(localViewModel.auditModeStatus).isEqualTo(PccSandboxManager.STATUS_ALL)
        assertThat(localViewModel.isLoggingEnabled).isTrue()
    }

    private fun setupInitialLogsAndMetadata(
        metadata: AuditLogMetadata,
        logs: List<AuditLogDataEntry>,
    ) {
        viewModel.refreshMetadata()
        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))
        metadataReceiverCaptor.value.onResult(metadata)
        ShadowLooper.idleMainLooper()

        viewModel.refreshAuditLogs()
        verify(sandboxManagerWrapper)
            .getAuditLogData(any(), any(), captureSafe(logsReceiverCaptor, dummyLogsReceiver))
        logsReceiverCaptor.value.onResult(logs)
        ShadowLooper.idleMainLooper()
    }

    private fun completeRefreshCallbacks(
        metadata: AuditLogMetadata,
        logs: List<AuditLogDataEntry>,
    ) {
        verify(sandboxManagerWrapper)
            .getAuditLogMetadata(any(), captureSafe(metadataReceiverCaptor, dummyMetadataReceiver))
        metadataReceiverCaptor.value.onResult(metadata)

        verify(sandboxManagerWrapper)
            .getAuditLogData(any(), any(), captureSafe(logsReceiverCaptor, dummyLogsReceiver))
        logsReceiverCaptor.value.onResult(logs)
        ShadowLooper.idleMainLooper()
    }

    companion object {
        private const val DUMMY_FILE_NAME = "dummy.txt"
        private const val TEMP_FILE_PREFIX = PccDashboardViewModelKotlinImpl.TEMP_FILE_PREFIX
        private const val TEST_TIMESTAMP_MS = 123456789L
        private const val TEST_DB_SIZE_BYTES = 100L

        private val TEST_METADATA =
            AuditLogMetadata.Builder()
                .setLastAuditTimestampMillis(TEST_TIMESTAMP_MS)
                .setDatabaseSizeBytes(TEST_DB_SIZE_BYTES)
                .build()

        private val TEST_LOGS =
            listOf(AuditLogDataEntry.Builder().setAuditTimestampMillis(TEST_TIMESTAMP_MS).build())
    }
}
