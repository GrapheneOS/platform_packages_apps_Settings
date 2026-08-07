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
import android.app.privatecompute.AuditLogMetadata
import android.net.Uri
import androidx.lifecycle.LiveData

/** Interface for the Private Compute Core (PCC) Audit Log dashboard ViewModel. */
interface PccDashboardViewModel {

    val auditModeStatusLiveData: LiveData<Int>

    val isLoggingEnabled: Boolean

    val auditModeStatus: Int

    val auditLogsLiveData: LiveData<List<AuditLogDataEntry>>

    val statusMessageLiveData: LiveData<String?>

    val auditLogMetadataLiveData: LiveData<AuditLogMetadata?>

    val downloadButtonEnabledLiveData: LiveData<Boolean>

    fun refreshAuditLogs()

    fun refreshMetadata()

    fun setAuditModeStatus(status: Int)

    fun hasLogs(): Boolean

    fun clearLogs()

    fun downloadLogs(targetUri: Uri)

    fun clearStatusMessage()
}
