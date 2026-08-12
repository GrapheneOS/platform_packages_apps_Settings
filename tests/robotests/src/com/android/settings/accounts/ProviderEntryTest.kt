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

package com.android.settings.accounts

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProviderEntryTest {

    @Test
    fun compareTo_bothNamesNonNull_comparesAlphabetically() {
        val entry1 = ProviderEntry(/* name= */ FIRST_ACCOUNT_NAME, /* type= */ FIRST_ACCOUNT_TYPE)
        val entry2 = ProviderEntry(/* name= */ SECOND_ACCOUNT_NAME, /* type= */ SECOND_ACCOUNT_TYPE)

        assertThat(entry1.compareTo(entry2)).isLessThan(0)
        assertThat(entry2.compareTo(entry1)).isGreaterThan(0)
    }

    @Test
    fun compareTo_sameNames_returnsZero() {
        val entry1 = ProviderEntry(/* name= */ FIRST_ACCOUNT_NAME, /* type= */ FIRST_ACCOUNT_TYPE)
        val entry2 = ProviderEntry(/* name= */ FIRST_ACCOUNT_NAME, /* type= */ SECOND_ACCOUNT_TYPE)

        assertThat(entry1.compareTo(entry2)).isEqualTo(0)
    }

    @Test
    fun compareTo_thisNameNull_returnsNegativeOne() {
        val entry1 = ProviderEntry(/* name= */ null, /* type= */ FIRST_ACCOUNT_TYPE)
        val entry2 = ProviderEntry(/* name= */ FIRST_ACCOUNT_NAME, /* type= */ SECOND_ACCOUNT_TYPE)

        assertThat(entry1.compareTo(entry2)).isEqualTo(-1)
    }

    @Test
    fun compareTo_otherNameNull_returnsPositiveOne() {
        val entry1 = ProviderEntry(/* name= */ FIRST_ACCOUNT_NAME, /* type= */ FIRST_ACCOUNT_TYPE)
        val entry2 = ProviderEntry(/* name= */ null, /* type= */ SECOND_ACCOUNT_TYPE)

        assertThat(entry1.compareTo(entry2)).isEqualTo(1)
    }

    @Test
    fun getName_returnsCorrectName() {
        val entry = ProviderEntry(/* name= */ TEST_ACCOUNT_NAME, /* type= */ TEST_ACCOUNT_TYPE)
        assertThat(entry.name).isEqualTo(TEST_ACCOUNT_NAME)
    }

    @Test
    fun getType_returnsCorrectType() {
        val entry = ProviderEntry(/* name= */ TEST_ACCOUNT_NAME, /* type= */ TEST_ACCOUNT_TYPE)
        assertThat(entry.type).isEqualTo(TEST_ACCOUNT_TYPE)
    }

    companion object {
        private const val FIRST_ACCOUNT_NAME = "Apple"
        private const val SECOND_ACCOUNT_NAME = "Banana"
        private const val TEST_ACCOUNT_NAME = "TestName"
        private const val FIRST_ACCOUNT_TYPE = "type1"
        private const val SECOND_ACCOUNT_TYPE = "type2"
        private const val TEST_ACCOUNT_TYPE = "TestType"
    }
}
