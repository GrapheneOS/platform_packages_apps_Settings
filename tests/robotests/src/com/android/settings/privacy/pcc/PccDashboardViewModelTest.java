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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import android.app.Application;
import android.app.privatecompute.AuditLogDataEntry;
import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccAuditException;
import android.app.privatecompute.PccSandboxManager;
import android.net.Uri;
import android.os.OutcomeReceiver;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
public class PccDashboardViewModelTest {

    private Application mApplication;
    private PccDashboardViewModel mViewModel;
    private AutoCloseable mCloseable;

    @Mock private PccSandboxManagerWrapper mSandboxManagerWrapper;
    @Mock private AuditLogMetadata mMetadata;
    @Captor private ArgumentCaptor<OutcomeReceiver<Void, PccAuditException>> mOutcomeReceiverCaptor;

    @Captor
    private ArgumentCaptor<OutcomeReceiver<AuditLogMetadata, PccAuditException>>
            mMetadataReceiverCaptor;

    @Mock private List<AuditLogDataEntry> mMockLogs;

    @Captor
    private ArgumentCaptor<OutcomeReceiver<List<AuditLogDataEntry>, PccAuditException>>
            mLogsReceiverCaptor;

    @Before
    public void setUp() {
        mCloseable = MockitoAnnotations.openMocks(this);
        mApplication = ApplicationProvider.getApplicationContext();
        doAnswer(
                        invocation -> {
                            Consumer<Integer> callback = invocation.getArgument(1);
                            callback.accept(PccSandboxManager.STATUS_OFF);
                            return null;
                        })
                .when(mSandboxManagerWrapper)
                .getAuditModeStatus(any(), any());
        mViewModel =
                new PccDashboardViewModelImpl.Factory(mApplication, mSandboxManagerWrapper)
                        .create(PccDashboardViewModelImpl.class);
        ShadowLooper.idleMainLooper();
    }

    @After
    public void tearDown() throws Exception {
        mCloseable.close();
    }

    @Test
    public void initialStatus_shouldDefaultToOff() {
        assertThat(mViewModel.getAuditModeStatus()).isEqualTo(PccSandboxManager.STATUS_OFF);
        assertThat(mViewModel.isLoggingEnabled()).isFalse();
    }

    @Test
    public void setAuditModeStatus_shouldCallWrapperAndPostValueOnResult() {
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);

        verify(mSandboxManagerWrapper)
                .setAuditModeStatus(
                        eq(PccSandboxManager.STATUS_LIMITED),
                        any(),
                        mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor.getValue().onResult(null);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getAuditModeStatus()).isEqualTo(PccSandboxManager.STATUS_LIMITED);
        assertThat(mViewModel.isLoggingEnabled()).isTrue();
    }

    @Test
    public void setAuditModeStatus_onFailure_shouldNotPostValue() {
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);

        verify(mSandboxManagerWrapper)
                .setAuditModeStatus(
                        eq(PccSandboxManager.STATUS_LIMITED),
                        any(),
                        mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor
                .getValue()
                .onError(
                        new PccAuditException(
                                PccAuditException.ERROR_UNKNOWN, "Unspecified error"));
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getAuditModeStatus()).isEqualTo(PccSandboxManager.STATUS_OFF);
        assertThat(mViewModel.isLoggingEnabled()).isFalse();
        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_status_failed_msg));
    }

    @Test
    public void initialLogs_shouldHaveLogsBasedOnMetadata() {
        assertThat(mViewModel.hasLogs()).isFalse();

        Mockito.clearInvocations(mSandboxManagerWrapper);
        mViewModel.refreshMetadata();
        verify(mSandboxManagerWrapper)
                .getAuditLogMetadata(any(), mMetadataReceiverCaptor.capture());

        AuditLogMetadata metadata =
                new AuditLogMetadata.Builder()
                        .setLastAuditTimestampMillis(123456789L)
                        .setDatabaseSizeBytes(100L)
                        .build();
        mMetadataReceiverCaptor.getValue().onResult(metadata);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.hasLogs()).isTrue();
    }

    @Test
    public void clearLogs_shouldClearAuditLogs() {
        mViewModel.clearLogs();

        verify(mSandboxManagerWrapper, Mockito.times(1))
                .clearAuditLogs(any(), mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor.getValue().onResult(null);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getAuditLogsLiveData().getValue()).isEmpty();
        assertThat(mViewModel.hasLogs()).isFalse();
    }

    @Test
    public void clearLogs_onError_shouldShowFailedStatusMessage() {
        mViewModel.clearLogs();

        verify(mSandboxManagerWrapper, Mockito.times(1))
                .clearAuditLogs(any(), mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor
                .getValue()
                .onError(new PccAuditException(PccAuditException.ERROR_UNKNOWN, "Clear failed"));
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_clear_failed_msg));
    }

    @Test
    public void downloadLogs_shouldShowDownloadingThenDownloadedThenNull() throws Exception {
        Uri dummyUri = Uri.fromFile(new File(mApplication.getCacheDir(), "dummy.txt"));

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isTrue();
        mViewModel.downloadLogs(dummyUri);

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isFalse();
        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_downloading_msg));

        verify(mSandboxManagerWrapper)
                .exportAuditLogData(any(), any(), mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor.getValue().onResult(null);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isTrue();
        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_downloaded_msg));

        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        assertThat(mViewModel.getStatusMessageLiveData().getValue()).isNull();
    }

    @Test
    public void downloadLogs_onError_shouldShowFailedStatusMessage() {
        Uri dummyUri = Uri.fromFile(new File(mApplication.getCacheDir(), "dummy.txt"));

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isTrue();
        mViewModel.downloadLogs(dummyUri);

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isFalse();
        verify(mSandboxManagerWrapper)
                .exportAuditLogData(any(), any(), mOutcomeReceiverCaptor.capture());
        mOutcomeReceiverCaptor
                .getValue()
                .onError(new PccAuditException(PccAuditException.ERROR_UNKNOWN, "Export failed"));
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getDownloadButtonEnabledLiveData().getValue()).isTrue();
        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_download_failed_msg));

        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        assertThat(mViewModel.getStatusMessageLiveData().getValue()).isNull();
    }

    @Test
    public void refreshMetadata_onResult_shouldPostValue() {
        Mockito.clearInvocations(mSandboxManagerWrapper);
        mViewModel.refreshMetadata();

        verify(mSandboxManagerWrapper)
                .getAuditLogMetadata(any(), mMetadataReceiverCaptor.capture());
        mMetadataReceiverCaptor.getValue().onResult(mMetadata);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getAuditLogMetadataLiveData().getValue()).isEqualTo(mMetadata);
    }

    @Test
    public void refreshMetadata_onError_shouldShowFailedStatusMessage() {
        Mockito.clearInvocations(mSandboxManagerWrapper);
        mViewModel.refreshMetadata();

        verify(mSandboxManagerWrapper)
                .getAuditLogMetadata(any(), mMetadataReceiverCaptor.capture());
        mMetadataReceiverCaptor
                .getValue()
                .onError(new PccAuditException(PccAuditException.ERROR_UNKNOWN, "Metadata failed"));
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_metadata_failed_msg));
    }

    @Test
    public void refreshAuditLogs_onResult_shouldPostValue() {
        mViewModel.refreshAuditLogs();

        verify(mSandboxManagerWrapper).getAuditLogData(any(), any(), mLogsReceiverCaptor.capture());
        mLogsReceiverCaptor.getValue().onResult(mMockLogs);
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getAuditLogsLiveData().getValue()).isEqualTo(mMockLogs);
    }

    @Test
    public void refreshAuditLogs_onError_shouldShowFailedStatusMessage() {
        mViewModel.refreshAuditLogs();

        verify(mSandboxManagerWrapper).getAuditLogData(any(), any(), mLogsReceiverCaptor.capture());
        mLogsReceiverCaptor
                .getValue()
                .onError(new PccAuditException(PccAuditException.ERROR_UNKNOWN, "Logs failed"));
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.getStatusMessageLiveData().getValue())
                .isEqualTo(mApplication.getString(R.string.pcc_audit_log_load_failed_msg));
    }

    @Test
    public void clearStatusMessage_shouldClearStatusMessageImmediately() {
        mViewModel.downloadLogs(Mockito.mock(Uri.class));
        assertThat(mViewModel.getStatusMessageLiveData().getValue()).isNotNull();
        mViewModel.clearStatusMessage();
        assertThat(mViewModel.getStatusMessageLiveData().getValue()).isNull();
    }

    @Test
    public void viewModelCreation_shouldFetchAuditModeStatusAndRefreshMetadata() {
        PccSandboxManagerWrapper localSandboxWrapper = Mockito.mock(PccSandboxManagerWrapper.class);

        doAnswer(
                invocation -> {
                    Consumer<Integer> callback = invocation.getArgument(1);
                    callback.accept(PccSandboxManager.STATUS_ALL);
                    return null;
                })
                .when(localSandboxWrapper)
                .getAuditModeStatus(any(), any());

        PccDashboardViewModel localViewModel =
                new PccDashboardViewModelImpl.Factory(mApplication, localSandboxWrapper)
                        .create(PccDashboardViewModelImpl.class);
        ShadowLooper.idleMainLooper();

        verify(localSandboxWrapper).getAuditModeStatus(any(), any());
        assertThat(localViewModel.getAuditModeStatus()).isEqualTo(PccSandboxManager.STATUS_ALL);
        assertThat(localViewModel.isLoggingEnabled()).isTrue();
        verify(localSandboxWrapper).getAuditLogMetadata(any(), any());
    }
}
