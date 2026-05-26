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
package com.android.settings.supervision

import android.app.supervision.flags.Flags
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.platform.test.annotations.EnableFlags
import androidx.core.net.toUri
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.supervision.SupervisionPromoFooterPreference.Companion.KEY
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
class SupervisionPromoFooterPreferenceTest {
    private val mockPackageManager: PackageManager = mock()
    private val context: Context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getPackageManager() = mockPackageManager
        }
    private val preference = spy(CardPreference(context))

    private var preferenceData: PreferenceData? = null

    private var isSupervisorAccount: Boolean = false
    private var isSupervisorAccountCached: Boolean? = false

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
        onBlocking { getIsSupervisorAccount() }.thenReturn(false)
        on { getCachedIsSupervisorAccount() }.thenReturn(null)
    }

    @Test
    fun onResume_setTitle() = testScope.runTest {
        val title = "test title"
        preferenceData = PreferenceData(title = title)

        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        promoPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        promoPreference.bind(preference, mock())

        assertThat(preference.title).isEqualTo(title)
    }

    @Test
    fun onResume_setSummary() = testScope.runTest {
        val summary = "test summary"
        preferenceData = PreferenceData(summary = summary)

        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        promoPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        promoPreference.bind(preference, mock())

        assertThat(preference.summary).isEqualTo(summary)
    }

    @Test
    fun onResume_loadingIconSetFromSupervisionPackage() = testScope.runTest {
        preferenceData = PreferenceData(icon = 123)
        preferenceDataProvider.stub { on { packageName } doReturn "test.package" }
        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        promoPreference.onResume(preferenceLifecycleContext)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        promoPreference.bind(preference, mock())
    }

    @Test
    fun onResume_emptyPreferenceData_preferenceIsHidden() = testScope.runTest {
        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        preferenceData = null

        promoPreference.onResume(preferenceLifecycleContext)

        verify(preferenceLifecycleContext, times(1))
            .notifyPreferenceChange(KEY) // will trigger binding
        promoPreference.bind(preference, mock())

        assertThat(preference.isVisible).isFalse()
        verify(mockPackageManager, never())
            .queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>())
    }

    @Test
    fun onResume_noActivitiesCanHandleIntent_preferenceIsHidden() = testScope.runTest {
        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )
        preferenceData = PreferenceData(action = "Test Action", intentData = "url")

        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                .thenReturn(emptyList())
        }

        promoPreference.onResume(preferenceLifecycleContext)

        verify(preferenceLifecycleContext, times(2))
            .notifyPreferenceChange(KEY) // will trigger binding
        promoPreference.bind(preference, mock())

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun onResume_validIntent_hasActivityToHandleIntent_preferenceIsVisible_validIntentCreated() =
        testScope.runTest {
            val promoPreference =
                SupervisionPromoFooterPreference(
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

            promoPreference.onResume(preferenceLifecycleContext)

            verify(preferenceLifecycleContext, times(2))
                .notifyPreferenceChange(KEY) // will trigger binding
            promoPreference.bind(preference, mock())
            verify(preference, atLeastOnce()).setAdditionalAction(
                null,
                context.getString(R.string.supervision_promo_footer_action_button_description),
            ) {
                it.performClick()
            }

            assertThat(preference.isVisible).isTrue()
            val intent = preference.intent!!
            assertThat(intent.action).isEqualTo("Test Action")
            assertThat(intent.data).isEqualTo(intentData.toUri())
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_UI_UPDATES)
    fun onResume_notifyParentOnVisibilityChange() = testScope.runTest {
        val promoPreference =
            SupervisionPromoFooterPreference(
                preferenceDataProvider,
                isSupervisorAccountProvider,
                testDispatcher,
            )

        val intentData = "https://www.familylink.com"
        preferenceData =
            PreferenceData(title = "Test Title", action = "Test Action", intentData = intentData)

        mockPackageManager.stub {
            on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                .thenReturn(listOf(ResolveInfo()))
        }
        promoPreference.onCreate(preferenceLifecycleContext)
        promoPreference.onResume(preferenceLifecycleContext)
        promoPreference.bind(preference, mock())
        verify(preferenceLifecycleContext, times(1))
            .notifyPreferenceChange(SupervisionDashboardScreen.AVAILABLE_SUPERVISION_APPS_GROUP)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onResume_isSupervisorAccount_notCached_preferenceIsHidden() = testScope.runTest {
        val promoPreference =
            SupervisionPromoFooterPreference(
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

        promoPreference.onResume(preferenceLifecycleContext)

        // Only fresh isSupervisorAccountupdate triggers notify (cached was null)
        verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
        verify(preferenceDataProvider, never()).getPreferenceData(any())

        promoPreference.bind(preference, mock())
        assertThat(preference.title).isNull()
        assertThat(preference.summary).isNull()
        assertThat(preference.isVisible).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onResume_isSupervisorAccount_updateIsSupervisorAccountCachedValue_triggersNotifyTwice_preferenceIsVisible() =
        testScope.runTest {
            val promoPreference =
                SupervisionPromoFooterPreference(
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
                onBlocking { getIsSupervisorAccount() } doReturn true
            }

            promoPreference.onResume(preferenceLifecycleContext)

            // Cached isSupervisorAccount triggers one, fresh value update triggers another.
            verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
            verify(preferenceDataProvider, never()).getPreferenceData(any())

            promoPreference.bind(preference, mock())
            assertThat(preference.title).isNull()
            assertThat(preference.summary).isNull()
            assertThat(preference.isVisible).isFalse()
        }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onResume_notSupervisorAccount_freshIsSupervisorAccountMatchesCached_preferenceIsVisible() =
        testScope.runTest {
            val promoPreference =
                SupervisionPromoFooterPreference(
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
            mockPackageManager.stub {
                on { queryIntentActivitiesAsUser(any(), any<Int>(), any<Int>()) }
                    .thenReturn(listOf(ResolveInfo()))
            }

            promoPreference.onResume(preferenceLifecycleContext)

            verify(preferenceLifecycleContext, times(2)).notifyPreferenceChange(KEY)
            verify(preferenceDataProvider, times(1)).getPreferenceData(any())

            promoPreference.bind(preference, mock())
            assertThat(preference.title).isEqualTo("Test")
            assertThat(preference.intent).isNotNull()
            assertThat(preference.isVisible).isTrue()
        }
}
