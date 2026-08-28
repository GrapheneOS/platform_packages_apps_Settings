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
package com.android.settings.applications.appinfo

import android.app.AppInteractionManager
import android.app.OnAppInteractionAccessChangedListener
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.appinteraction.AppInteractionAccessUtil
import com.android.settings.appinteraction.AppInteractionManagerWrapper
import com.android.settings.appinteraction.AppInteractionManagerWrapperImpl
import com.android.settingslib.utils.StringUtil
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** A PreferenceController handling the logic for Agent access settings. */
class ManageAgentAppInteractionAccessPreferenceController(context: Context, key: String) :
    AppInfoPreferenceControllerBase(context, key) {
    // Initialize as unavailable to prevent ANR; the status will be updated asynchronously.
    private var availabilityStatus = CONDITIONALLY_UNAVAILABLE

    override fun getAvailabilityStatus() = availabilityStatus

    override fun onViewCreated(viewLifecycleOwner: LifecycleOwner) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val userHandle = UserHandle.getUserHandleForUid(mAppEntry.info.uid)
                val userContext = mContext.createContextAsUser(userHandle, 0)
                observeAppInteractionAccess(userContext)
            }
        }
    }

    private suspend fun observeAppInteractionAccess(userContext: Context) {
        val wrapper = AppInteractionManagerWrapperImpl(userContext)
        if (!AppInteractionAccessUtil.isAppInteractionAccessEnabled(userContext)) {
            updateAvailability(wrapper)
            return
        }
        val appInteractionManager =
            checkNotNull(userContext.getSystemService(AppInteractionManager::class.java)) {
                "AppInteractionManager service must exist when feature flag is enabled."
            }

        callbackFlow {
                val listener = OnAppInteractionAccessChangedListener { uid ->
                    if (uid == mAppEntry.info.uid) {
                        trySend(Unit)
                    }
                }
                appInteractionManager.addAccessChangedListener(userContext.mainExecutor, listener)
                trySend(Unit)
                awaitClose { appInteractionManager.removeAccessChangedListener(listener) }
            }
            .collectLatest { updateAvailability(wrapper) }
    }

    @VisibleForTesting
    suspend fun updateAvailability(appInteractionManagerWrapper: AppInteractionManagerWrapper) {
        val allowedTargetCount =
            appInteractionManagerWrapper.getAllowedTargetAppsCount(mAppEntry.info.packageName)
        if (allowedTargetCount != null) {
            availabilityStatus = AVAILABLE
            mPreference?.let {
                it.isVisible = true
                it.summary =
                    StringUtil.getIcuPluralsString(
                        mContext,
                        allowedTargetCount,
                        R.string.manage_agent_app_interaction_access_settings_summary,
                    )
            }
        } else {
            availabilityStatus = CONDITIONALLY_UNAVAILABLE
            mPreference?.isVisible = false
        }
    }

    override fun handlePreferenceTreeClick(preference: Preference?): Boolean {
        if ((preferenceKey == preference!!.key)) {
            startManageAppInteractionAccessActivity()
            return true
        }
        return false
    }

    private fun startManageAppInteractionAccessActivity() {
        val intent =
            Intent(AppInteractionManager.ACTION_MANAGE_INTERACTOR_ACCESS)
                .putExtra(
                    AppInteractionManager.EXTRA_INTERACTOR_PACKAGE_NAME,
                    mAppEntry.info.packageName,
                )
        mContext.startActivityAsUser(intent, UserHandle.getUserHandleForUid(mAppEntry.info.uid))
    }
}
