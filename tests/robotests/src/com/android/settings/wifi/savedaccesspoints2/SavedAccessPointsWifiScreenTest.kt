/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.android.settings.wifi.savedaccesspoints2

import android.content.Context
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.Settings.SavedAccessPointsSettingsActivity
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

@RunWith(AndroidJUnit4::class)
class SavedAccessPointsWifiScreenTest {
    private val preferenceScreenCreator = SavedAccessPointsWifiScreen()

    private val appContext: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun getLaunchIntent_returnsCorrectActivity() {
        val launchIntent = preferenceScreenCreator.getLaunchIntent(appContext, null)

        assertThat(launchIntent.component?.className)
            .isEqualTo(SavedAccessPointsSettingsActivity::class.java.name)
    }

    @Test
    fun key_isEqualToStatic() {
        assertThat(preferenceScreenCreator.key).isEqualTo(SavedAccessPointsWifiScreen.KEY)
    }

    @Test
    fun isAvailable_guestUser_returnsFalse() {
        val mockContext = mock(Context::class.java)
        val userManager = mock(UserManager::class.java)
        `when`(mockContext.getSystemService(UserManager::class.java)).thenReturn(userManager)
        `when`(userManager.isGuestUser).thenReturn(true)

        val isAvailable = preferenceScreenCreator.isAvailable(mockContext)

        assertThat(isAvailable).isFalse()
    }
}
