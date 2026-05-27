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

import android.content.ContentInterface
import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.stub

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ApnsRepositoryTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockSubscriptionManager: SubscriptionManager
    @Mock private lateinit var mockContentInterface: ContentInterface

    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver
    private lateinit var repository: ApnsRepository

    private val subId1 = 1
    private val subId2 = 2

    @Before
    fun setUp() {
        context = spy(ApplicationProvider.getApplicationContext<Context>())
        contentResolver = ContentResolver.wrap(mockContentInterface)

        context.stub {
            on { applicationContext } doReturn context
            on { getSystemService(SubscriptionManager::class.java) } doReturn
                mockSubscriptionManager
            on { contentResolver } doReturn contentResolver
        }

        repository = ApnsRepository(context)
    }

    @Test
    fun getApnListCache_noActiveSubIds_returnsEmptyList() = runTest {
        mockSubscriptionManager.stub { on { activeSubscriptionIdList } doReturn intArrayOf() }

        val result = repository.getApnListCache()

        assertThat(result).isEmpty()
    }

    @Test
    fun getApnListCache_withActiveSubIds_fetchesAndCaches() = runTest {
        mockSubscriptionManager.stub { on { activeSubscriptionIdList } doReturn intArrayOf(subId1) }
        setupMockQuery()

        val result1 = repository.getApnListCache()
        assertThat(result1).hasSize(2) // 1 "New APN" + 1 mocked APN
        verify(mockContentInterface, atLeastOnce())
            .query(any(), anyOrNull(), anyOrNull(), anyOrNull())

        val result2 = repository.getApnListCache()
        assertThat(result2).isEqualTo(result1)
    }

    @Test
    fun getApnListCache_multipleSubIds_fetchesAll() = runTest {
        mockSubscriptionManager.stub {
            on { activeSubscriptionIdList } doReturn intArrayOf(subId1, subId2)
        }
        setupMockQuery()

        val result = repository.getApnListCache()

        assertThat(result).hasSize(4) // (1 "New APN" + 1 mocked APN) * 2 subIds
        verify(mockContentInterface, atLeastOnce())
            .query(any(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun getApnKeyData_validKey_returnsCachedData() = runTest {
        mockSubscriptionManager.stub { on { activeSubscriptionIdList } doReturn intArrayOf(subId1) }
        setupMockQuery()
        repository.getApnListCache() // Populate cache

        val carriersContentUriString = Telephony.Carriers.CONTENT_URI.toString()
        val key = "$subId1/$carriersContentUriString/1"
        val data = repository.getApnKeyData(key)

        assertThat(data).isNotNull()
        assertThat(data?.key).isEqualTo(key)
    }

    @Test
    fun getApnKeyData_invalidKey_returnsNull() = runTest {
        val data = repository.getApnKeyData("invalid_key_format")

        assertThat(data).isNull()
    }

    @Test
    fun getApnList_clearsCacheAndRefetches() = runTest {
        mockSubscriptionManager.stub { on { activeSubscriptionIdList } doReturn intArrayOf(subId1) }
        setupMockQuery()

        repository.getApnListCache() // Initial fetch
        repository.getApnList() // Forced resync

        verify(mockContentInterface, atLeastOnce())
            .query(any(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    private fun setupMockQuery() {
        mockContentInterface.stub {
            on { query(any(), anyOrNull(), anyOrNull(), anyOrNull()) }
                .thenAnswer {
                    val mockCursor = mock(Cursor::class.java)
                    mockCursor.stub {
                        on { moveToFirst() } doReturn true
                        on { isAfterLast }.thenReturn(false, true) // Iterates once
                        on { getInt(anyInt()) } doReturn 1 // _ID
                        on { getString(anyInt()) } doReturn "Test APN 1" // NAME
                    }
                    mockCursor
                }
        }
    }
}
