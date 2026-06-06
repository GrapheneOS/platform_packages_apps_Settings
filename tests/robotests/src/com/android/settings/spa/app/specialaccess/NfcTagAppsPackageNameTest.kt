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

package com.android.settings.spa.app.specialaccess

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.UserHandle
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.testutils.shadow.ShadowNfcAdapter
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUserManager::class, ShadowNfcAdapter::class])
class NfcTagAppsPackageNameTest {

    private lateinit var context: Context
    private lateinit var settingsApiContext: SettingsApiContext
    private val packageManager = mock<PackageManager>()
    private lateinit var shadowUserManager: ShadowUserManager
    private lateinit var shadowNfcAdapter: ShadowNfcAdapter

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }
        settingsApiContext = SettingsApiContext(context)

        val userManager = context.getSystemService(UserManager::class.java)!!
        shadowUserManager = Shadow.extract(userManager)
        shadowNfcAdapter = Shadow.extract(NfcAdapter.getDefaultAdapter(context))

        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @After
    fun cleanUp() {
        ShadowUserManager.reset()
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    fun getKey_excludeSystemAppsFalse_returnsCorrectKey() {
        assertThat(NfcTagAppsPackageName(excludeSystemApps = false).getKey())
            .isEqualTo("NfcTagAppsPackageName:all")
    }

    @Test
    fun getKey_excludeSystemAppsTrue_returnsCorrectKey() {
        assertThat(NfcTagAppsPackageName(excludeSystemApps = true).getKey())
            .isEqualTo("NfcTagAppsPackageName:non-system")
    }

    @Test
    fun getOptions_featureNotSupported_returnsEmpty() {
        runBlocking {
            shadowNfcAdapter.setTagIntentAppPreferenceSupported(false)

            val options = NfcTagAppsPackageName().getOptions(context, settingsApiContext)

            assertThat(options).isEmpty()
        }
    }

    @Test
    fun getOptions_filtersCorrectly() {
        runBlocking {
            val app1 = buildAppInfo("package1")
            val app2 = buildAppInfo("package2")
            val app3 = buildAppInfo("package3") // not supported

            val pkg1 = buildPackageInfo("package1")
            val pkg2 = buildPackageInfo("package2")
            val pkg3 = buildPackageInfo("package3")

            packageManager.stub {
                on {
                    getInstalledApplicationsAsUser(
                        any<PackageManager.ApplicationInfoFlags>(),
                        anyInt(),
                    )
                } doReturn listOf(app1, app2, app3)
                on {
                    getInstalledPackagesAsUser(any<PackageManager.PackageInfoFlags>(), anyInt())
                } doReturn listOf(pkg1, pkg2, pkg3)
            }

            shadowNfcAdapter.setTagIntentAppPreferenceSupported(true)
            shadowNfcAdapter.setTagIntentAppPreferenceForUser(
                UserHandle.myUserId(),
                mapOf("package1" to true, "package2" to false),
            )

            val options = NfcTagAppsPackageName().getOptions(context, settingsApiContext)

            val packageNames = options.map { it.first.value }
            assertThat(packageNames).containsExactly("package1", "package2")
        }
    }

    private fun buildAppInfo(packageNameString: String): ApplicationInfo =
        ApplicationInfo().apply {
            packageName = packageNameString
            sourceDir = "/data/app/$packageNameString"
            flags = 0
        }

    private fun buildPackageInfo(packageNameString: String): PackageInfo =
        PackageInfo().apply { packageName = packageNameString }
}
