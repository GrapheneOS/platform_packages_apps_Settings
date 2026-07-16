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

package com.android.settings.applications.appinfo

import android.app.AppOpsManager
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.applications.AppStateAppOpsBridge
import com.android.settings.applications.AppStateManageContactsBridge
import com.android.settingslib.applications.ApplicationsState
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.ArgumentMatchers.nullable
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class ManageContactsDetailsTest {

    @Mock
    private lateinit var mSwitchPref: TwoStatePreference

    @Mock
    private lateinit var mPackageInfo: PackageInfo

    @Mock
    private lateinit var mAppStateBridge: AppStateManageContactsBridge

    @Mock
    private lateinit var mPermissionState: AppStateAppOpsBridge.PermissionState

    @Mock
    private lateinit var mAppOpsManager: AppOpsManager

    private val mContext: Context = ApplicationProvider.getApplicationContext()
    private val mFragment = ManageContactsDetails()

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        ReflectionHelpers.setField(mFragment, "mSwitchPref", mSwitchPref)
        ReflectionHelpers.setField(mFragment, "mAppBridge", mAppStateBridge)
        ReflectionHelpers.setField(mFragment, "mAppOpsManager", mAppOpsManager)
        ReflectionHelpers.setField(mFragment, "mPackageName", "com.example.app")
    }

    @Test
    fun refreshUi_noPackageInfo_shouldReturnFalseAndNoCrash() {
        assertThat(mFragment.refreshUi()).isFalse()
    }

    @Test
    fun refreshUi_noApplicationInfo_shouldReturnFalseAndNoCrash() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo)
        assertThat(mFragment.refreshUi()).isFalse()
    }

    @Test
    fun refreshUi_hasApplicationInfo_shouldReturnTrue() {
        setupPackageInfo()
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)

        assertThat(mFragment.refreshUi()).isTrue()
    }

    @Test
    fun refreshUi_permissionNotDeclared_switchPreferenceDisabled() {
        setupPackageInfo()
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)
        mPermissionState.permissionDeclared = false

        mFragment.refreshUi()
        verify(mSwitchPref).isEnabled = false
    }

    @Test
    fun refreshUi_permissionDeclared_switchPreferenceEnabled() {
        setupPackageInfo()
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)
        mPermissionState.permissionDeclared = true

        mFragment.refreshUi()
        verify(mSwitchPref).isEnabled = true
    }

    @Test
    fun refreshUi_manageContactsAllowed_switchPreferenceChecked() {
        setupPackageInfo()
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)
        `when`(mPermissionState.isPermissible).thenReturn(true)

        mFragment.refreshUi()
        verify(mSwitchPref).isChecked = true
    }

    @Test
    fun refreshUi_manageContactsDisallowed_switchPreferenceUnchecked() {
        setupPackageInfo()
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)
        `when`(mPermissionState.isPermissible).thenReturn(false)

        mFragment.refreshUi()
        verify(mSwitchPref).isChecked = false
    }

    @Test
    fun onPreferenceChange_differentPreference_returnsFalse() {
        val otherPref = Preference(mContext)
        assertThat(mFragment.onPreferenceChange(otherPref, true)).isFalse()
    }

    @Test
    fun onPreferenceChange_sameValue_doesNotSetUidMode() {
        setupPackageInfo()
        ReflectionHelpers.setField(mFragment, "mPermissionState", mPermissionState)
        `when`(mPermissionState.isPermissible).thenReturn(true)

        assertThat(mFragment.onPreferenceChange(mSwitchPref, true)).isTrue()
        verify(mAppOpsManager, never()).setUidMode(anyInt(), anyInt(), anyInt())
    }

    @Test
    fun onPreferenceChange_enablePermission_setsModeAllowed() {
        setupPackageInfo(12345)
        ReflectionHelpers.setField(mFragment, "mPermissionState", mPermissionState)
        `when`(mPermissionState.isPermissible).thenReturn(false)
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)

        assertThat(mFragment.onPreferenceChange(mSwitchPref, true)).isTrue()
        verify(mAppOpsManager).setUidMode(
            eq(AppOpsManager.OPSTR_MANAGE_CONTACTS),
            eq(12345),
            eq(AppOpsManager.MODE_ALLOWED)
        )
    }

    @Test
    fun onPreferenceChange_disablePermission_setsModeErrored() {
        setupPackageInfo(12345)
        ReflectionHelpers.setField(mFragment, "mPermissionState", mPermissionState)
        `when`(mPermissionState.isPermissible).thenReturn(true)
        `when`(mAppStateBridge.getPermissionInfo(anyString(), anyInt()))
            .thenReturn(mPermissionState)

        assertThat(mFragment.onPreferenceChange(mSwitchPref, false)).isTrue()
        verify(mAppOpsManager).setUidMode(
            eq(AppOpsManager.OPSTR_MANAGE_CONTACTS),
            eq(12345),
            eq(AppOpsManager.MODE_ERRORED)
        )
    }

    @Test
    fun createDialog_returnsNull() {
        assertThat(mFragment.createDialog(0, 0)).isNull()
    }

    @Test
    fun getMetricsCategory_returnsManageContacts() {
        assertThat(mFragment.metricsCategory).isEqualTo(SettingsEnums.MANAGE_CONTACTS)
    }

    @Test
    fun getSummary_extraInfoPermissible_returnsAllowedSummary() {
        val appEntry = ApplicationsState.AppEntry(mContext, ApplicationInfo(), 1)
        val state = AppStateAppOpsBridge.PermissionState("com.example.app", null)
        state.permissionDeclared = true
        state.appOpMode = AppOpsManager.MODE_ALLOWED
        appEntry.extraInfo = state

        assertThat(ManageContactsDetails.getSummary(mContext, appEntry))
            .isEqualTo(R.string.app_permission_summary_allowed)
    }

    @Test
    fun getSummary_extraInfoNotPermissible_returnsNotAllowedSummary() {
        val appEntry = ApplicationsState.AppEntry(mContext, ApplicationInfo(), 1)
        val state = AppStateAppOpsBridge.PermissionState("com.example.app", null)
        state.permissionDeclared = true
        state.appOpMode = AppOpsManager.MODE_ERRORED
        appEntry.extraInfo = state

        assertThat(ManageContactsDetails.getSummary(mContext, appEntry))
            .isEqualTo(R.string.app_permission_summary_not_allowed)
    }

    @Test
    fun getSummary_noAppInfo_returnsNotAllowedSummary() {
        val appEntry = ApplicationsState.AppEntry(mContext, ApplicationInfo(), 1)
        appEntry.info = null

        assertThat(ManageContactsDetails.getSummary(mContext, appEntry))
            .isEqualTo(R.string.app_permission_summary_not_allowed)
    }

    private fun setupPackageInfo(uid: Int = 1000) {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo)
        val appInfo = ApplicationInfo()
        appInfo.uid = uid
        mPackageInfo.applicationInfo = appInfo
    }
}
