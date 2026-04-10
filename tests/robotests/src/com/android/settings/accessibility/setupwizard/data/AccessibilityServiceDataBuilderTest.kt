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

package com.android.settings.accessibility.setupwizard.data

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.setupwizard.createMockServiceInfo
import com.google.common.truth.Truth
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [AccessibilityServiceDataBuilder]. */
@RunWith(RobolectricTestRunner::class)
class AccessibilityServiceDataBuilderTest {

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val builder: AccessibilityServiceDataBuilder =
        AccessibilityServiceDataBuilder(appContext)

    @Test
    fun build_nullInfo_returnsInvisibleServiceData() = runTest {
        val result = builder.build(null)

        Truth.assertThat(result.isVisible).isFalse()
        Truth.assertThat(result.title).isNull()
        Truth.assertThat(result.iconBitmap).isNull()
    }

    @Test
    fun build_validServiceInfo_returnsPopulatedDataWithResizedIcon() = runTest {
        val testComponentName = ComponentName.unflattenFromString(TEST_COMPONENT_NAME)!!
        val serviceInfo =
            createMockServiceInfo(appContext, testComponentName, TEST_LABEL, UNUSED_SUMMARY)

        val result = builder.build(serviceInfo)

        Truth.assertThat(result.isVisible).isTrue()
        Truth.assertThat(result.title.toString()).isEqualTo(TEST_LABEL)
        Truth.assertThat(result.iconBitmap).isNotNull()
    }

    companion object {
        private const val TEST_COMPONENT_NAME = "com.android.settings/.TestService"
        private const val TEST_LABEL = "Test Accessibility Service"
        private const val UNUSED_SUMMARY = "unused"
    }
}
