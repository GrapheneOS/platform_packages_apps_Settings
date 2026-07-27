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

package com.android.settings.applications

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.IPackageManager
import android.content.pm.PackageInfo
import android.content.pm.UserInfo
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.applications.AppStateAppOpsBridge.PermissionState
import com.android.settingslib.applications.ApplicationsState.AppEntry
import com.android.settingslib.applications.ApplicationsState.AppFilter
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowAppOpsManager

@RunWith(RobolectricTestRunner::class)
class AppStateManageContactsBridgeTest {

    private lateinit var mContext: Context

    @Mock
    private lateinit var mPackageManagerService: IPackageManager

    @Mock
    private lateinit var mAppEntry: AppEntry

    private lateinit var mFilter: AppFilter
    private lateinit var mShadowAppOpsManager: ShadowAppOpsManager

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        mContext = ApplicationProvider.getApplicationContext()
        val userManager = mContext.getSystemService(UserManager::class.java)
        Shadows.shadowOf(userManager).addUser(0, "owner", UserInfo.FLAG_ADMIN or UserInfo.FLAG_PRIMARY)
        val appOpsManager = mContext.getSystemService(AppOpsManager::class.java)
        mShadowAppOpsManager = Shadows.shadowOf(appOpsManager)
        mFilter = AppStateManageContactsBridge.FILTER_MANAGE_CONTACTS
    }

    @Test
    fun filterApp_extraInfoNotNull_returnsTrue() {
        mAppEntry.extraInfo = PermissionState("com.example.app", null)
        assertThat(mFilter.filterApp(mAppEntry)).isTrue()
    }

    @Test
    fun filterApp_extraInfoNull_returnsFalse() {
        mAppEntry.extraInfo = null
        assertThat(mFilter.filterApp(mAppEntry)).isFalse()
    }

    @Test
    fun getPermissionInfo_updatesAppOpMode() {
        val pkgInfo = PackageInfo().apply {
            packageName = "com.example.app"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.app"
                uid = 1000
            }
            requestedPermissions = arrayOf(Manifest.permission.MANAGE_CONTACTS)
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        }
        `when`(mPackageManagerService.getPackageInfo(anyString(), anyLong(), anyInt()))
            .thenReturn(pkgInfo)

        Shadows.shadowOf(mContext.packageManager).addPackage(pkgInfo)
        mShadowAppOpsManager.setMode(AppOpsManager.OPSTR_MANAGE_CONTACTS, 1000, "com.example.app", AppOpsManager.MODE_ALLOWED)

        val bridge = AppStateManageContactsBridge(mContext, null, null, mPackageManagerService)

        val ps = bridge.getPermissionInfo("com.example.app", 1000)
        assertThat(ps).isNotNull()
        assertThat(ps.appOpMode).isEqualTo(AppOpsManager.MODE_ALLOWED)
    }

    @Test
    fun updateExtraInfo_setsExtraInfoOnAppEntry() {
        val pkgInfo = PackageInfo().apply {
            packageName = "com.example.app"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.app"
                uid = 1000
            }
            requestedPermissions = arrayOf(Manifest.permission.MANAGE_CONTACTS)
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        }
        `when`(mPackageManagerService.getPackageInfo(anyString(), anyLong(), anyInt()))
            .thenReturn(pkgInfo)

        Shadows.shadowOf(mContext.packageManager).addPackage(pkgInfo)
        mShadowAppOpsManager.setMode(AppOpsManager.OPSTR_MANAGE_CONTACTS, 1000, "com.example.app", AppOpsManager.MODE_ERRORED)

        val bridge = AppStateManageContactsBridge(mContext, null, null, mPackageManagerService)

        val entry = AppEntry(mContext, pkgInfo.applicationInfo, 0)

        bridge.updateExtraInfo(entry, "com.example.app", 1000)
        assertThat(entry.extraInfo).isInstanceOf(PermissionState::class.java)
        val ps = entry.extraInfo as PermissionState
        assertThat(ps.appOpMode).isEqualTo(AppOpsManager.MODE_ERRORED)
    }
}
