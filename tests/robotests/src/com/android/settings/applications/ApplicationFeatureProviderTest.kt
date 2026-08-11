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

package com.android.settings.applications

import android.content.Intent
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ApplicationFeatureProviderTest {

    @Test
    fun getTimeSpentInApp_defaultImplementation_returnsEmptyString() {
        val provider: ApplicationFeatureProvider = TestApplicationFeatureProvider()

        val timeSpent = provider.getTimeSpentInApp(/* packageName= */ "com.android.settings")

        assertThat(timeSpent).isEqualTo("")
    }

    private class TestApplicationFeatureProvider : ApplicationFeatureProvider {
        override fun calculateNumberOfPolicyInstalledApps(
            async: Boolean,
            callback: ApplicationFeatureProvider.NumberOfAppsCallback,
        ) {}

        override fun listPolicyInstalledApps(
            callback: ApplicationFeatureProvider.ListOfAppsCallback
        ) {}

        override fun calculateNumberOfAppsWithAdminGrantedPermissions(
            permissions: Array<String>,
            async: Boolean,
            callback: ApplicationFeatureProvider.NumberOfAppsCallback,
        ) {}

        override fun listAppsWithAdminGrantedPermissions(
            permissions: Array<String>,
            callback: ApplicationFeatureProvider.ListOfAppsCallback,
        ) {}

        override fun findPersistentPreferredActivities(
            userId: Int,
            intents: Array<Intent>,
        ): List<UserAppInfo>? = null

        override fun getKeepEnabledPackages(): Set<String>? = null

        override fun isLongBackgroundTaskPermissionToggleSupported(): Boolean = false
    }
}
