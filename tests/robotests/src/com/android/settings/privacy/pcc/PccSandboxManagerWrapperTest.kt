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

@file:Suppress("UNCHECKED_CAST")

package com.android.settings.privacy.pcc

import android.app.privatecompute.AuditLogDataEntry
import android.app.privatecompute.AuditLogDataQuery
import android.app.privatecompute.AuditLogMetadata
import android.app.privatecompute.PccAuditException
import android.app.privatecompute.PccSandboxManager
import android.content.Context
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.Executor
import java.util.function.Consumer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PccSandboxManagerWrapperTest {

    @Mock private lateinit var context: Context

    @Mock private lateinit var pccSandboxManager: PccSandboxManager

    private lateinit var wrapper: PccSandboxManagerWrapper
    private lateinit var closeable: AutoCloseable
    private val executor = Executor { command -> command.run() }

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        whenever(context.getSystemService(PccSandboxManager::class.java))
            .thenReturn(pccSandboxManager)
        wrapper = PccSandboxManagerWrapper(context)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun constructor_serviceUnavailable_shouldSetNullManager() {
        whenever(context.getSystemService(PccSandboxManager::class.java)).thenReturn(null)
        val wrapper = PccSandboxManagerWrapper(context)

        val callback = mock(Consumer::class.java) as Consumer<Int>
        wrapper.getAuditModeStatus(executor, callback)
        verify(callback).accept(PccSandboxManager.STATUS_LIMITED)
    }

    @Test
    fun constructor_serviceThrowsException_shouldHandleGracefully() {
        whenever(context.getSystemService(PccSandboxManager::class.java))
            .thenThrow(RuntimeException("Service crash"))
        val wrapper = PccSandboxManagerWrapper(context)

        val callback = mock(Consumer::class.java) as Consumer<Int>
        wrapper.getAuditModeStatus(executor, callback)
        verify(callback).accept(PccSandboxManager.STATUS_LIMITED)

        val logs = org.robolectric.shadows.ShadowLog.getLogsForTag(TAG)
        assertThat(logs.any { it.msg.contains("PccSandboxManager service not accessible") })
            .isTrue()
    }

    @Test
    fun getAuditModeStatus_shouldReturnStatus() {
        whenever(pccSandboxManager.auditModeStatus).thenReturn(PccSandboxManager.STATUS_ALL)

        val callback = mock(Consumer::class.java) as Consumer<Int>
        wrapper.getAuditModeStatus(executor, callback)

        verify(callback).accept(PccSandboxManager.STATUS_ALL)
    }

    @Test
    fun getAuditModeStatus_onException_shouldReturnDefaultStatus() {
        whenever(pccSandboxManager.auditModeStatus).thenThrow(RuntimeException())

        val callback = mock(Consumer::class.java) as Consumer<Int>
        wrapper.getAuditModeStatus(executor, callback)

        verify(callback).accept(PccSandboxManager.STATUS_LIMITED)
    }

    @Test
    fun setAuditModeStatus_shouldDelegateToManager() {
        val callback =
            mock(OutcomeReceiver::class.java) as OutcomeReceiver<Void?, PccAuditException>

        wrapper.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED, executor, callback)

        verify(pccSandboxManager)
            .setAuditModeStatus(eq(PccSandboxManager.STATUS_LIMITED), eq(executor), eq(callback))
    }

    @Test
    fun setAuditModeStatus_onException_shouldCallOnError() {
        verifyUnknownError<Void?>({
            doThrow(RuntimeException("Test Exception"))
                .`when`(pccSandboxManager)
                .setAuditModeStatus(anyInt(), any(), any())
        }) { callback ->
            wrapper.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED, executor, callback)
        }
    }

    @Test
    fun setAuditModeStatus_nullManager_shouldCallOnErrorWithUnavailable() {
        verifyUnavailableError<Void?> { nullWrapper, callback ->
            nullWrapper.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED, executor, callback)
        }
    }

    @Test
    fun clearAuditLogs_shouldDelegateToManager() {
        val callback =
            mock(OutcomeReceiver::class.java) as OutcomeReceiver<Void?, PccAuditException>

        wrapper.clearAuditLogs(executor, callback)

        verify(pccSandboxManager).clearAuditLogs(eq(executor), eq(callback))
    }

    @Test
    fun clearAuditLogs_onException_shouldCallOnError() {
        verifyUnknownError<Void?>({
            doThrow(RuntimeException("Test Exception"))
                .`when`(pccSandboxManager)
                .clearAuditLogs(any(), any())
        }) { callback ->
            wrapper.clearAuditLogs(executor, callback)
        }
    }

    @Test
    fun clearAuditLogs_nullManager_shouldCallOnErrorWithUnavailable() {
        verifyUnavailableError<Void?> { nullWrapper, callback ->
            nullWrapper.clearAuditLogs(executor, callback)
        }
    }

    @Test
    fun exportAuditLogData_shouldDelegateToManager() {
        val pfd = mock(ParcelFileDescriptor::class.java)
        val callback =
            mock(OutcomeReceiver::class.java) as OutcomeReceiver<Void?, PccAuditException>

        wrapper.exportAuditLogData(pfd, executor, callback)

        verify(pccSandboxManager).exportAuditLogData(eq(pfd), eq(executor), eq(callback))
    }

    @Test
    fun exportAuditLogData_onException_shouldCallOnError() {
        val pfd = mock(ParcelFileDescriptor::class.java)
        verifyUnknownError<Void?>({
            doThrow(RuntimeException("Test Exception"))
                .`when`(pccSandboxManager)
                .exportAuditLogData(any(), any(), any())
        }) { callback ->
            wrapper.exportAuditLogData(pfd, executor, callback)
        }
    }

    @Test
    fun exportAuditLogData_nullManager_shouldCallOnErrorWithUnavailable() {
        val pfd = mock(ParcelFileDescriptor::class.java)
        verifyUnavailableError<Void?> { nullWrapper, callback ->
            nullWrapper.exportAuditLogData(pfd, executor, callback)
        }
    }

    @Test
    fun getAuditLogMetadata_shouldDelegateToManager() {
        val callback =
            mock(OutcomeReceiver::class.java)
                as OutcomeReceiver<AuditLogMetadata, PccAuditException>

        wrapper.getAuditLogMetadata(executor, callback)

        verify(pccSandboxManager).getAuditLogMetadata(eq(executor), eq(callback))
    }

    @Test
    fun getAuditLogMetadata_onException_shouldCallOnError() {
        verifyUnknownError<AuditLogMetadata>({
            doThrow(RuntimeException("Test Exception"))
                .`when`(pccSandboxManager)
                .getAuditLogMetadata(any(), any())
        }) { callback ->
            wrapper.getAuditLogMetadata(executor, callback)
        }
    }

    @Test
    fun getAuditLogMetadata_nullManager_shouldCallOnErrorWithUnavailable() {
        verifyUnavailableError<AuditLogMetadata> { nullWrapper, callback ->
            nullWrapper.getAuditLogMetadata(executor, callback)
        }
    }

    @Test
    fun getAuditLogData_shouldDelegateToManager() {
        val query = mock(AuditLogDataQuery::class.java)
        val callback =
            mock(OutcomeReceiver::class.java)
                as OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>

        wrapper.getAuditLogData(query, executor, callback)

        verify(pccSandboxManager).getAuditLogData(eq(query), eq(executor), eq(callback))
    }

    @Test
    fun getAuditLogData_onException_shouldCallOnError() {
        val query = mock(AuditLogDataQuery::class.java)
        verifyUnknownError<List<AuditLogDataEntry>>({
            doThrow(RuntimeException("Test Exception"))
                .`when`(pccSandboxManager)
                .getAuditLogData(any(), any(), any())
        }) { callback ->
            wrapper.getAuditLogData(query, executor, callback)
        }
    }

    @Test
    fun getAuditLogData_nullManager_shouldCallOnErrorWithUnavailable() {
        val query = mock(AuditLogDataQuery::class.java)
        verifyUnavailableError<List<AuditLogDataEntry>> { nullWrapper, callback ->
            nullWrapper.getAuditLogData(query, executor, callback)
        }
    }

    @Test
    fun registerAuditModeStatusListener_shouldDelegateToManager() {
        val listener = mock(Consumer::class.java) as Consumer<Int>

        wrapper.registerAuditModeStatusListener(executor, listener)

        verify(pccSandboxManager).registerAuditModeStatusListener(eq(executor), eq(listener))
    }

    @Test
    fun unregisterAuditModeStatusListener_shouldDelegateToManager() {
        val listener = mock(Consumer::class.java) as Consumer<Int>

        wrapper.unregisterAuditModeStatusListener(listener)

        verify(pccSandboxManager).unregisterAuditModeStatusListener(eq(listener))
    }

    @Test
    fun registerAuditModeStatusListener_nullManager_shouldLogError() {
        whenever(context.getSystemService(PccSandboxManager::class.java)).thenReturn(null)
        val nullWrapper = PccSandboxManagerWrapper(context)
        val listener = mock(Consumer::class.java) as Consumer<Int>

        nullWrapper.registerAuditModeStatusListener(executor, listener)

        val logs = org.robolectric.shadows.ShadowLog.getLogsForTag(TAG)
        assertThat(logs.any { it.msg.contains("PccSandboxManager is unavailable") }).isTrue()
    }

    @Test
    fun registerAuditModeStatusListener_onException_shouldLogError() {
        whenever(pccSandboxManager.registerAuditModeStatusListener(any(), any()))
            .thenThrow(RuntimeException())
        val listener = mock(Consumer::class.java) as Consumer<Int>

        wrapper.registerAuditModeStatusListener(executor, listener)

        val logs = org.robolectric.shadows.ShadowLog.getLogsForTag(TAG)
        assertThat(logs.any { it.msg.contains("Failed to register audit mode status listener") })
            .isTrue()
    }

    @Test
    fun unregisterAuditModeStatusListener_nullManager_shouldLogError() {
        whenever(context.getSystemService(PccSandboxManager::class.java)).thenReturn(null)
        val nullWrapper = PccSandboxManagerWrapper(context)
        val listener = mock(Consumer::class.java) as Consumer<Int>

        nullWrapper.unregisterAuditModeStatusListener(listener)

        val logs = org.robolectric.shadows.ShadowLog.getLogsForTag(TAG)
        assertThat(logs.any { it.msg.contains("PccSandboxManager is unavailable") }).isTrue()
    }

    @Test
    fun unregisterAuditModeStatusListener_onException_shouldLogError() {
        whenever(pccSandboxManager.unregisterAuditModeStatusListener(any()))
            .thenThrow(RuntimeException())
        val listener = mock(Consumer::class.java) as Consumer<Int>

        wrapper.unregisterAuditModeStatusListener(listener)

        val logs = org.robolectric.shadows.ShadowLog.getLogsForTag(TAG)
        assertThat(logs.any { it.msg.contains("Failed to unregister audit mode status listener") })
            .isTrue()
    }

    private fun <T> verifyUnknownError(
        stubbing: () -> Unit,
        operation: (OutcomeReceiver<T, PccAuditException>) -> Unit,
    ) {
        val callback = mock(OutcomeReceiver::class.java) as OutcomeReceiver<T, PccAuditException>
        stubbing()
        operation(callback)
        val captor = ArgumentCaptor.forClass(PccAuditException::class.java)
        verify(callback).onError(captor.capture())
        assertThat(captor.value.errorCode).isEqualTo(PccAuditException.ERROR_UNKNOWN)
    }

    private fun <T> verifyUnavailableError(
        operation: (PccSandboxManagerWrapper, OutcomeReceiver<T, PccAuditException>) -> Unit
    ) {
        whenever(context.getSystemService(PccSandboxManager::class.java)).thenReturn(null)
        val nullWrapper = PccSandboxManagerWrapper(context)
        val callback = mock(OutcomeReceiver::class.java) as OutcomeReceiver<T, PccAuditException>
        operation(nullWrapper, callback)
        val captor = ArgumentCaptor.forClass(PccAuditException::class.java)
        verify(callback).onError(captor.capture())
        assertThat(captor.value.errorCode).isEqualTo(PccAuditException.ERROR_UNAVAILABLE)
    }

    companion object {
        private const val TAG = "PccSandboxManagerWrapper"
    }
}
