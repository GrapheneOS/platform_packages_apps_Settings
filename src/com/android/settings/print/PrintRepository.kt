/*
 * Copyright (C) 2024 The Android Open Source Project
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

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Drawable
import android.print.PrintJob
import android.print.PrintManager
import android.printservice.PrintServiceInfo
import android.util.Log
import com.android.settings.R
import com.android.settingslib.spa.framework.util.mapItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

open class PrintRepository(private val context: Context) {

    private val printManager: PrintManager =
        (context.getSystemService(PrintManager::class.java) as PrintManager)
            .getGlobalPrintManagerForUser(context.userId)

    private val packageManager = context.packageManager

    data class PrintServiceDisplayInfo(
        val title: String,
        val isEnabled: Boolean,
        val summary: String,
        val icon: Drawable,
        val componentName: String,
    )

    /**
     * Checks if a specific print service is enabled.
     *
     * @param componentName The flattened component name string.
     */
    open suspend fun isEnabled(componentName: String): Boolean =
        withContext(Dispatchers.IO) {
            val services = printManager.getPrintServices(PrintManager.ALL_SERVICES)
            services?.any { it.componentName.flattenToString() == componentName && it.isEnabled }
                ?: false
        }

    /**
     * Enables or disables a specific print service.
     *
     * @param componentName The component name of the print service.
     * @param enable Whether to enable the service.
     */
    open suspend fun setEnabled(componentName: String, enable: Boolean) =
        withContext(Dispatchers.IO) {
            ComponentName.unflattenFromString(componentName)?.let {
                try {
                    printManager.setPrintServiceEnabled(it, enable)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to set print service state", e)
                }
            }
        }

    /**
     * Returns a flow of the list of print services configured for display.
     *
     * @return A Flow emitting the latest list of [PrintServiceDisplayInfo].
     */
    open fun printServiceDisplayInfosFlow(): Flow<List<PrintServiceDisplayInfo>> =
        printServicesFlow()
            .mapItem { printService -> printService.toPrintServiceDisplayInfo() }
            .conflate()
            .flowOn(Dispatchers.IO)

    /**
     * Returns a flow of the list of print services configured for display.
     *
     * @return A Flow emitting the latest list of [PrintServiceDisplayInfo].
     */
    open fun printJobsFlow(): Flow<List<PrintJob>> =
        printManager
            .printJobStateChangeFlow()
            .map { printManager.printJobs }
            .conflate()
            .flowOn(Dispatchers.IO)

    /**
     * Returns a flow of the global list of active print job IDs flattened to strings.
     *
     * @return A Flow emitting a list of flattened print job ID strings.
     */
    open fun printJobIdsFlow(): Flow<List<String>> =
        printJobsFlow()
            .map { jobs -> jobs.mapNotNull { it.id?.flattenToString() } }
            .conflate()
            .flowOn(Dispatchers.IO)

    private fun PrintServiceInfo.toPrintServiceDisplayInfo() =
        PrintServiceDisplayInfo(
            title = resolveInfo.loadLabel(packageManager).toString(),
            isEnabled = isEnabled,
            summary =
                context.getString(
                    if (isEnabled) R.string.print_feature_state_on
                    else R.string.print_feature_state_off
                ),
            icon = resolveInfo.loadIcon(packageManager),
            componentName = componentName.flattenToString(),
        )

    private fun printServicesFlow(): Flow<List<PrintServiceInfo>> =
        printManager
            .printServicesChangeFlow()
            .map { printManager.getPrintServices(PrintManager.ALL_SERVICES) }
            .conflate()
            .flowOn(Dispatchers.IO)

    private companion object {
        private const val TAG = "PrintRepository"

        fun PrintManager.printServicesChangeFlow(): Flow<Unit> =
            callbackFlow {
                    val listener = PrintManager.PrintServicesChangeListener { trySend(Unit) }
                    addPrintServicesChangeListener(listener, null)
                    trySend(Unit)
                    awaitClose { removePrintServicesChangeListener(listener) }
                }
                .conflate()
                .flowOn(Dispatchers.IO)

        fun PrintManager.printJobStateChangeFlow(): Flow<Unit> =
            callbackFlow {
                    val listener = PrintManager.PrintJobStateChangeListener { _ -> trySend(Unit) }
                    addPrintJobStateChangeListener(listener)
                    trySend(Unit)
                    awaitClose { removePrintJobStateChangeListener(listener) }
                }
                .conflate()
                .flowOn(Dispatchers.IO)
    }
}
