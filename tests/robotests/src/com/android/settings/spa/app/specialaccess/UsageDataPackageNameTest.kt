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

import android.Manifest.permission.PACKAGE_USAGE_STATS
import android.app.AppGlobals
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.IPackageManager
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.testutils.shadow.ShadowUserManager
import com.android.settingslib.metadata.preferencesapi.types.clearCache
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.google.common.truth.Truth.assertThat
import java.lang.reflect.Proxy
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUserManager::class, UsageDataShadowAppGlobals::class])
class UsageDataPackageNameTest {

    private lateinit var context: Context
    private val packageManager = mock<PackageManager>()
    private val iPackageManager = mock<IPackageManager>()
    private lateinit var shadowUserManager: ShadowUserManager

    @Before
    fun setUp() {
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn packageManager
            }

        val userManager = context.getSystemService(UserManager::class.java)!!
        shadowUserManager = Shadow.extract(userManager)

        UsageDataShadowAppGlobals.setPackageManager(iPackageManager)
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @After
    fun cleanUp() {
        ShadowUserManager.reset()
        UsageDataShadowAppGlobals.reset()
        clearCache()
        AppListRepositoryImpl.useCaching = false
    }

    @Test
    fun getKey_excludeSystemAppsFalse_returnsCorrectKey() {
        assertThat(UsageDataPackageName(excludeSystemApps = false).getKey())
            .isEqualTo("UsageDataPackageName:all")
    }

    @Test
    fun getKey_excludeSystemAppsTrue_returnsCorrectKey() {
        assertThat(UsageDataPackageName(excludeSystemApps = true).getKey())
            .isEqualTo("UsageDataPackageName:non-system")
    }

    @Test
    fun getOptions_filtersCorrectly() {
        runBlocking {
            val app1 = buildAppInfo("package1", uid = 10101, label = "App 1")
            val app2 = buildAppInfo("package2", uid = 10102, label = "App 2")
            val app3 = buildAppInfo("package3", uid = 10103) // no permission
            val app4 = buildAppInfo("package4", uid = Process.SYSTEM_UID) // system uid
            val app5 = buildAppInfo("package5", uid = Process.ROOT_UID) // root uid

            packageManager.stub {
                on {
                    getInstalledApplicationsAsUser(
                        any<PackageManager.ApplicationInfoFlags>(),
                        anyInt(),
                    )
                } doReturn listOf(app1, app2, app3, app4, app5)
                on { getApplicationLabel(app1) } doReturn "App 1"
                on { getApplicationLabel(app2) } doReturn "App 2"
            }

            iPackageManager.stub {
                on {
                    getAppOpPermissionPackages(PACKAGE_USAGE_STATS, UserHandle.myUserId())
                } doReturn arrayOf("package1", "package2", "package4", "package5")
                on { isPackageAvailable(any(), anyInt()) } doReturn true
            }

            val options = UsageDataPackageName().getOptions(context, SettingsApiContext(context))

            assertThat(options).hasSize(2)
            assertThat(options[0].first.value).isEqualTo("package1")
            assertThat(options[0].second.value).isEqualTo("App 1")
            assertThat(options[1].first.value).isEqualTo("package2")
            assertThat(options[1].second.value).isEqualTo("App 2")
        }
    }

    private fun buildAppInfo(
        packageNameString: String,
        uid: Int,
        label: String? = null,
    ): ApplicationInfo =
        ApplicationInfo().apply {
            packageName = packageNameString
            sourceDir = "/data/app/$packageNameString"
            flags = 0
            this.uid = uid
            if (label != null) {
                nonLocalizedLabel = label
            }
        }
}

@Implements(AppGlobals::class)
class UsageDataShadowAppGlobals {
    companion object {
        private var actualPackageManager: IPackageManager? = null

        private val proxyPackageManager: IPackageManager =
            Proxy.newProxyInstance(
                IPackageManager::class.java.classLoader,
                arrayOf(IPackageManager::class.java),
            ) { _, method, args ->
                val pm = actualPackageManager
                if (pm != null) {
                    method.invoke(pm, *(args ?: emptyArray()))
                } else {
                    when (method.returnType) {
                        Boolean::class.java -> false
                        Int::class.java -> 0
                        Long::class.java -> 0L
                        else -> null
                    }
                }
            } as IPackageManager

        @JvmStatic @Implementation fun getPackageManager(): IPackageManager = proxyPackageManager

        fun setPackageManager(pm: IPackageManager?) {
            actualPackageManager = pm
        }

        fun reset() {
            actualPackageManager = null
        }
    }
}
