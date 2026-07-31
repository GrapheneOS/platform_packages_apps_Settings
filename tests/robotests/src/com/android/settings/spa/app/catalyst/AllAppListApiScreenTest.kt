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

package com.android.settings.spa.app.catalyst

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ApplicationInfoFlags
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.spa.app.AllAppListPageProvider
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.MissingPermissionException
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.eq
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.Shadows

@RunWith(AndroidJUnit4::class)
class AllAppListApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private val packageManager = mock<PackageManager>()
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.QUERY_ALL_PACKAGES)
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }
        clearCache()
        AppListRepositoryImpl.useCaching = false
        tester = ApiTester(AllAppListApiScreen(), context)
    }

    @After
    fun cleanUp() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.QUERY_ALL_PACKAGES)
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_APPS)
        val screen = AllAppListApiScreen()
        assertThat(screen.key).isEqualTo(AllAppListApiScreen.KEY)
        assertThat(screen.topLevelSettingsCategory).isEqualTo(Category.APPS)
        assertThat(screen.spaRoutePrefix).isEqualTo(AllAppListPageProvider.name)
        assertThat(screen.purpose).isEqualTo(R.string.see_all_apps_purpose)
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_packageNames_returnsPackageNamesList() {
        val app1 =
            ApplicationInfo().apply {
                packageName = "com.example.app1"
                nonLocalizedLabel = "App One"
            }
        val app2 =
            ApplicationInfo().apply {
                packageName = "com.example.app2"
                nonLocalizedLabel = "App Two"
            }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(app1, app2)
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_PACKAGE_NAMES)
        assertThat(result).isNotNull()
        assertThat(result).containsExactly("com.example.app1", "com.example.app2").inOrder()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_packageNames_emptyList_returnsEmptyList() {
        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                emptyList()
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_PACKAGE_NAMES)
        assertThat(result).isNotNull()
        assertThat(result).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appName_returnsAppNamesList() {
        val app1 =
            ApplicationInfo().apply {
                packageName = "com.example.app1"
                nonLocalizedLabel = "App One"
            }
        val app2 =
            ApplicationInfo().apply {
                packageName = "com.example.app2"
                nonLocalizedLabel = "App Two"
            }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(app1, app2)
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_NAMES)
        assertThat(result).isNotNull()
        assertThat(result)
            .containsExactly("com.example.app1:App One", "com.example.app2:App Two")
            .inOrder()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appName_emptyList_returnsEmptyList() {
        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                emptyList()
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_NAMES)
        assertThat(result).isNotNull()
        assertThat(result).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_returnsAppVersionsList() {
        val app1 =
            ApplicationInfo().apply {
                packageName = "com.example.app1"
                nonLocalizedLabel = "App One"
            }
        val app2 =
            ApplicationInfo().apply {
                packageName = "com.example.app2"
                nonLocalizedLabel = "App Two"
            }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(app1, app2)
            on { getPackageInfo(eq("com.example.app1"), anyInt()) } doReturn
                PackageInfo().apply {
                    packageName = "com.example.app1"
                    versionName = "1.0.0"
                }
            on { getPackageInfo(eq("com.example.app2"), anyInt()) } doReturn
                PackageInfo().apply {
                    packageName = "com.example.app2"
                    versionName = "2.0.0"
                }
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_VERSIONS)
        assertThat(result).isNotNull()
        assertThat(result)
            .containsExactly("com.example.app1:1.0.0", "com.example.app2:2.0.0")
            .inOrder()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_emptyList_returnsEmptyList() {
        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                emptyList()
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_VERSIONS)
        assertThat(result).isNotNull()
        assertThat(result).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_nullVersion_returnsEmptyVersionString() {
        val app =
            ApplicationInfo().apply {
                packageName = "com.example.app"
                nonLocalizedLabel = "Example App"
            }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(app)
            on { getPackageInfo(eq("com.example.app"), anyInt()) } doReturn
                PackageInfo().apply {
                    packageName = "com.example.app"
                    versionName = null
                }
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_VERSIONS)
        assertThat(result).isNotNull()
        assertThat(result).containsExactly("com.example.app:")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_missingPackageInfo_returnsEmptyVersionString() {
        val app =
            ApplicationInfo().apply {
                packageName = "com.example.app"
                nonLocalizedLabel = "Example App"
            }

        packageManager.stub {
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(app)
            on { getPackageInfo(eq("com.example.app"), anyInt()) } doReturn null
        }

        val result = tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_VERSIONS)
        assertThat(result).isNotNull()
        assertThat(result).containsExactly("com.example.app:")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_packageNames_hasQueryAllPackagesReadPermission() {
        val screen = AllAppListApiScreen()
        val pref = screen.preferences.first { it.key == AllAppListApiScreen.PRF_KEY_PACKAGE_NAMES }
        assertThat(pref.getReadPermissions(context))
            .isEqualTo(Permissions.allOf(Manifest.permission.QUERY_ALL_PACKAGES))
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_packageNames_missingPermission_throwsException() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .denyPermissions(Manifest.permission.QUERY_ALL_PACKAGES)

        assertFailsWith<MissingPermissionException> {
            tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_PACKAGE_NAMES)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appName_hasQueryAllPackagesReadPermission() {
        val screen = AllAppListApiScreen()
        val pref = screen.preferences.first { it.key == AllAppListApiScreen.PRF_KEY_APP_NAMES }
        assertThat(pref.getReadPermissions(context))
            .isEqualTo(Permissions.allOf(Manifest.permission.QUERY_ALL_PACKAGES))
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appName_missingPermission_throwsException() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .denyPermissions(Manifest.permission.QUERY_ALL_PACKAGES)

        assertFailsWith<MissingPermissionException> {
            tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_NAMES)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_hasQueryAllPackagesReadPermission() {
        val screen = AllAppListApiScreen()
        val pref = screen.preferences.first { it.key == AllAppListApiScreen.PRF_KEY_APP_VERSIONS }
        assertThat(pref.getReadPermissions(context))
            .isEqualTo(Permissions.allOf(Manifest.permission.QUERY_ALL_PACKAGES))
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun preference_appVersion_missingPermission_throwsException() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .denyPermissions(Manifest.permission.QUERY_ALL_PACKAGES)

        assertFailsWith<MissingPermissionException> {
            tester.get<List<String>>(AllAppListApiScreen.PRF_KEY_APP_VERSIONS)
        }
    }
}
