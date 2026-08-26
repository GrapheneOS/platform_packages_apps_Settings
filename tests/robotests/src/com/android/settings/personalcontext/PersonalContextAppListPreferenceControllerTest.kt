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

package com.android.settings.personalcontext

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.service.personalcontext.PersonalContextManager
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.applications.ApplicationsState.AppEntry
import com.android.settingslib.widget.AppSwitchPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class PersonalContextAppListPreferenceControllerTest {

    private lateinit var context: Context
    private val personalContextManager = mock<PersonalContextManager>()
    private val applicationsState = mock<ApplicationsState>()
    private val session = mock<ApplicationsState.Session>()
    private val category = mock<PreferenceCategory>()
    private val screen = mock<PreferenceScreen>()

    private lateinit var controller: PersonalContextAppListPreferenceController

    @Before
    fun setUp() {
        context = spy(RuntimeEnvironment.application)

        // Mock ApplicationsState static instance
        ReflectionHelpers.setStaticField(
            ApplicationsState::class.java,
            "sInstance",
            applicationsState,
        )
        applicationsState.stub { on { newSession(any(), anyOrNull()) } doReturn session }

        // Mock PersonalContextManager service and resources using Kotlin stubbing
        val resources = spy(context.resources)
        context.stub {
            on { getSystemService(PersonalContextManager::class.java) } doReturn
                personalContextManager
            on { getResources() } doReturn resources
        }

        resources.stub {
            on {
                getBoolean(com.android.internal.R.bool.config_enablePersonalContextManagerService)
            } doReturn true
        }

        screen.stub { on { findPreference<PreferenceCategory>(any()) } doReturn category }
        category.stub { on { key } doReturn KEY }

        controller = PersonalContextAppListPreferenceController(context, KEY)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun onResume_resumesSessionAndRebuilds() {
        controller.onResume()
        verify(session).onResume()
        val captor = argumentCaptor<ApplicationsState.AppFilter>()
        verify(session).rebuild(captor.capture(), any())
        assertThat(captor.firstValue).isInstanceOf(ApplicationsState.CompoundFilter::class.java)
    }

    @Test
    fun onPause_pausesSession() {
        controller.onPause()
        verify(session).onPause()
    }

    @Test
    fun onDestroy_destroysSession() {
        controller.onDestroy()
        verify(session).onDestroy()
    }

    @Test
    fun onPackageListChanged_rebuildsSession() {
        controller.onPackageListChanged()
        val captor = argumentCaptor<ApplicationsState.AppFilter>()
        verify(session).rebuild(captor.capture(), any())
        assertThat(captor.firstValue).isInstanceOf(ApplicationsState.CompoundFilter::class.java)
    }

    @Test
    fun rebuild_showSystemFalse_usesCompoundFilter() {
        controller.setShowSystem(false)
        controller.rebuild()
        val captor = argumentCaptor<ApplicationsState.AppFilter>()
        verify(session).rebuild(captor.capture(), any())
        assertThat(captor.firstValue).isInstanceOf(ApplicationsState.CompoundFilter::class.java)
    }

    @Test
    fun rebuild_showSystemTrue_usesFilterDownloadedAndLauncherNotQuiet() {
        controller.setShowSystem(true)
        controller.rebuild()
        verify(session)
            .rebuild(
                ApplicationsState.FILTER_DOWNLOADED_AND_LAUNCHER_NOT_QUIET,
                ApplicationsState.ALPHA_COMPARATOR,
            )
    }

    @Test
    fun onRebuildComplete_nullApps_clearsCategory() {
        controller.displayPreference(screen)
        controller.onRebuildComplete(null)
        verify(category).removeAll()
        verify(category, never()).addPreference(any())
    }

    @Test
    fun onRebuildComplete_withApps_populatesCategory() {
        controller.displayPreference(screen)

        // Set up package manager for AppUtils.getIcon and AppEntry creation
        val packageInfo1 =
            PackageInfo().apply {
                packageName = "pkg.foo"
                applicationInfo =
                    ApplicationInfo().apply {
                        packageName = "pkg.foo"
                        flags = ApplicationInfo.FLAG_INSTALLED
                    }
            }
        val packageInfo2 =
            PackageInfo().apply {
                packageName = "pkg.bar"
                applicationInfo =
                    ApplicationInfo().apply {
                        packageName = "pkg.bar"
                        flags = ApplicationInfo.FLAG_INSTALLED
                    }
            }
        shadowOf(context.packageManager).addPackage(packageInfo1)
        shadowOf(context.packageManager).addPackage(packageInfo2)

        val app1 = AppEntry(context, packageInfo1.applicationInfo!!, 1).apply { label = "Foo" }
        val app2 = AppEntry(context, packageInfo2.applicationInfo!!, 2).apply { label = "Bar" }

        // Stub app enabled status
        personalContextManager.stub {
            on { isPersonalContextModeEnabled("pkg.foo") } doReturn true
            on { isPersonalContextModeEnabled("pkg.bar") } doReturn false
        }

        val apps = arrayListOf(app1, app2)
        controller.onRebuildComplete(apps)

        verify(category).removeAll()

        val captor = argumentCaptor<AppSwitchPreference>()
        verify(category, times(2)).addPreference(captor.capture())

        val prefs = captor.allValues
        assertThat(prefs).hasSize(2)

        assertThat(prefs[0].key).isEqualTo("pkg.foo")
        assertThat(prefs[0].title).isEqualTo("Foo")
        assertThat(prefs[0].isChecked).isTrue()

        assertThat(prefs[1].key).isEqualTo("pkg.bar")
        assertThat(prefs[1].title).isEqualTo("Bar")
        assertThat(prefs[1].isChecked).isFalse()

        // Test preference change listener
        val listener = prefs[0].onPreferenceChangeListener
        assertThat(listener).isNotNull()

        listener!!.onPreferenceChange(prefs[0], false)
        verify(personalContextManager).setPersonalContextModeEnabled("pkg.foo", false)
    }

    companion object {
        private const val KEY = "personal_context_apps"
    }
}
