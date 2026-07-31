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
 *
 */
package com.android.settings.deviceinfo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.storage.DiskInfo
import android.os.storage.IStorageManager
import android.os.storage.StorageManager
import android.os.storage.VolumeInfo
import android.os.storage.VolumeRecord
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.DocumentsContract
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags.FLAG_ENABLE_FORMATTING_UNMOUNTABLE_VOLUMES
import com.android.settings.flags.Flags.FLAG_ENABLE_RENAME_IN_PUBLIC_VOLUME_SETTINGS
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

@RunWith(AndroidJUnit4::class)
class PublicVolumeSettingsTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val iStorageManager = mock<IStorageManager>()

    // Construct standard, real instances bypassing reflection on final fields.
    private val disk = DiskInfo(DISK_ID, 0)
    private val volume =
        VolumeInfo(VOLUME_ID, VolumeInfo.TYPE_PUBLIC, disk, null).apply {
            state = VolumeInfo.STATE_MOUNTED
            fsUuid = FS_UUID
            // Set path to a temporary folder so getPath() returns a valid File object.
            path = System.getProperty("java.io.tmpdir")
        }
    private val volumeRecord = VolumeRecord(VolumeInfo.TYPE_PUBLIC, FS_UUID)

    private val bundle = Bundle().apply { putString(VolumeInfo.EXTRA_VOLUME_ID, VOLUME_ID) }

    @Before
    fun setUp() {
        // We use ReflectionHelpers here to inject the IStorageManager into the application's
        // real StorageManager. This is necessary because StorageRenameFragment is a DialogFragment
        // that retrieves its context directly from the host Activity, bypassing our ContextWrapper.
        val realStorageManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(StorageManager::class.java)!!
        ReflectionHelpers.setField(realStorageManager, "mStorageManager", iStorageManager)

        // Mock Binder Transactions for StorageManager calls
        iStorageManager.stub {
            on { getVolumes(0) } doReturn arrayOf(volume)
            on { getDisks() } doReturn arrayOf(disk)
            on { getVolumeRecords(0) } doReturn arrayOf(volumeRecord)
        }
    }

    @Test
    @EnableFlags(FLAG_ENABLE_RENAME_IN_PUBLIC_VOLUME_SETTINGS)
    fun update_renameFlagEnabled_addsRenamePreference() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                // Arrange
                val context = ApplicationProvider.getApplicationContext<Context>()
                val renameText = context.getString(R.string.storage_menu_rename)

                // Act
                fragment.update()

                // Assert
                val preference = findPreferenceByTitle(fragment, renameText)
                assertThat(preference).isNotNull()
            }
        }
    }

    @Test
    @DisableFlags(FLAG_ENABLE_RENAME_IN_PUBLIC_VOLUME_SETTINGS)
    fun update_renameFlagDisabled_renamePreferenceNotAdded() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                // Arrange
                val context = ApplicationProvider.getApplicationContext<Context>()
                val renameText = context.getString(R.string.storage_menu_rename)

                // Act
                fragment.update()

                // Assert
                val preference = findPreferenceByTitle(fragment, renameText)
                assertThat(preference).isNull()
            }
        }
    }

    @Test
    @EnableFlags(FLAG_ENABLE_RENAME_IN_PUBLIC_VOLUME_SETTINGS)
    fun onPreferenceTreeClick_renamePreference_showsRenameDialog() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                // Arrange
                val context = ApplicationProvider.getApplicationContext<Context>()
                val renameText = context.getString(R.string.storage_menu_rename)
                val renameTitle = context.getString(R.string.storage_rename_title)
                fragment.update()
                val renamePref = findPreferenceByTitle(fragment, renameText)!!

                // Act
                fragment.onPreferenceTreeClick(renamePref)

                // Assert
                ShadowLooper.idleMainLooper()
                onView(withText(renameTitle)).inRoot(isDialog()).check(matches(isDisplayed()))
            }
        }
    }

    @Test
    @EnableFlags(FLAG_ENABLE_FORMATTING_UNMOUNTABLE_VOLUMES)
    fun onCreate_unmountableVolumeWithSettingsIntent_redirectsToFormat() {
        // Arrange
        volume.state = VolumeInfo.STATE_UNMOUNTABLE
        val intent =
            Intent(DocumentsContract.ACTION_DOCUMENT_ROOT_SETTINGS).apply {
                data = Uri.parse("$ROOT_URI_PREFIX$FS_UUID")
            }

        // Act
        val controller = Robolectric.buildActivity(FragmentActivity::class.java, intent)
        controller.create() // Stop at onCreate to mirror OS behavior gracefully
        val activity = controller.get()
        val fragment = PublicVolumeSettings()
        activity.supportFragmentManager.beginTransaction().add(fragment, null).commitNow()
        // Let the looper handle pending messages including startActivity
        ShadowLooper.idleMainLooper()

        // Assert
        val shadowActivity = Shadows.shadowOf(activity)
        val nextIntent = shadowActivity.nextStartedActivity
        assertThat(nextIntent).isNotNull()
        assertThat(nextIntent.component?.className).isEqualTo(StorageWizardInit::class.java.name)
        assertThat(nextIntent.getStringExtra(VolumeInfo.EXTRA_VOLUME_ID)).isEqualTo(VOLUME_ID)
        assertThat(activity.isFinishing).isTrue()
    }

    // Helper method to bypass Espresso's RecyclerView layout issues and check the Preference models
    // directly
    private fun findPreferenceByTitle(fragment: PublicVolumeSettings, title: String): Preference? {
        val screen = fragment.preferenceScreen ?: return null
        for (i in 0 until screen.preferenceCount) {
            val pref = screen.getPreference(i)
            if (pref.title == title) return pref
        }
        return null
    }

    // Launch fragment with a valid theme and arguments
    private fun launchFragment() =
        launchFragmentInContainer<PublicVolumeSettings>(
            fragmentArgs = bundle,
            themeResId = R.style.Theme_SubSettings,
        )

    private companion object {
        const val VOLUME_ID = "public_volume"
        const val DISK_ID = "disk_id"
        const val FS_UUID = "uuid_test"
        const val ROOT_URI_PREFIX = "content://com.android.externalstorage.documents/root/"
    }
}
