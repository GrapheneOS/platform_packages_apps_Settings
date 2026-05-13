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
package com.android.settings.supervision

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.supervision.ISupervisionManager
import android.app.supervision.SupervisionManager
import android.app.supervision.flags.Flags
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.ServiceManager
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.android.settingslib.core.lifecycle.HideNonSystemOverlayMixin
import com.android.settingslib.supervision.SupervisionLog.TAG

class SupervisionRestrictionBypassActivity : FragmentActivity() {

    private lateinit var restriction: String

    private val contract = ActivityResultContracts.StartActivityForResult()

    private val confirmCredentialsLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(contract) { result -> onCredentialConfirmed(result.resultCode) }

    private fun onCredentialConfirmed(resultCode: Int) {
        if (resultCode == RESULT_OK) {
            Log.i(TAG, "Credentials confirmed. Clearing restriction: $restriction")
            if (Flags.enableSupervisionSettingsSessionUpdates()) {
                val binder = ServiceManager.getService(Context.SUPERVISION_SERVICE)
                if (binder != null) {
                    val supervisionManager = ISupervisionManager.Stub.asInterface(binder)
                    supervisionManager.setUserRestrictionForUser(
                        applicationContext.userId,
                        restriction,
                        /* enabled= */ false,
                    )
                    val sessionsRepository =
                        SupervisionSessionController.getInstance(
                            this@SupervisionRestrictionBypassActivity
                        )
                    sessionsRepository.startSession(taskId, restriction)
                    // By default, DISALLOW_GRANT_ADMIN prevents supervised users from elevating
                    // other
                    // users to admin status. However, when DISALLOW_ADD_USER is temporarily lifted
                    // to
                    // allow new user creation, both restrictions must be lifted to let the creator
                    // configure the new user's admin privilege level during the setup flow.
                    if (restriction == UserManager.DISALLOW_ADD_USER) {
                        supervisionManager.setUserRestrictionForUser(
                            applicationContext.userId,
                            UserManager.DISALLOW_GRANT_ADMIN,
                            /* enabled= */ false,
                        )
                        sessionsRepository.startSession(taskId, UserManager.DISALLOW_GRANT_ADMIN)
                    }
                    Log.i(
                        TAG,
                        "Restriction '$restriction' updated via SupervisionManager for " +
                            "user ${applicationContext.userId}",
                    )
                } else {
                    Log.e(TAG, "SupervisionManager binder service not found.")
                }
                val returnIntent =
                    Intent().apply {
                        putExtra(
                            Settings.EXTRA_SUPERVISION_PREFERENCE_KEY,
                            intent.getStringExtra(Settings.EXTRA_SUPERVISION_PREFERENCE_KEY),
                        )
                        putExtra(Settings.EXTRA_SUPERVISION_RESTRICTION, restriction)
                    }
                setResult(Activity.RESULT_OK, returnIntent)
            } else {
                val dpm = getSystemService(DevicePolicyManager::class.java)
                if (dpm != null) {
                    dpm.clearUserRestriction(
                        SupervisionManager.SUPERVISION_SYSTEM_ENTITY,
                        restriction,
                        applicationContext.userId,
                    )
                    Log.i(
                        TAG,
                        "User restriction '$restriction' cleared for " +
                            "user ${applicationContext.userId}",
                    )
                } else {
                    Log.e(TAG, "DevicePolicyManager not found.")
                }
            }
        } else {
            Log.w(TAG, "Credential confirmation failed or cancelled.")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(HideNonSystemOverlayMixin(this))

        restriction =
            intent.getStringExtra(Settings.EXTRA_SUPERVISION_RESTRICTION)?.takeIf {
                it.isNotBlank()
            }
                ?: run {
                    Log.e(TAG, "No valid restriction found.")
                    finish()
                    return
                }
        val confirmIntent = Intent(this, ConfirmSupervisionCredentialsActivity::class.java)
        if (Flags.enableSupervisionSettingsSessionUpdates()) {
            confirmIntent.putExtra(
                ConfirmSupervisionCredentialsActivity.EXTRA_FORCE_CONFIRMATION,
                true,
            )
        }
        confirmCredentialsLauncher.launch(confirmIntent)
    }
}
