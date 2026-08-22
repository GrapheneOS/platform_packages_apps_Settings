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

package com.android.settings.biometrics

import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.safetycenter.FaceSafetySource
import com.android.settings.safetycenter.FingerprintSafetySource
import com.android.settings.safetycenter.SafetyCenterManagerWrapper
import com.google.common.truth.Truth.assertThat
import com.google.common.util.concurrent.MoreExecutors
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class BiometricsSafetyReceiverTest {

    @get:Rule
    val setFlagsRule = SetFlagsRule()

    private lateinit var appContext: Context
    private lateinit var receiver: BiometricsSafetyReceiver

    @Mock
    private lateinit var safetyCenterManagerWrapper: SafetyCenterManagerWrapper
    @Mock
    private lateinit var clock: Clock

    private var currentTime = 1000000000000L // fixed epoch millis for test isolation

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        appContext = ApplicationProvider.getApplicationContext()

        `when`(clock.instant()).thenAnswer { Instant.ofEpochMilli(currentTime) }
        `when`(clock.zone).thenReturn(ZoneId.systemDefault())
        receiver = BiometricsSafetyReceiver(MoreExecutors.directExecutor(), clock)

        SafetyCenterManagerWrapper.sInstance = safetyCenterManagerWrapper
    }

    @Test
    @EnableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun onReceive_dismissWarning_writesSharedPreferences() {
        val userId = Process.myUserHandle().identifier

        // Ensure SharedPreferences is initially empty
        val userContext = appContext.createContextAsUser(UserHandle.of(userId), 0)
        userContext.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
            .edit().clear().commit()

        val intent = Intent(BiometricsSafetyReceiver.ACTION_DISMISS_BIOMETRICS_WARNING)
            .putExtra(Intent.EXTRA_USER_ID, userId)

        receiver.onReceive(appContext, intent)

        // Verify SharedPreferences has dismissal timestamp and incremented count
        val prefs = userContext.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        val dismissTime = prefs.getLong("last_dismiss_time", 0L)
        val dismissCount = prefs.getInt("dismiss_count", 0)
        assertThat(dismissTime).isEqualTo(currentTime)
        assertThat(dismissCount).isEqualTo(1)
    }

    @Test
    @DisableFlags(Flags.FLAG_BIOMETRICS_NUDGE)
    fun onReceive_flagOff_doesNothing() {
        val userId = Process.myUserHandle().identifier

        val userContext = appContext.createContextAsUser(UserHandle.of(userId), 0)
        userContext.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
            .edit().clear().commit()

        val intent = Intent(BiometricsSafetyReceiver.ACTION_DISMISS_BIOMETRICS_WARNING)
            .putExtra(Intent.EXTRA_USER_ID, userId)

        receiver.onReceive(appContext, intent)

        // 1. Verify SharedPreferences remains empty synchronously
        val prefs = userContext.getSharedPreferences("BiometricSafetyIssue", Context.MODE_PRIVATE)
        assertThat(prefs.getLong("last_dismiss_time", 0L)).isEqualTo(0L)
    }
}

