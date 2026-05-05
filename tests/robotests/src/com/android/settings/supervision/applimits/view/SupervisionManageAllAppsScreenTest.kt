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

import android.app.Activity
import android.app.settings.SettingsEnums
import android.app.supervision.PackageUsagePolicy
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper.getMainLooper
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(AndroidJUnit4::class)
class SupervisionManageAllAppsScreenTest {
    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private val mockActivityResultLauncher = mock<ActivityResultLauncher<Intent>>()
    private lateinit var testFragment: CatalystFragment
    private lateinit var mockLifeCycleContext: PreferenceLifecycleContext

    private val preferenceScreenCreator =
        object : SupervisionManageAllAppsScreen() {
            override fun createRepository(context: Context): SupervisionAppLimitsRepository =
                mockRepository
        }
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val mockPackageManager = mock<PackageManager>()

    @Before
    fun setUp() {
        testFragment = CatalystFragment()
        FragmentController.of(testFragment).create().start().resume()

        mockLifeCycleContext =
            mock<PreferenceLifecycleContext>(
                useConstructor = withArguments(testFragment.requireContext()),
                defaultAnswer = CALLS_REAL_METHODS,
            )

        mockLifeCycleContext.stub {
            on { preferenceScreenKey } doReturn preferenceScreenCreator.bindingKey
            on { lifecycleOwner } doReturn testFragment
            on { lifecycleScope } doReturn TestScope(UnconfinedTestDispatcher())
            on { registerForActivityResult(any<StartActivityForResult>(), any()) } doReturn
                mockActivityResultLauncher
            on { packageManager } doReturn mockPackageManager
        }
        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any<Intent>(), any<Int>(), any<Int>()) } doReturn
                listOf(android.content.pm.ResolveInfo())
        }

        // Stub to prevent NPE in ViewModel init
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(emptyList()) }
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
    fun getMetricsCategory() {
        assertThat(preferenceScreenCreator.getMetricsCategory())
            .isEqualTo(SettingsEnums.SUPERVISION_MANAGE_ALL_APPS)
    }

    @Test
    fun onCreate_addsInstalledAppsToGroup() {
        val testPackageName = "com.android.settings.test"
        val testLabel = "testLabel"
        val testIcon = ColorDrawable(Color.RED)

        val apps =
            listOf(
                AppItemData(
                    appName = testLabel,
                    icon = testIcon,
                    packageName = testPackageName,
                    installationTime = Instant.ofEpochMilli(1000L),
                    policy =
                        PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED)
                            .build(),
                )
            )
        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(apps) }

        val preferenceGroup = PreferenceCategory(context, null)
        PreferenceManager(context).createPreferenceScreen(context).addPreference(preferenceGroup)
        mockLifeCycleContext.stub {
            on {
                findPreference<PreferenceGroup>(SupervisionManageAllAppsScreen.INSTALLED_APPS_GROUP)
            } doReturn preferenceGroup
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        shadowOf(getMainLooper()).idle()

        assertThat(preferenceGroup.preferenceCount).isEqualTo(1)
        val preference = preferenceGroup.getPreference(0)
        assertThat(preference.title).isEqualTo(testLabel)
    }

    @Test
    fun onPreferenceClick_credentialFailed_doesNotNavigateToAppEditorFragment() {
        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        val preference = AppLimitPreference(context).apply { key = "com.android.settings.test" }

        preferenceScreenCreator.onPreferenceClick(preference)

        val intentCaptor = argumentCaptor<Intent>()
        verify(mockActivityResultLauncher).launch(intentCaptor.capture())

        preferenceScreenCreator.onConfirmCredentials(ActivityResult(Activity.RESULT_CANCELED, null))

        assertThat(shadowOf(testFragment.activity).nextStartedActivity).isNull()
    }

    @Test
    fun onPreferenceClick_credentialPassed_navigatesToAppEditorFragment() {
        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        val preference = AppLimitPreference(context).apply { key = "com.android.settings.test" }

        preferenceScreenCreator.onPreferenceClick(preference)

        val intentCaptor = argumentCaptor<Intent>()
        verify(mockActivityResultLauncher).launch(intentCaptor.capture())

        preferenceScreenCreator.onConfirmCredentials(ActivityResult(Activity.RESULT_OK, null))

        val startedIntent = shadowOf(testFragment.activity).nextStartedActivity
        assertThat(startedIntent).isNotNull()
        assertThat(startedIntent!!.getStringExtra(":settings:show_fragment"))
            .isEqualTo(CatalystFragment::class.java.name)
    }

    @Test
    fun onActivityResult_resultOk_refreshesPolicy() {
        runBlocking {
            val testPackageName = "com.android.settings.test"
            val mockPolicy = mock<PackageUsagePolicy>()
            whenever(mockPolicy.getPackageName()).thenReturn(testPackageName)

            whenever(mockRepository.loadInstalledApps())
                .thenReturn(
                    listOf(AppItemData("testLabel", testPackageName, null, Instant.now(), null))
                )
            whenever(mockRepository.getPolicies()).thenReturn(listOf(mockPolicy))

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val data =
                Intent().putExtra(SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY, mockPolicy)

            val handled =
                preferenceScreenCreator.onActivityResult(
                    mockLifeCycleContext,
                    SupervisionManageAllAppsScreen.REQUEST_CODE_APP_LIMIT_EDITOR,
                    Activity.RESULT_OK,
                    data,
                )

            assertThat(handled).isTrue()
        }
    }

    @Test
    fun onActivityResult_wrongRequestCode_doesNothing() {
        runBlocking {
            val testPackageName = "com.android.settings.test"
            val mockPolicy = mock<PackageUsagePolicy>()
            whenever(mockPolicy.getPackageName()).thenReturn(testPackageName)

            whenever(mockRepository.loadInstalledApps())
                .thenReturn(
                    listOf(AppItemData("testLabel", testPackageName, null, Instant.now(), null))
                )

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val data =
                Intent().putExtra(SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY, mockPolicy)

            val handled =
                preferenceScreenCreator.onActivityResult(
                    mockLifeCycleContext,
                    999, // Wrong request code
                    Activity.RESULT_OK,
                    data,
                )

            assertThat(handled).isFalse()
            verify(mockRepository, never()).getPolicies()
        }
    }
}
