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

package com.android.settings.network

import android.app.Application
import android.app.settings.SettingsEnums.AIRPLANE_MODE_SETTINGS
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.CompanionDeviceManager
import android.companion.CompanionDeviceManager.FEATURE_CROSS_DEVICE_SYNC
import android.companion.CompanionDeviceManager.FLAG_AIRPLANE_MODE
import android.companion.Flags.FLAG_ENABLE_DATA_SYNC
import android.content.Context.COMPANION_DEVICE_SERVICE
import android.os.PersistableBundle
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Global
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.ext.truth.content.IntentSubject.assertThat
import com.android.server.connectivity.Flags.FLAG_SYNC_AIRPLANE_MODE_WITH_WATCHES
import com.android.settings.R
import com.android.settings.Settings.AirplaneModeSettingsActivity
import com.android.settings.Settings.NetworkDashboardActivity
import com.android.settings.SettingsActivity.EXTRA_FRAGMENT_ARG_KEY
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceMetadata
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl

@RunWith(AndroidJUnit4::class)
class AirplaneModeSettingsScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val screen = AirplaneModeSettingsScreen(context)
    private val lifecycleContext =
        mock<PreferenceLifecycleContext> {
            on { requirePreference<Preference>(AirplaneModeSettingsScreen.KEY) } doReturn
                mock<Preference>()
        }
    private val mockCompanionDeviceManager =
        mock<CompanionDeviceManager> {
            on { getLocalMetadata(UserHandle.USER_ALL) } doReturn PersistableBundle()
        }

    @Before
    fun setUp() {
        Shadow.extract<ShadowContextImpl>(context.baseContext)
            .setSystemService(COMPANION_DEVICE_SERVICE, mockCompanionDeviceManager)
    }

    @Test
    fun key() {
        assertThat(screen.key).isEqualTo(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun getTitle_isAirplaneMode() {
        assertThat(screen.title).isEqualTo(R.string.airplane_mode)
    }

    @Test
    fun getHighlightMenuKey() {
        assertThat(screen.highlightMenuKey).isEqualTo(R.string.menu_key_network)
    }

    @Test
    fun getMetricsCategory() {
        assertThat(screen.metricsCategory).isEqualTo(AIRPLANE_MODE_SETTINGS)
    }

    @Test
    @EnableFlags(FLAG_SYNC_AIRPLANE_MODE_WITH_WATCHES, FLAG_ENABLE_DATA_SYNC)
    fun hasPairedWatch_isAvailable() {
        addWatchAssociation()

        assertThat(screen.isAvailable(context)).isTrue()
    }

    @Test
    @EnableFlags(FLAG_SYNC_AIRPLANE_MODE_WITH_WATCHES, FLAG_ENABLE_DATA_SYNC)
    fun noPairedWatch_isNotAvailable() {
        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_DATA_SYNC)
    @DisableFlags(FLAG_SYNC_AIRPLANE_MODE_WITH_WATCHES)
    fun apmFlagDisabled_isNotAvailable() {
        addWatchAssociation()

        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_SYNC_AIRPLANE_MODE_WITH_WATCHES)
    @DisableFlags(FLAG_ENABLE_DATA_SYNC)
    fun dataSyncFlagDisabled_isNotAvailable() {
        addWatchAssociation()

        assertThat(screen.isAvailable(context)).isFalse()
    }

    fun screen_isIndexable() {
        assertThat(screen.indexable).isTrue()
    }

    @Test
    fun getLaunchIntent_correctActivity() {
        val intent = screen.getLaunchIntent(context, null)

        assertThat(intent).hasComponentClass(AirplaneModeSettingsActivity::class.java.name)
    }

    @Test
    fun getLaunchIntent_syncPreference_correctActivity() {
        val intent =
            screen.getLaunchIntent(
                context,
                mock<PreferenceMetadata> { on { key } doReturn AirplaneModeSyncPreference.KEY },
            )

        assertThat(intent).hasComponentClass(AirplaneModeSettingsActivity::class.java.name)
        assertThat(intent)
            .extras()
            .string(EXTRA_FRAGMENT_ARG_KEY)
            .isEqualTo(AirplaneModeSyncPreference.KEY)
    }

    @Test
    fun getLaunchIntent_settingsScreenPreference_correctActivity() {
        val intent =
            screen.getLaunchIntent(
                context,
                mock<PreferenceMetadata> { on { key } doReturn AirplaneModeSettingsScreen.KEY },
            )

        assertThat(intent).hasComponentClass(NetworkDashboardActivity::class.java.name)
        assertThat(intent)
            .extras()
            .string(EXTRA_FRAGMENT_ARG_KEY)
            .isEqualTo(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun getPreferenceHierarchy_returnsCorrectHierarchy() {
        val hierarchy = screen.getPreferenceHierarchy(context, TestScope())

        val keys = mutableListOf<String>()
        hierarchy.forEach { preference -> keys.add(preference.metadata.key) }

        assertThat(keys)
            .containsExactly(
                AirplaneModePreference.KEY, // main switch
                AirplaneModeSyncPreference.KEY,
                AirplaneModeSettingsFooter.KEY,
            )
            .inOrder()
    }

    @Test
    fun storage_returnsDataStore() {
        assertThat(screen.storage(context)).isNotNull()
    }

    @Test
    fun onCreate_isEntryPoint_notifiedForAirplaneModeChanges() {
        lifecycleContext.stub { on { preferenceScreenKey } doReturn NetworkDashboardScreen.KEY }

        screen.onCreate(lifecycleContext)
        shadowOf(context.contentResolver).getContentObservers(Global.getUriFor("")).forEach {
            it.onChange(true, Global.getUriFor(AirplaneModePreference.STORAGE_KEY))
        }

        verify(lifecycleContext).notifyPreferenceChange(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun onCreate_isEntryPoint_notNotifiedForNonAirplaneModeChanges() {
        lifecycleContext.stub { on { preferenceScreenKey } doReturn NetworkDashboardScreen.KEY }

        screen.onCreate(lifecycleContext)
        shadowOf(context.contentResolver).getContentObservers(Global.getUriFor("")).forEach {
            it.onChange(true, Global.getUriFor("some_other_setting"))
        }

        verify(lifecycleContext, never()).notifyPreferenceChange(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun onCreate_isNotEntryPoint_notNotifiedForAirplaneModeChanges() {
        lifecycleContext.stub { on { preferenceScreenKey } doReturn AirplaneModeSettingsScreen.KEY }

        screen.onCreate(lifecycleContext)
        shadowOf(context.contentResolver).getContentObservers(Global.getUriFor("")).forEach {
            it.onChange(true, Global.getUriFor(AirplaneModePreference.STORAGE_KEY))
        }

        verify(lifecycleContext, never()).notifyPreferenceChange(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun onDestroy_isEntryPoint_observerRemoved() {
        lifecycleContext.stub { on { preferenceScreenKey } doReturn NetworkDashboardScreen.KEY }
        // Call onCreate to add the observer first
        screen.onCreate(lifecycleContext)

        screen.onDestroy(lifecycleContext)
        shadowOf(context.contentResolver).getContentObservers(Global.getUriFor("")).forEach {
            it.onChange(true, Global.getUriFor(AirplaneModePreference.STORAGE_KEY))
        }

        verify(lifecycleContext, never()).notifyPreferenceChange(AirplaneModeSettingsScreen.KEY)
    }

    @Test
    fun onDestroy_isNotEntryPoint_doesNothing() {
        lifecycleContext.stub { on { preferenceScreenKey } doReturn AirplaneModeSettingsScreen.KEY }
        // Call onCreate, which should do nothing
        screen.onCreate(lifecycleContext)

        // Call onDestroy, which should also do nothing and not crash
        screen.onDestroy(lifecycleContext)
    }

    @Test
    fun footer_key_returnsCorrectKey() {
        val footer = AirplaneModeSettingsFooter()

        assertThat(footer.key).isEqualTo(AirplaneModeSettingsFooter.KEY)
    }

    @Test
    fun footer_title_returnsCorrectTitle() {
        val footer = AirplaneModeSettingsFooter()

        assertThat(footer.title).isEqualTo(R.string.airplane_mode_sync_description)
    }

    private fun addWatchAssociation() {
        val metadata =
            PersistableBundle().apply {
                putPersistableBundle(
                    FEATURE_CROSS_DEVICE_SYNC,
                    PersistableBundle().apply { putBoolean(APM_SYNC_SUPPORTED, true) },
                )
            }
        mockCompanionDeviceManager.stub {
            on { getAllAssociations(UserHandle.USER_ALL) } doReturn
                listOf(
                    AssociationInfo.Builder(1, UserHandle.myUserId(), context.packageName)
                        .setDeviceProfile(AssociationRequest.DEVICE_PROFILE_WATCH)
                        .setDisplayName("Smart Watch")
                        .setMetadata(metadata)
                        .setSystemDataSyncFlags(FLAG_AIRPLANE_MODE)
                        .build()
                )
            on { getLocalMetadata(UserHandle.USER_ALL) } doReturn metadata
        }
    }
}
