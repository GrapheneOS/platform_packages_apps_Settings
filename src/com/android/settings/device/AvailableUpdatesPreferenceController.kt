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

package com.android.settings.device

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.icu.text.MessageFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.activityembedding.ActivityEmbeddingRulesController
import com.android.settings.core.BasePreferenceController
import com.android.settings.flags.Flags

/** Controller for the Available updates preference in the Device & accessories dashboard. */
class AvailableUpdatesPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey), DefaultLifecycleObserver {

    private var preference: Preference? = null
    private var settingObserver: SettingObserver? = null

    override fun getAvailabilityStatus(): Int {
        return if (
            Flags.enableDesktopFirmwareUpdates() &&
                mContext.resources.getBoolean(R.bool.config_enable_desktop_firmware_updates)
        ) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    private fun getTargetPackage(): String =
        mContext.getString(R.string.config_firmware_update_package)

    private fun getTargetClass(): String = mContext.getString(R.string.config_firmware_update_class)

    private fun getTargetAction(): String =
        mContext.getString(R.string.config_firmware_update_action).ifEmpty { DEFAULT_ACTION }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)

        val pkg = getTargetPackage()
        val cls = getTargetClass()
        val action = getTargetAction()

        if (pkg.isNotEmpty() && cls.isNotEmpty()) {
            ActivityEmbeddingRulesController.registerTwoPanePairRuleForSettingsHome(
                mContext,
                ComponentName(pkg, cls),
                action,
                /* clearTop= */ true,
            )
        }
    }

    override fun getSummary(): CharSequence {
        val updateCount =
            Settings.Secure.getInt(mContext.contentResolver, SETTING_KEY_PENDING_UPDATES, 0)
        val pattern = mContext.getString(R.string.available_updates_summary)
        return MessageFormat.format(pattern, mapOf("count" to updateCount))
    }

    override fun onStart(owner: LifecycleOwner) {
        if (settingObserver == null) {
            settingObserver = SettingObserver()
        }
        settingObserver?.register()
    }

    override fun onStop(owner: LifecycleOwner) {
        settingObserver?.unregister()
    }

    private val targetIntent: Intent by lazy {
        val pkg = getTargetPackage()
        val cls = getTargetClass()
        val action = getTargetAction()

        Intent(action).apply {
            if (pkg.isNotEmpty() && cls.isNotEmpty()) {
                component = ComponentName(pkg, cls)
            }
            putExtra(SettingsActivity.EXTRA_IS_SECOND_LAYER_PAGE, true)
        }
    }

    /**
     * Handles clicks on the Available updates preference.
     *
     * @return true if the click was handled and consumed by this controller, false otherwise.
     */
    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preferenceKey == preference.key) {
            try {
                mContext.startActivity(targetIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Firmware update app not found or cannot be launched", e)
            }
            // Return true to indicate the click event has been handled and consumed.
            return true
        }
        return super.handlePreferenceTreeClick(preference)
    }

    private inner class SettingObserver : ContentObserver(Handler(Looper.getMainLooper())) {
        private val uri: Uri = Settings.Secure.getUriFor(SETTING_KEY_PENDING_UPDATES)

        fun register() {
            mContext.contentResolver.registerContentObserver(uri, false, this)
        }

        fun unregister() {
            mContext.contentResolver.unregisterContentObserver(this)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            preference?.let { updateState(it) }
        }
    }

    companion object {
        private const val TAG = "AvailableUpdates"
        private const val DEFAULT_ACTION = "android.settings.FIRMWARE_UPDATE_SETTINGS"
        private const val SETTING_KEY_PENDING_UPDATES = "pending_fwupd_update_count"
    }
}
