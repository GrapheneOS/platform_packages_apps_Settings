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

package com.android.settings.privacy

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.test.mock.MockPackageManager
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivacyHubPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: PrivacyHubPreferenceController
    private lateinit var screen: PreferenceScreen
    private lateinit var preference: Preference
    private lateinit var packageManager: PackageManager

    @Before
    fun setUp() {
        packageManager =
            object : MockPackageManager() {
                override fun getPermissionControllerPackageName(): String {
                    return PERMISSION_CONTROLLER_PACKAGE
                }
            }
        context =
            object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getPackageManager(): PackageManager {
                    return this@PrivacyHubPreferenceControllerTest.packageManager
                }
            }

        controller = PrivacyHubPreferenceController(context, PREF_KEY)

        val preferenceManager = PreferenceManager(context)
        screen = preferenceManager.createPreferenceScreen(context)
        preference = Preference(context).apply { key = PREF_KEY }
        screen.addPreference(preference)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun displayPreference_setsCorrectIntent() {
        controller.displayPreference(screen)

        val intent = preference.intent
        assertThat(intent).isNotNull()
        assertThat(intent?.action).isEqualTo(Intent.ACTION_REVIEW_PERMISSION_USAGE)
        assertThat(intent?.getPackage()).isEqualTo(PERMISSION_CONTROLLER_PACKAGE)
    }

    companion object {
        private const val PREF_KEY = "privacy_hub"
        private const val PERMISSION_CONTROLLER_PACKAGE = "com.android.permissioncontroller"
    }
}
