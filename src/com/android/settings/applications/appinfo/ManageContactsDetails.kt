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

import android.app.Activity.RESULT_CANCELED
import android.app.Activity.RESULT_OK
import android.app.AppOpsManager
import android.app.AppOpsManager.MODE_ALLOWED
import android.app.AppOpsManager.MODE_ERRORED
import android.app.Application
import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import androidx.preference.Preference.OnPreferenceChangeListener
import androidx.preference.TwoStatePreference
import com.android.settings.R
import com.android.settings.Settings
import com.android.settings.applications.AppInfoWithHeader
import com.android.settings.applications.AppStateAppOpsBridge
import com.android.settings.applications.AppStateManageContactsBridge
import com.android.settingslib.applications.ApplicationsState

open class ManageContactsDetails : AppInfoWithHeader(), OnPreferenceChangeListener {
    private lateinit var mAppBridge: AppStateManageContactsBridge
    private lateinit var mAppOpsManager: AppOpsManager
    private lateinit var mSwitchPref: TwoStatePreference
    private var mPermissionState: AppStateAppOpsBridge.PermissionState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context: Context = activity ?: return
        mAppBridge = AppStateManageContactsBridge(context, mState, null)
        mAppOpsManager = context.getSystemService(AppOpsManager::class.java)
        addPreferencesFromResource(R.xml.manage_contacts_permissions_details)
        mSwitchPref = findPreference(KEY_APP_OPS_SETTINGS_SWITCH)!!
        mSwitchPref.onPreferenceChangeListener = this
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        val checked = newValue as Boolean
        if (preference != mSwitchPref) return false
        val state = mPermissionState
        if (state != null && checked != state.isPermissible) {
            val componentName = intent?.component?.className
            if (Settings.ManageContactsActivity::class.java.name == componentName) {
                setResult(if (checked) RESULT_OK else RESULT_CANCELED)
            }
            setCanManageContacts(checked)
            refreshUi()
        }
        return true
    }

    public override fun refreshUi(): Boolean {
        val appInfo = mPackageInfo?.applicationInfo ?: return false
        val state = mAppBridge.getPermissionInfo(mPackageName, appInfo.uid)
        mPermissionState = state
        mSwitchPref.isEnabled = state.permissionDeclared
        mSwitchPref.isChecked = state.isPermissible
        return true
    }

    public override fun createDialog(id: Int, errorCode: Int): AlertDialog? = null

    override fun getMetricsCategory(): Int = SettingsEnums.MANAGE_CONTACTS

    private fun setCanManageContacts(newState: Boolean) {
        val appInfo = mPackageInfo?.applicationInfo ?: return
        mAppOpsManager.setUidMode(
            AppOpsManager.OPSTR_MANAGE_CONTACTS,
            appInfo.uid,
            if (newState) MODE_ALLOWED else MODE_ERRORED
        )
    }

    companion object {
        private const val KEY_APP_OPS_SETTINGS_SWITCH = "app_ops_settings_switch"

        @JvmStatic
        fun getSummary(context: Context, entry: ApplicationsState.AppEntry): Int {
            val state: AppStateAppOpsBridge.PermissionState =
                if (entry.extraInfo is AppStateAppOpsBridge.PermissionState) {
                    entry.extraInfo as AppStateAppOpsBridge.PermissionState
                } else {
                    val appInfo = entry.info ?: return R.string.app_permission_summary_not_allowed
                    AppStateManageContactsBridge(
                        context,
                        ApplicationsState.getInstance(context.applicationContext as Application),
                        null
                    ).getPermissionInfo(appInfo.packageName, appInfo.uid)
                }
            return if (state.isPermissible) R.string.app_permission_summary_allowed
            else R.string.app_permission_summary_not_allowed
        }
    }
}
