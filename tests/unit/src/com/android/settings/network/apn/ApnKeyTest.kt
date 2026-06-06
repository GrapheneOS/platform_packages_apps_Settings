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

package com.android.settings.network.apn

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.preferencesapi.unsafe
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub

@RunWith(AndroidJUnit4::class)
class ApnKeyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mockApnsRepository = mock<ApnsRepository>()
    private val apiContext = mock<ApiContext>()

    @Before
    fun setUp() {
        val factory = FakeFeatureFactory.setupForTest()
        factory.mTelephonyFeatureProvider.stub { on { apnsRepository } doReturn mockApnsRepository }
    }

    @Test
    fun getDescription_returnsCorrectDescription() {
        assertThat(ApnKey.getDescription(context)).isEqualTo("An APN Key")
    }

    @Test
    fun getKey_returnsCorrectKey() {
        assertThat(ApnKey.getKey()).isEqualTo("ApnKey")
    }

    @Test
    fun getOptions_returnsCorrectOptions() = runTest {
        mockApnsRepository.stub { onBlocking { getApnList() } doReturn listOf(TEST_APN_DATA) }

        val options = ApnKey.getOptions(context, apiContext)

        assertThat(options).containsExactly(TEST_KEY.unsafe() to TEST_DESCRIPTION.unsafe())
    }

    @Test
    fun convertInternalToExternal_returnsCorrectValue() {
        assertThat(ApnKey.convertInternalToExternal(TEST_APN_DATA)).isEqualTo(TEST_KEY)
    }

    @Test
    fun convertExternalToInternal_returnsCorrectValue() {
        mockApnsRepository.stub { on { getApnKeyData(TEST_KEY) } doReturn TEST_APN_DATA }

        assertThat(ApnKey.convertExternalToInternal(TEST_KEY)).isEqualTo(TEST_APN_DATA)
    }

    @Test
    fun convertExternalToInternal_invalidValue_throwsError() {
        mockApnsRepository.stub { on { getApnKeyData("invalid") } doReturn null }

        assertThrows(IllegalStateException::class.java) {
            ApnKey.convertExternalToInternal("invalid")
        }
    }

    private companion object {
        const val TEST_KEY = "1/api_uri/1"
        const val TEST_DESCRIPTION = "description"
        val TEST_APN_DATA =
            ApnsRepository.ApnKeyData(
                key = TEST_KEY,
                subId = 1,
                apnUri = "api_uri/1",
                apnId = 1,
                apnName = "apn_name",
                description = TEST_DESCRIPTION,
            )
    }
}
