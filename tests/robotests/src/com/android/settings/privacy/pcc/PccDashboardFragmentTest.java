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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.robolectric.shadows.ShadowToast.getTextOfLatestToast;

import android.app.privatecompute.AuditLogMetadata;
import android.app.privatecompute.PccAuditException;
import android.app.privatecompute.PccSandboxManager;
import android.os.OutcomeReceiver;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.TwoStatePreference;

import com.android.settings.R;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.stubbing.Answer;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowAlertDialogCompat.class)
public class PccDashboardFragmentTest {

    private static final String PREF_KEY_ENABLE_TOGGLE = "pcc_audit_log_enable_toggle";
    private static final String PREF_KEY_SCOPE_CATEGORY = "pcc_audit_log_scope_category";
    private static final String PREF_KEY_SCOPE_LIMITED = "pcc_audit_log_scope_limited";
    private static final String PREF_KEY_SCOPE_EXTENSIVE = "pcc_audit_log_scope_extensive";
    private static final String PREF_KEY_DOWNLOAD_CATEGORY = "pcc_audit_log_download_category";
    private static final String PREF_KEY_SUMMARY_CATEGORY = "pcc_audit_log_summary_category";
    private static final String PREF_KEY_NO_LOGS = "pcc_log_viewer_no_logs";

    private PccDashboardFragment mFragment;
    private FragmentActivity mActivity;
    private PccDashboardViewModel mViewModel;

    private PccSandboxManagerWrapper mSandboxManagerWrapper;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(FragmentActivity.class).setup().get();
        mActivity.setTheme(R.style.Theme_Settings);

        mSandboxManagerWrapper = mock(PccSandboxManagerWrapper.class);

        doAnswer(answerWithModeStatus(PccSandboxManager.STATUS_OFF))
                .when(mSandboxManagerWrapper)
                .getAuditModeStatus(any(), any());
        doAnswer(answerWithSuccess())
                .when(mSandboxManagerWrapper)
                .setAuditModeStatus(anyInt(), any(), any());

        mFragment = new PccDashboardFragment();
        mFragment.mViewModelFactory =
                new PccDashboardViewModelImpl.Factory(
                        mActivity.getApplication(), mSandboxManagerWrapper);
        mActivity
                .getSupportFragmentManager()
                .beginTransaction()
                .add(android.R.id.content, mFragment)
                .commitNow();

        mViewModel = new ViewModelProvider(mFragment).get(PccDashboardViewModelImpl.class);
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void preferences_shouldChangeVisibilityBasedOnLoggingEnabled() {
        PreferenceCategory scopeCategory = mFragment.findPreference(PREF_KEY_SCOPE_CATEGORY);
        PreferenceCategory downloadCategory = mFragment.findPreference(PREF_KEY_DOWNLOAD_CATEGORY);
        PreferenceCategory summaryCategory = mFragment.findPreference(PREF_KEY_SUMMARY_CATEGORY);
        Preference noLogsPref = mFragment.findPreference(PREF_KEY_NO_LOGS);
        SelectorWithWidgetPreference limitedPref = mFragment.findPreference(PREF_KEY_SCOPE_LIMITED);
        SelectorWithWidgetPreference extensivePref =
                mFragment.findPreference(PREF_KEY_SCOPE_EXTENSIVE);

        // When logging is enabled (but no logs yet)
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
        ShadowLooper.idleMainLooper();
        assertThat(scopeCategory.isVisible()).isTrue();
        assertThat(downloadCategory.isVisible()).isFalse();
        assertThat(summaryCategory.isVisible()).isFalse();
        assertThat(noLogsPref.isVisible()).isTrue();
        assertThat(limitedPref.isEnabled()).isTrue();
        assertThat(extensivePref.isEnabled()).isTrue();

        // When logging is disabled
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_OFF);
        ShadowLooper.idleMainLooper();
        assertThat(scopeCategory.isVisible()).isFalse();
        assertThat(downloadCategory.isVisible()).isFalse();
        assertThat(summaryCategory.isVisible()).isFalse();
        assertThat(noLogsPref.isVisible()).isFalse();
    }

    @Test
    public void disableToggle_shouldShowAlertDialog() {
        TwoStatePreference togglePref = mFragment.findPreference(PREF_KEY_ENABLE_TOGGLE);
        assertThat(togglePref).isNotNull();

        // Simulate user turning off the enable toggle
        togglePref.getOnPreferenceChangeListener().onPreferenceChange(togglePref, false);
        ShadowLooper.idleMainLooper();

        AlertDialog dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();

        TextView titleView = dialog.findViewById(android.R.id.title);
        if (titleView != null) {
            assertThat(titleView.getText().toString())
                    .isEqualTo(mActivity.getString(R.string.pcc_audit_log_disable_confirm_title));
        }
    }

    @Test
    public void clickExtensiveScope_shouldShowAlertDialog() {
        SelectorWithWidgetPreference limitedPref = mFragment.findPreference(PREF_KEY_SCOPE_LIMITED);
        SelectorWithWidgetPreference extensivePref =
                mFragment.findPreference(PREF_KEY_SCOPE_EXTENSIVE);

        // Ensure we start on limited scope so clicking extensive triggers dialog
        limitedPref.setChecked(true);
        extensivePref.setChecked(false);

        extensivePref.performClick();
        ShadowLooper.idleMainLooper();

        AlertDialog dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();

        TextView titleView = dialog.findViewById(android.R.id.title);
        if (titleView != null) {
            assertThat(titleView.getText().toString())
                    .isEqualTo(mActivity.getString(R.string.pcc_audit_log_detailed_confirm_title));
        }
    }

    @Test
    public void disableToggle_confirmDialog_shouldDisableLogging() {
        TwoStatePreference togglePref = mFragment.findPreference(PREF_KEY_ENABLE_TOGGLE);
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
        ShadowLooper.idleMainLooper();
        assertThat(mViewModel.isLoggingEnabled()).isTrue();

        togglePref.getOnPreferenceChangeListener().onPreferenceChange(togglePref, false);
        ShadowLooper.idleMainLooper();

        AlertDialog dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();

        assertThat(mViewModel.isLoggingEnabled()).isFalse();
    }

    @Test
    public void downloadLog_shouldTriggerAuditLogQuery() {
        mFragment.downloadLogsToDownloadsDirectory();
        ShadowLooper.idleMainLooper();
        verify(mSandboxManagerWrapper).exportAuditLogData(any(), any(), any());
    }

    @Test
    public void statusMessage_shouldShowToast() {
        mViewModel.downloadLogs(mock(android.net.Uri.class));
        ShadowLooper.idleMainLooper();
        assertThat(getTextOfLatestToast())
                .isEqualTo(mActivity.getString(R.string.pcc_audit_log_downloading_msg));
    }

    @Test
    public void refreshViews_whenHasLogs_shouldShowMenuAndHideNoLogs() {
        PreferenceCategory summaryCategory = mFragment.findPreference(PREF_KEY_SUMMARY_CATEGORY);
        Preference noLogsPref = mFragment.findPreference(PREF_KEY_NO_LOGS);
        assertThat(summaryCategory).isNotNull();
        assertThat(noLogsPref).isNotNull();

        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
        AuditLogMetadata metadataWithLogs =
                new AuditLogMetadata.Builder()
                        .setLastAuditTimestampMillis(123456L)
                        .setDatabaseSizeBytes(100L)
                        .build();
        doAnswer(answerWithMetadata(metadataWithLogs))
                .when(mSandboxManagerWrapper)
                .getAuditLogMetadata(any(), any());
        mViewModel.refreshMetadata();
        ShadowLooper.idleMainLooper();

        assertThat(summaryCategory.isVisible()).isTrue();
        assertThat(noLogsPref.isVisible()).isFalse();
    }

    @Test
    public void refreshViews_whenNoLogs_shouldHideMenuAndShowNoLogs() {
        PreferenceCategory summaryCategory = mFragment.findPreference(PREF_KEY_SUMMARY_CATEGORY);
        Preference noLogsPref = mFragment.findPreference(PREF_KEY_NO_LOGS);
        assertThat(summaryCategory).isNotNull();
        assertThat(noLogsPref).isNotNull();

        AuditLogMetadata metadataNoLogs =
                new AuditLogMetadata.Builder()
                        .setLastAuditTimestampMillis(0L)
                        .setDatabaseSizeBytes(0L)
                        .build();
        doAnswer(answerWithMetadata(metadataNoLogs))
                .when(mSandboxManagerWrapper)
                .getAuditLogMetadata(any(), any());
        mViewModel.setAuditModeStatus(PccSandboxManager.STATUS_LIMITED);
        mViewModel.refreshMetadata();
        ShadowLooper.idleMainLooper();

        assertThat(summaryCategory.isVisible()).isFalse();
        assertThat(noLogsPref.isVisible()).isTrue();
    }

    private static Answer<Void> answerWithMetadata(AuditLogMetadata metadata) {
        return invocation -> {
            OutcomeReceiver<AuditLogMetadata, PccAuditException> callback =
                    invocation.getArgument(1);
            callback.onResult(metadata);
            return null;
        };
    }

    private static Answer<Void> answerWithModeStatus(int status) {
        return invocation -> {
            Consumer<Integer> callback = invocation.getArgument(1);
            callback.accept(status);
            return null;
        };
    }

    private static Answer<Void> answerWithSuccess() {
        return invocation -> {
            OutcomeReceiver<Void, PccAuditException> callback = invocation.getArgument(2);
            callback.onResult(null);
            return null;
        };
    }
}
