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

package com.android.settings.api

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settingslib.datastore.ApiContext
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsApiContextTest {

    private lateinit var context: Context
    private lateinit var settingsApiContext: SettingsApiContext

    @Before
    fun setUp() {
        context = mock()
        settingsApiContext = SettingsApiContext(context)
    }

    @Test
    fun getString_delegatesToRealContext() {
        val resId = 123
        whenever(context.getString(resId)).doReturn("expected_string")

        val result = settingsApiContext.getString(resId)

        assertThat(result).isEqualTo("expected_string")
    }

    @Test
    fun asSettings_correctlyCastsApiContext() {
        val apiContext: ApiContext = settingsApiContext
        val result = apiContext.asSettings()

        assertThat(result).isSameInstanceAs(settingsApiContext)
    }
}
