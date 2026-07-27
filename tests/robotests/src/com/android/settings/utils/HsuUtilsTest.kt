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

package com.android.settings.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HsuUtilsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun isHsuApp_invalidUid_returnsFalse() {
        assertThat(HsuUtils.isHsuApp(context, Process.INVALID_UID)).isFalse()
    }

    @Test
    fun isHsuApp_userSystemUid_returnsFalseInNonHsum() {
        val uid = UserHandle.getUid(UserHandle.USER_SYSTEM, 1000)
        assertThat(HsuUtils.isHsuApp(context, uid)).isFalse()
    }

    @Test
    fun isHsuApp_withAppInfo_userSystemUid_returnsFalseInNonHsum() {
        val app = ApplicationInfo().apply { uid = UserHandle.getUid(UserHandle.USER_SYSTEM, 1000) }
        assertThat(HsuUtils.isHsuApp(context, app)).isFalse()
    }

    @Test
    fun canControlHsuApp_nonHsuApp_returnsTrue() {
        val app = ApplicationInfo().apply { uid = UserHandle.getUid(10, 1000) }
        assertThat(HsuUtils.canControlHsuApp(context, app)).isTrue()
    }
}
