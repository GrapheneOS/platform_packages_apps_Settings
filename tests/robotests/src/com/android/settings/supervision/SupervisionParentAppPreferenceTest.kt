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
package com.android.settings.supervision

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.supervision.SupervisionParentAppPreference.Companion.KEY
import com.android.settings.supervision.ipc.PreferenceData
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.widget.CardPreference
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@ExperimentalCoroutinesApi
@RunWith(AndroidJUnit4::class)
class SupervisionParentAppPreferenceTest {
    private val mockPackageManager: PackageManager = mock()
    private val context: Context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getPackageManager() = mockPackageManager
        }
    private val preference = spy(CardPreference(context))

    private var preferenceData: PreferenceData? = null

    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val preferenceLifecycleContext: PreferenceLifecycleContext = mock {
        on { lifecycleScope }.thenReturn(testScope)
        on { packageManager }.thenReturn(mockPackageManager)
        on { findPreference<Preference>(any()) }.thenReturn(preference)
    }
    private val preferenceDataProvider: PreferenceDataProvider = mock {
        onBlocking { getPreferenceData(any()) }
            .thenAnswer {
                when (preferenceData) {
                    null -> mapOf<String, PreferenceData>()
                    else -> mapOf(KEY to preferenceData)
                }
            }
    }
    private val isSupervisorAccountProvider: IsSupervisorAccountProvider = mock {
        onBlocking { getIsSupervisorAccount() }.thenReturn(true)
        on { getCachedIsSupervisorAccount() }.thenReturn(true)
    }

    @Test
    fun onResume_setTitle() = testScope.runTest {
        val title = "test title"
        preferenceData = PreferenceData(title = title)

        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        parentPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        parentPreference.bind(preference, mock())

        assertThat(preference.title).isEqualTo(title)
    }

    @Test
    fun onResume_setSummary() = testScope.runTest {
        val summary = "test summary"
        preferenceData = PreferenceData(summary = summary)
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        parentPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        parentPreference.bind(preference, mock())

        assertThat(preference.summary).isEqualTo(summary)
    }

    @Test
    fun onResume_loadingIconSetFromSupervisionPackage() = testScope.runTest {
        preferenceData = PreferenceData(icon = 123)
        preferenceDataProvider.stub { on { packageName } doReturn "test.package" }
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        parentPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        parentPreference.bind(preference, mock())
    }

    @Test
    fun onResume_emptyPreferenceData_preferenceIsHidden() = testScope.runTest {
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        preferenceData = null

        parentPreference.onResume(preferenceLifecycleContext)

        verify(preferenceLifecycleContext, times(1)).notifyPreferenceChange(KEY)
        parentPreference.bind(preference, mock())

        assertThat(preference.isVisible).isFalse()
        verify(mockPackageManager, never())
            .queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>())
    }

    @Test
    fun onResume_noActivitiesCanHandleIntent_preferenceIsHidden() = testScope.runTest {
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        preferenceData = PreferenceData(action = "Test Action", intentData = "url")

        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                .thenReturn(emptyList())
        }

        parentPreference.onResume(preferenceLifecycleContext)

        verify(preferenceLifecycleContext, times(2))
            .notifyPreferenceChange(KEY) // will trigger binding
        parentPreference.bind(preference, mock())

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun onResume_validIntent_hasActivityToHandleIntent_preferenceIsVisible_validIntentCreated() =
        testScope.runTest {
            val parentPreference =
                SupervisionParentAppPreference(
                    preferenceDataProvider,
                    isSupervisorAccountProvider,
                    testDispatcher,
                )
            val intentData = "https://www.familylink.com"
            preferenceData =
                PreferenceData(
                    title = "Test Title",
                    action = "Test Action",
                    intentData = intentData,
                )

            mockPackageManager.stub {
                on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                    .thenReturn(listOf(ResolveInfo()))
            }

            parentPreference.onResume(preferenceLifecycleContext)

            verify(preferenceLifecycleContext, times(2))
                .notifyPreferenceChange(KEY) // will trigger binding
            parentPreference.bind(preference, mock())
            verify(preference, atLeastOnce())
                .setAdditionalAction(
                    null as Drawable?,
                    context.getString(R.string.supervision_parent_apps_link_content_description),
                    null,
                )

            assertThat(preference.isVisible).isTrue()
            val intent = preference.intent!!
            assertThat(intent.action).isEqualTo("Test Action")
            assertThat(intent.data).isEqualTo(intentData.toUri())
        }

    @Test
    fun onResume_notifyParentOnVisibilityChange() = testScope.runTest {
        val intentData = "https://www.familylink.com"
        preferenceData =
            PreferenceData(title = "Test Title", action = "Test Action", intentData = intentData)

        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                .thenReturn(listOf(ResolveInfo()))
        }
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        parentPreference.onCreate(preferenceLifecycleContext)
        parentPreference.onResume(preferenceLifecycleContext)
        parentPreference.bind(preference, mock())
        verify(preferenceLifecycleContext, times(1))
            .notifyPreferenceChange(
                SupervisionDashboardScreen.AVAILABLE_PARENT_SUPERVISION_APPS_GROUP
            )
    }

    @Test
    fun onResume_isSupervisorAccount_notCached_preferenceIsVisible() = testScope.runTest {
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        preferenceData =
            PreferenceData(
                title = "Test",
                action = "Test Action",
                intentData = "https://www.familylink.com",
            )
        isSupervisorAccountProvider.stub {
            on { getCachedIsSupervisorAccount() } doReturn null
            onBlocking { getIsSupervisorAccount() } doReturn true
        }
        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                .thenReturn(listOf(ResolveInfo()))
        }

        parentPreference.onResume(preferenceLifecycleContext)

        verify(preferenceLifecycleContext, times(1)).notifyPreferenceChange(KEY)
        verify(preferenceDataProvider, times(1)).getPreferenceData(any())

        parentPreference.bind(preference, mock())
        assertThat(preference.isVisible).isTrue()
    }

    @Test
    fun onResume_notSupervisorAccount_updateIsSupervisorAccountCachedValue_preferenceIsHidden() =
        testScope.runTest {
            val parentPreference =
                SupervisionParentAppPreference(
                    preferenceDataProvider,
                    isSupervisorAccountProvider,
                    testDispatcher,
                )
            preferenceData =
                PreferenceData(
                    title = "Test",
                    action = "Test Action",
                    intentData = "https://www.familylink.com",
                )
            isSupervisorAccountProvider.stub {
                on { getCachedIsSupervisorAccount() } doReturn true
                onBlocking { getIsSupervisorAccount() } doReturn false
            }

            parentPreference.onResume(preferenceLifecycleContext)

            verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
            verify(preferenceDataProvider, never()).getPreferenceData(any())

            parentPreference.bind(preference, mock())
            assertThat(preference.isVisible).isFalse()
        }

    @Test
    fun onResume_notSupervisorAccount_freshIsSupervisorAccountMatchesCached_preferenceIsHidden() =
        testScope.runTest {
            val parentPreference =
                SupervisionParentAppPreference(
                    preferenceDataProvider,
                    isSupervisorAccountProvider,
                    testDispatcher,
                )
            preferenceData =
                PreferenceData(
                    title = "Test",
                    action = "Test Action",
                    intentData = "https://www.familylink.com",
                )
            isSupervisorAccountProvider.stub {
                on { getCachedIsSupervisorAccount() } doReturn false
                onBlocking { getIsSupervisorAccount() } doReturn false
            }

            parentPreference.onResume(preferenceLifecycleContext)

            verify(preferenceLifecycleContext, never()).notifyPreferenceChange(KEY)
            verify(preferenceDataProvider, never()).getPreferenceData(any())

            parentPreference.bind(preference, mock())
            assertThat(preference.isVisible).isFalse()
        }

    @Test
    fun createWidget_bindViewHolder_replacesAccessibilityClickAction() {
        val parentPreference =
            SupervisionParentAppPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        val widget = parentPreference.createWidget(context)
        val view = LayoutInflater.from(context).inflate(widget.layoutResource, null)
        val holder = PreferenceViewHolder.createInstanceForTests(view)

        widget.onBindViewHolder(holder)

        val info = AccessibilityNodeInfoCompat.obtain()
        try {
            ViewCompat.onInitializeAccessibilityNodeInfo(holder.itemView, info)
            val clickAction =
                info.actionList.firstOrNull { it.id == AccessibilityNodeInfoCompat.ACTION_CLICK }
            assertThat(clickAction?.label)
                .isEqualTo(context.getString(R.string.supervision_click_action_content_description))
        } finally {
            info.recycle()
        }
    }
}
