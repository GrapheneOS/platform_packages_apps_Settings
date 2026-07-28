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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.privatecompute.AuditLogDataEntry;
import android.app.privatecompute.AuditLogDataQuery;
import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccAuditException;
import android.app.privatecompute.PccSandboxManager;
import android.content.Context;
import android.os.OutcomeReceiver;
import android.os.ParcelFileDescriptor;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
public class PccSandboxManagerWrapperTest {

    @Mock private Context mContext;
    @Mock private PccSandboxManager mPccSandboxManager;
    private PccSandboxManagerWrapper mWrapper;
    private final Executor mExecutor = Runnable::run;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        when(mContext.getSystemService(PccSandboxManager.class)).thenReturn(mPccSandboxManager);
        mWrapper = new PccSandboxManagerWrapper(mContext);
    }

    @Test
    public void constructor_serviceUnavailable_shouldSetNullManager() {
        when(mContext.getSystemService(PccSandboxManager.class)).thenReturn(null);
        PccSandboxManagerWrapper wrapper = new PccSandboxManagerWrapper(mContext);

        Consumer<Integer> callback = mock(Consumer.class);
        wrapper.getAuditModeStatus(mExecutor, callback);
        verify(callback).accept(PccSandboxManager.STATUS_LIMITED);
    }

    @Test
    public void constructor_serviceThrowsException_shouldHandleGracefully() {
        when(mContext.getSystemService(PccSandboxManager.class)).thenThrow(new RuntimeException());
        PccSandboxManagerWrapper wrapper = new PccSandboxManagerWrapper(mContext);

        Consumer<Integer> callback = mock(Consumer.class);
        wrapper.getAuditModeStatus(mExecutor, callback);
        verify(callback).accept(PccSandboxManager.STATUS_LIMITED);
    }

    @Test
    public void getAuditModeStatus_shouldReturnStatus() {
        when(mPccSandboxManager.getAuditModeStatus()).thenReturn(PccSandboxManager.STATUS_ALL);

        Consumer<Integer> callback = mock(Consumer.class);
        mWrapper.getAuditModeStatus(mExecutor, callback);

        verify(callback).accept(PccSandboxManager.STATUS_ALL);
    }

    @Test
    public void getAuditModeStatus_onException_shouldReturnDefaultStatus() {
        when(mPccSandboxManager.getAuditModeStatus()).thenThrow(new RuntimeException());

        Consumer<Integer> callback = mock(Consumer.class);
        mWrapper.getAuditModeStatus(mExecutor, callback);

        verify(callback).accept(PccSandboxManager.STATUS_LIMITED);
    }

    @Test
    public void setAuditModeStatus_shouldDelegateToManager() {
        OutcomeReceiver<Void, PccAuditException> callback = mock(OutcomeReceiver.class);

        mWrapper.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED, mExecutor, callback);

        verify(mPccSandboxManager)
                .setAuditModeStatus(
                        eq(PccSandboxManager.STATUS_LIMITED), eq(mExecutor), eq(callback));
    }

    @Test
    public void setAuditModeStatus_onException_shouldCallOnError() {
        OutcomeReceiver<Void, PccAuditException> callback = mock(OutcomeReceiver.class);
        doThrow(new RuntimeException("Test Exception"))
                .when(mPccSandboxManager)
                .setAuditModeStatus(anyInt(), any(), any());

        mWrapper.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED, mExecutor, callback);

        ArgumentCaptor<PccAuditException> captor = ArgumentCaptor.forClass(PccAuditException.class);
        verify(callback).onError(captor.capture());
        assertThat(captor.getValue().getErrorCode()).isEqualTo(PccAuditException.ERROR_UNKNOWN);
    }

    @Test
    public void clearAuditLogs_shouldDelegateToManager() {
        OutcomeReceiver<Void, PccAuditException> callback = mock(OutcomeReceiver.class);

        mWrapper.clearAuditLogs(mExecutor, callback);

        verify(mPccSandboxManager).clearAuditLogs(eq(mExecutor), eq(callback));
    }

    @Test
    public void exportAuditLogData_shouldDelegateToManager() {
        ParcelFileDescriptor pfd = mock(ParcelFileDescriptor.class);
        OutcomeReceiver<Void, PccAuditException> callback = mock(OutcomeReceiver.class);

        mWrapper.exportAuditLogData(pfd, mExecutor, callback);

        verify(mPccSandboxManager).exportAuditLogData(eq(pfd), eq(mExecutor), eq(callback));
    }

    @Test
    public void getAuditLogMetadata_shouldDelegateToManager() {
        OutcomeReceiver<AuditLogMetadata, PccAuditException> callback = mock(OutcomeReceiver.class);

        mWrapper.getAuditLogMetadata(mExecutor, callback);

        verify(mPccSandboxManager).getAuditLogMetadata(eq(mExecutor), eq(callback));
    }

    @Test
    public void getAuditLogData_shouldDelegateToManager() {
        AuditLogDataQuery query = mock(AuditLogDataQuery.class);
        OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException> callback =
                mock(OutcomeReceiver.class);

        mWrapper.getAuditLogData(query, mExecutor, callback);

        verify(mPccSandboxManager).getAuditLogData(eq(query), eq(mExecutor), eq(callback));
    }
}
