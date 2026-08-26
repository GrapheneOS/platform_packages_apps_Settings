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

import android.Manifest
import android.app.AppGlobals
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.IPackageManager
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.dx.mockito.inline.extended.ExtendedMockito
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.eq
import org.mockito.Mockito.`when` as whenever
import org.mockito.MockitoSession
import org.mockito.Spy
import org.mockito.quality.Strictness

@RunWith(AndroidJUnit4::class)
class InstallUnknownAppsTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var mockSession: MockitoSession

    @Spy private val context: Context = ApplicationProvider.getApplicationContext()

    @Mock private lateinit var packageManager: PackageManager

    @Mock private lateinit var ipackageManager: IPackageManager

    @Mock private lateinit var appOpsManager: AppOpsManager

    private lateinit var listModel: InstallUnknownAppsListModel

    @Before
    fun setUp() {
        mockSession =
            ExtendedMockito.mockitoSession()
                .initMocks(this)
                .mockStatic(AppGlobals::class.java)
                .strictness(Strictness.LENIENT)
                .startMocking()

        whenever(context.packageManager).thenReturn(packageManager)
        whenever(context.getSystemService(Context.APP_OPS_SERVICE)).thenReturn(appOpsManager)
        whenever(AppGlobals.getPackageManager()).thenReturn(ipackageManager)
        whenever(
                ipackageManager.getAppOpPermissionPackages(
                    eq(Manifest.permission.REQUEST_INSTALL_PACKAGES),
                    anyInt(),
                )
            )
            .thenReturn(arrayOf(PACKAGE_NAME))

        listModel = InstallUnknownAppsListModel(context)
    }

    @After
    fun tearDown() {
        mockSession.finishMocking()
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isChangeable_qualifiedRas_returnsFalse() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true)
        val record = listModel.transformItem(APP)

        assertThat(listModel.isChangeable(record)).isFalse()
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isChangeable_notRas_returnsTrue() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(false)
        val record = listModel.transformItem(APP)

        assertThat(listModel.isChangeable(record)).isTrue()
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    fun isChangeable_flagDisabled_returnsTrue() {
        whenever(packageManager.isQualifiedRegisteredAppStore(PACKAGE_NAME)).thenReturn(true)
        val record = listModel.transformItem(APP)

        assertThat(listModel.isChangeable(record)).isTrue()
    }

    private companion object {
        const val PACKAGE_NAME = "package.name"
        val APP =
            ApplicationInfo().apply {
                packageName = PACKAGE_NAME
                uid = 10001
            }
    }
}
