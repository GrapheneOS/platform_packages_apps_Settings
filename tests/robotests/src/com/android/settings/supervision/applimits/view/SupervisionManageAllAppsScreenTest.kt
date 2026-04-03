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

package com.android.settings.supervision.applimits.view

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.annotation.LooperMode

@RunWith(AndroidJUnit4::class)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
class SupervisionManageAllAppsScreenTest {
    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private val preferenceScreenCreator =
        object : SupervisionManageAllAppsScreen() {
            override fun createRepository(context: Context): SupervisionAppLimitsRepository =
                mockRepository
        }
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val mockLifeCycleContext =
        mock<PreferenceLifecycleContext>(
            useConstructor = withArguments(context),
            defaultAnswer = CALLS_REAL_METHODS,
        )
    private val mockPackageManager = mock<PackageManager>()

    @Before
    fun setUp() {
        val mockLifecycleOwner =
            mock<LifecycleOwner>(extraInterfaces = arrayOf(ViewModelStoreOwner::class))
        val mockViewModelStore = ViewModelStore()
        mockLifecycleOwner.stub {
            on { (this as ViewModelStoreOwner).viewModelStore } doReturn mockViewModelStore
        }
        mockLifeCycleContext.stub {
            on { preferenceScreenKey } doReturn preferenceScreenCreator.bindingKey
            on { lifecycleOwner } doReturn mockLifecycleOwner
            on { lifecycleScope } doReturn TestScope(UnconfinedTestDispatcher())
        }
    }

    @Test
    fun key() {
        assertThat(preferenceScreenCreator.key).isEqualTo(SupervisionManageAllAppsScreen.KEY)
    }

    @Test
    fun getTitle() {
        assertThat(preferenceScreenCreator.title)
            .isEqualTo(R.string.supervision_manage_all_apps_title)
    }

    @Test
    fun getPurpose() {
        assertThat(preferenceScreenCreator.purpose)
            .isEqualTo(R.string.supervision_manage_all_apps_purpose)
    }

    @Test
    fun getIcon() {
        assertThat(preferenceScreenCreator.icon).isEqualTo(R.drawable.ic_hourglass_empty)
    }

    @Test
    fun getHighlightMenuKey() {
        assertThat(preferenceScreenCreator.highlightMenuKey)
            .isEqualTo(R.string.menu_key_supervision)
    }

    @Test
    fun onCreate_addsInstalledAppsToGroup() {
        val testPackageName = "com.android.settings.test"
        val testLabel = "testLabel"
        val testActivity = "com.android.settings.test.TestActivity"
        val testIcon = ColorDrawable(Color.RED)

        mockRepository.stub {
            onBlocking { getInstalledApps() } doReturn
                listOf(
                    AppItemData(
                        appName = testLabel,
                        icon = testIcon,
                        packageName = testPackageName,
                        installationTime = java.time.Instant.ofEpochMilli(1000L),
                    )
                )
        }

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        val preference = preferenceGroup.getPreference(0)
        assertThat(preference.title).isEqualTo(testLabel)
    }
}
