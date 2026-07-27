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
import android.content.pm.IPackageManager
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.applications.ApplicationsState.AppEntry
import com.android.settingslib.applications.ApplicationsState.AppFilter

open class AppStateManageContactsBridge(
    context: Context,
    appState: ApplicationsState?,
    callback: Callback?,
    pm: IPackageManager
) : AppStateAppOpsBridge(
    context,
    appState,
    callback,
    AppOpsManager.strOpToOp(APP_OP_STR),
    PERMISSIONS,
    pm
) {
    constructor(
        context: Context,
        appState: ApplicationsState?,
        callback: Callback?
    ) : this(context, appState, callback, android.app.AppGlobals.getPackageManager())

    private val mAppOpsManager: AppOpsManager = context.getSystemService(AppOpsManager::class.java)

    public override fun updateExtraInfo(app: AppEntry, pkg: String, uid: Int) {
        app.extraInfo = getPermissionInfo(pkg, uid)
    }

    override fun loadAllExtraInfo() {
        super.loadAllExtraInfo()
        val apps = mAppSession.allApps
        for (app in apps) {
            if (app.extraInfo is PermissionState) {
                (app.extraInfo as PermissionState).appOpMode =
                    mAppOpsManager.unsafeCheckOpNoThrow(
                        APP_OP_STR,
                        app.info.uid,
                        app.info.packageName
                    )
            }
        }
    }

    override fun getPermissionInfo(pkg: String, uid: Int): PermissionState {
        val ps = super.getPermissionInfo(pkg, uid)
        ps.appOpMode = mAppOpsManager.unsafeCheckOpNoThrow(APP_OP_STR, uid, pkg)
        return ps
    }

    companion object {
        private const val APP_OP_STR = AppOpsManager.OPSTR_MANAGE_CONTACTS
        private val PERMISSIONS = arrayOf(Manifest.permission.MANAGE_CONTACTS)

        @JvmField
        val FILTER_MANAGE_CONTACTS = object : AppFilter {
            override fun init() {}
            override fun filterApp(info: AppEntry): Boolean = info.extraInfo != null
        }
    }
}
