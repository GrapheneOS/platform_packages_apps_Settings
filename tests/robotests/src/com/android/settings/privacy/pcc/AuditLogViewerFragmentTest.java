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

import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.privatecompute.AuditLogDataEntry;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.Collections;
import java.util.Date;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class AuditLogViewerFragmentTest {

    private AuditLogViewerFragment mFragment;
    private FragmentActivity mActivity;
    private PccDashboardViewModel mViewModel;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(FragmentActivity.class).setup().get();
        mActivity.setTheme(R.style.Theme_Settings);

        mViewModel = mock(PccDashboardViewModelImpl.class);
        MutableLiveData<List<AuditLogDataEntry>> liveData =
                new MutableLiveData<>(Collections.emptyList());
        when(mViewModel.getAuditLogsLiveData()).thenReturn(liveData);

        mFragment = new AuditLogViewerFragment();
        mFragment.mViewModelFactory =
                new ViewModelProvider.Factory() {
                    @NonNull
                    @Override
                    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                        return (T) mViewModel;
                    }
                };

        mActivity
                .getSupportFragmentManager()
                .beginTransaction()
                .add(android.R.id.content, mFragment)
                .commitNow();

        ShadowLooper.idleMainLooper();
    }

    @Test
    public void fragment_whenNoLogs_shouldHideDetailsCategory() {
        PreferenceCategory category = mFragment.findPreference("pcc_log_viewer_details_category");
        assertThat(category).isNotNull();
        assertThat(category.isVisible()).isFalse();
    }

    @Test
    public void fragment_whenHasLogs_shouldShowLogs() {
        AuditLogDataEntry entry1 =
                new AuditLogDataEntry.Builder()
                        .setAuditedPackageName("com.example.app1")
                        .setEntryType(AuditLogDataEntry.ENTRY_TYPE_BINDER_TRANSACTION)
                        .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                        .setAuditTimestampMillis(1000L)
                        .build();

        AuditLogDataEntry entry2 =
                new AuditLogDataEntry.Builder()
                        .setAuditedPackageName("com.example.app2")
                        .setEntryType(AuditLogDataEntry.ENTRY_TYPE_PROACTIVE_ASSISTANCE)
                        .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                        .setAuditTimestampMillis(2000L)
                        .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger")
                        .build();

        List<AuditLogDataEntry> logs = List.of(entry1, entry2);

        MutableLiveData<List<AuditLogDataEntry>> liveData =
                (MutableLiveData<List<AuditLogDataEntry>>) mViewModel.getAuditLogsLiveData();
        liveData.setValue(logs);
        ShadowLooper.idleMainLooper();

        PreferenceCategory category = mFragment.findPreference("pcc_log_viewer_details_category");
        assertThat(category).isNotNull();
        assertThat(category.isVisible()).isTrue();
        assertThat(category.getPreferenceCount()).isEqualTo(2);

        AuditLogEntryPreference pref1 = (AuditLogEntryPreference) category.getPreference(0);
        assertThat(pref1.getKey()).isEqualTo("audit_log_entry_1");
        verifyRowText(
                pref1,
                pref1.getContext().getString(R.string.pcc_audit_log_label_actor),
                "com.example.app1");
        verifyRowText(
                pref1,
                pref1.getContext().getString(R.string.pcc_audit_log_label_entry_type),
                pref1.getContext().getString(R.string.pcc_audit_log_label_unknown));
        verifyRowText(
                pref1,
                pref1.getContext().getString(R.string.pcc_audit_log_label_feature),
                pref1.getContext()
                        .getString(R.string.pcc_audit_log_entry_type_proactive_assistance));
        verifyRowText(
                pref1,
                pref1.getContext().getString(R.string.pcc_audit_log_label_timestamp),
                DateFormat.getMediumDateFormat(pref1.getContext()).format(new Date(1000L)));

        AuditLogEntryPreference pref2 = (AuditLogEntryPreference) category.getPreference(1);
        assertThat(pref2.getKey()).isEqualTo("audit_log_entry_2");
        verifyRowText(
                pref2,
                pref2.getContext().getString(R.string.pcc_audit_log_label_actor),
                "com.example.app2");
        verifyRowText(
                pref2,
                pref2.getContext().getString(R.string.pcc_audit_log_label_entry_type),
                pref2.getContext()
                        .getString(R.string.pcc_audit_log_entry_type_proactive_assistance));
        verifyRowText(
                pref2,
                pref2.getContext().getString(R.string.pcc_audit_log_label_feature),
                pref2.getContext()
                        .getString(R.string.pcc_audit_log_entry_type_proactive_assistance));
        verifyRowText(
                pref2,
                pref2.getContext().getString(R.string.pcc_audit_log_label_timestamp),
                DateFormat.getMediumDateFormat(pref2.getContext()).format(new Date(2000L)));
        verifyRowText(
                pref2,
                pref2.getContext().getString(R.string.pcc_audit_log_label_trigger),
                "com.example.trigger");
    }

    private void verifyRowText(
            AuditLogEntryPreference pref, String expectedLabel, String expectedValue) {
        LinearLayout container = pref.findViewById(R.id.entry_rows_container);
        assertThat(container).isNotNull();
        for (int i = 0; i < container.getChildCount(); i++) {
            View row = container.getChildAt(i);
            TextView labelView = row.findViewById(R.id.row_label);
            TextView valueView = row.findViewById(R.id.row_value);
            if (labelView != null && expectedLabel.equals(labelView.getText().toString())) {
                assertThat(valueView).isNotNull();
                assertThat(valueView.getText().toString()).isEqualTo(expectedValue);
                return;
            }
        }
        fail(
                "Expected row with label '"
                        + expectedLabel
                        + "' and value '"
                        + expectedValue
                        + "' but it was not found.");
    }
}
