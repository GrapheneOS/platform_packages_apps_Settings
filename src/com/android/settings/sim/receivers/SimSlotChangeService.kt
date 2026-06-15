/*
 * Copyright (C) 2022 The Android Open Source Project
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
package com.android.settings.sim.receivers

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.android.settings.R
import com.android.settingslib.utils.ThreadUtils
import com.google.common.util.concurrent.AsyncCallable
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CancellationException

/** A JobService that handles SIM slot changes. */
class SimSlotChangeService : JobService() {
    private var future: ListenableFuture<*>? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val chainedFuture =
            Futures.submitAsync(
                AsyncCallable {
                    SimSlotChangeReceiver.runOnBackgroundThread(this@SimSlotChangeService)
                },
                ThreadUtils.getBackgroundExecutor(),
            )
        future = chainedFuture
        Futures.addCallback(
            chainedFuture,
            object : FutureCallback<Void?> {
                override fun onSuccess(result: Void?) {
                    jobFinished(params, false)
                }

                override fun onFailure(t: Throwable) {
                    if (t !is CancellationException) {
                        Log.e(TAG, "Failed to handle SIM slot change", t)
                    }
                    jobFinished(params, false)
                }
            },
            ThreadUtils.getBackgroundExecutor(),
        )
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        future?.cancel(true)
        return false
    }

    companion object {
        private const val TAG = "SimSlotChangeService"

        /**
         * Schedules a service to work on SIM slot change.
         *
         * @param context is the caller context.
         */
        @JvmStatic
        fun scheduleSimSlotChange(context: Context) {
            val component = ComponentName(context, SimSlotChangeService::class.java)
            val jobScheduler = context.getSystemService(JobScheduler::class.java)!!
            jobScheduler.schedule(JobInfo.Builder(R.integer.sim_slot_changed, component).build())
        }
    }
}
