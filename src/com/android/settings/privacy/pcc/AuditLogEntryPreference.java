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
import android.content.Context;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.R;
import com.android.settingslib.widget.LayoutPreference;

import java.util.Date;

/** LayoutPreference item representing one AuditLogDataEntry with internal rows. */
public class AuditLogEntryPreference extends LayoutPreference {

    private AuditLogDataEntry mEntry;

    public AuditLogEntryPreference(@NonNull Context context, @NonNull AuditLogDataEntry entry) {
        super(context, R.layout.pcc_audit_log_entry);
        mEntry = entry;
        init();
    }

    public AuditLogEntryPreference(
            @NonNull Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr,
            int defStyleRes) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public AuditLogEntryPreference(
            @NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public AuditLogEntryPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AuditLogEntryPreference(@NonNull Context context) {
        super(context, R.layout.pcc_audit_log_entry);
        init();
    }

    private void init() {
        setSelectable(false);
        updateContent();
    }

    /** Sets the audit log data entry and updates the view representation. */
    public void setEntry(@Nullable AuditLogDataEntry entry) {
        mEntry = entry;
        updateContent();
    }

    private void updateContent() {
        if (mEntry == null) {
            return;
        }

        TextView titleView = findViewById(R.id.entry_title);
        if (titleView != null) {
            titleView.setText(getContext().getString(R.string.pcc_query_summary));
        }

        LinearLayout container = findViewById(R.id.entry_rows_container);
        if (container != null) {
            container.removeAllViews();
            Context context = getContext();
            String pkg =
                    mEntry.getAuditedPackageName() != null
                            ? mEntry.getAuditedPackageName()
                            : context.getString(R.string.pcc_audit_log_label_unknown);
            addRow(container, context.getString(R.string.pcc_audit_log_label_actor), pkg);
            addRow(
                    container,
                    context.getString(R.string.pcc_audit_log_label_entry_type),
                    getReadableEntryType(mEntry.getEntryType()));
            addRow(
                    container,
                    context.getString(R.string.pcc_audit_log_label_feature),
                    getReadableFeature(mEntry.getFeature()));
            addRow(
                    container,
                    context.getString(R.string.pcc_audit_log_label_timestamp),
                    DateFormat.getMediumDateFormat(context)
                            .format(new Date(mEntry.getAuditTimestampMillis())));

            if (mEntry.getEntryType() == AuditLogDataEntry.ENTRY_TYPE_PROACTIVE_ASSISTANCE) {
                addRow(
                        container,
                        context.getString(R.string.pcc_audit_log_label_trigger),
                        mEntry.getProactiveAssistanceQueryTriggerPackageName());
            }
            if (mEntry.getEgressPackageName() != null) {
                addRow(
                        container,
                        context.getString(R.string.pcc_audit_log_label_egress_package),
                        mEntry.getEgressPackageName());
            }
            if (mEntry.getEgressedQuery() != null) {
                addRow(
                        container,
                        context.getString(R.string.pcc_audit_log_label_egressed_query),
                        mEntry.getEgressedQuery());
            }
            if (mEntry.getResponse() != null) {
                addRow(
                        container,
                        context.getString(R.string.pcc_audit_log_label_response),
                        mEntry.getResponse());
            }
        }
    }

    private void addRow(LinearLayout container, String label, String value) {
        View row =
                LayoutInflater.from(container.getContext())
                        .inflate(R.layout.pcc_audit_log_entry_row, container, false);
        TextView labelView = row.findViewById(R.id.row_label);
        if (labelView != null) {
            labelView.setText(label);
        }
        TextView valueView = row.findViewById(R.id.row_value);
        if (valueView != null) {
            valueView.setText(value);
        }
        container.addView(row);
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        updateContent();
    }

    private String getReadableEntryType(@AuditLogDataEntry.EntryType int entryType) {
        switch (entryType) {
            case AuditLogDataEntry.ENTRY_TYPE_PCC_GATEWAY_NETWORK:
                return getContext()
                        .getString(R.string.pcc_audit_log_entry_type_pcc_gateway_network);
            case AuditLogDataEntry.ENTRY_TYPE_PROACTIVE_ASSISTANCE:
                return getContext()
                        .getString(R.string.pcc_audit_log_entry_type_proactive_assistance);
            // We are not going to display binder transaction entries in the UI,
            // so they are mapped to unknown.
            case AuditLogDataEntry.ENTRY_TYPE_BINDER_TRANSACTION:
            case AuditLogDataEntry.ENTRY_TYPE_UNKNOWN:
            default:
                return getContext().getString(R.string.pcc_audit_log_label_unknown);
        }
    }

    private String getReadableFeature(@AuditLogDataEntry.AuditFeature int feature) {
        switch (feature) {
            case AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE:
                return getContext()
                        .getString(R.string.pcc_audit_log_entry_type_proactive_assistance);
            case AuditLogDataEntry.FEATURE_UNSET:
            default:
                return getContext().getString(R.string.pcc_audit_log_feature_unset);
        }
    }
}
