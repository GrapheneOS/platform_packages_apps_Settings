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

package com.android.settings.print

import android.util.Log
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.android.settingslib.metadata.preferencesapi.unsafe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * The [PreferencesApiScreen] for the Print Job Settings screen.
 *
 * This screen allows users to view and manage settings for a specific print job.
 */
@ProvidePreferenceScreen(PrintJobScreenApi.KEY, parameterized = true)
class PrintJobScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.CONNECTED_DEVICES,
        fragment = PrintJobSettingsFragment::class,
        purpose = R.string.print_job_settings_purpose,
    ) {
    private val printRepository = featureFactory.wifiFeatureProvider.printRepository

    init {
        flag { Flags.catalystMigration26q3() }

        parameters {
            parameter(
                name = EXTRA_PRINT_JOB_ID,
                purpose = R.string.print_job_id_description,
                type =
                    GeneratedParameterType(
                        R.string.print_job_id_parameter_description,
                        key = "print_job_id_parameter",
                    ) {
                        fetchPrintJobIds().map { id ->
                            GeneratedValue(id.unsafe(), "Print Job $id".unsafe())
                        }
                    },
            )

            prepareScreenExtras { extras ->
                val printJobId = parameters[EXTRA_PRINT_JOB_ID] ?: return@prepareScreenExtras
                extras.putString(EXTRA_PRINT_JOB_ID, printJobId)
            }
        }
    }

    private fun fetchPrintJobIds(): List<String> = runBlocking {
        printRepository?.printJobIdsFlow()?.first()
            ?: emptyList<String>().also { Log.e(TAG, "Print job ID list is empty") }
    }

    companion object {
        private const val TAG = "PrintJobScreenApi"
        const val KEY = "print_job_settings"
        const val EXTRA_PRINT_JOB_ID = "EXTRA_PRINT_JOB_ID"
    }
}
