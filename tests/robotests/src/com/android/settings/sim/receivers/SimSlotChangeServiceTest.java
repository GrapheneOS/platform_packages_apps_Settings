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

package com.android.settings.sim.receivers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.content.Context;
import android.telephony.TelephonyManager;

import com.android.settings.R;
import com.android.settings.testutils.shadow.ShadowThreadUtils;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowJobService;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowThreadUtils.class})
public class SimSlotChangeServiceTest {

    private Context mContext;
    private JobScheduler mJobScheduler;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mJobScheduler = mContext.getSystemService(JobScheduler.class);
    }

    @Test
    public void scheduleSimSlotChange_addSchedule_whenInvoked() {
        Robolectric.setupService(SimSlotChangeService.class);
        SimSlotChangeService.scheduleSimSlotChange(mContext);

        List<JobInfo> allPendingJobs = mJobScheduler.getAllPendingJobs();
        assertTrue(allPendingJobs.size() > 0);
        JobInfo jobInfo = allPendingJobs.get(0);
        assertEquals(R.integer.sim_slot_changed, jobInfo.getId());
    }

    @Test
    public void onStartJob_runsBackgroundWorkAndCallsJobFinished() {
        SimSlotChangeService service =
                Robolectric.buildService(SimSlotChangeService.class).create().get();
        ShadowJobService shadowService = Shadows.shadowOf(service);

        JobParameters params = mock(JobParameters.class);

        boolean result = service.onStartJob(params);

        assertTrue(result);
        // Runs synchronously due to ShadowThreadUtils, no need to wait!
        assertTrue(shadowService.getIsJobFinished());
        assertFalse(shadowService.getIsRescheduleNeeded());
    }

    @Test
    public void onStartJob_whenExceptionThrown_callsJobFinished() {
        TelephonyManager mockTelephonyManager = mock(TelephonyManager.class);
        when(mockTelephonyManager.getRadioPowerState())
                .thenThrow(new RuntimeException("Test failure"));
        Shadows.shadowOf((android.app.Application) RuntimeEnvironment.application)
                .setSystemService(Context.TELEPHONY_SERVICE, mockTelephonyManager);

        SimSlotChangeService service =
                Robolectric.buildService(SimSlotChangeService.class).create().get();
        ShadowJobService shadowService = Shadows.shadowOf(service);

        JobParameters params = mock(JobParameters.class);

        boolean result = service.onStartJob(params);

        assertTrue(result);
        assertTrue(shadowService.getIsJobFinished());
        assertFalse(shadowService.getIsRescheduleNeeded());
    }

    @Test
    public void onStopJob_returnsFalse() {
        SimSlotChangeService service =
                Robolectric.buildService(SimSlotChangeService.class).create().get();

        JobParameters params = mock(JobParameters.class);

        service.onStartJob(params);
        boolean result = service.onStopJob(params);

        assertFalse(result);
    }
}
