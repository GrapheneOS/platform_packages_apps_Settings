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

import android.app.AppGlobals
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.app.role.RoleManager.ROLE_SUPERVISION
import android.app.role.RoleManager.ROLE_SYSTEM_SUPERVISION
import android.app.supervision.SupervisionManager
import android.app.supervision.flags.Flags
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings.Secure.USER_SETUP_COMPLETE
import android.provider.Settings.Secure.getInt
import android.provider.Settings.SettingNotFoundException
import android.util.Log
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.android.settings.R
import com.android.settings.SetupWizardUtils
import com.android.settings.supervision.EnableSupervisionDialogFragment.Companion.DIALOG_DISMISSED
import com.android.settings.supervision.EnableSupervisionDialogFragment.Companion.DIALOG_NEGATIVE_BUTTON_CLICKED
import com.android.settings.supervision.EnableSupervisionDialogFragment.Companion.DIALOG_POSITIVE_BUTTON_CLICKED
import com.android.settings.supervision.shared.systemSupervisionPackageName
import com.android.settingslib.supervision.SupervisionLog.TAG
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.launch

/**
 * Activity for enabling device supervision.
 *
 * This activity is only available to the system supervision role and allowlisted packages. It
 * enables device supervision and finishes the activity with `Activity.RESULT_OK`.
 */
class EnableSupervisionActivity : FragmentActivity() {

    private lateinit var supervisionManager: SupervisionManager

    private enum class SupervisionEnablementResult {
        SUCCESS,
        FAILURE,
        PIN_SETUP_LAUNCHED,
    }

    private val setupPinLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                enableSupervisionAndFinish()
            } else {
                setResult(RESULT_CANCELED)
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Flags.enableSupervisionSettingsUiUpdates()) {
            supervisionManager = getSystemService(SupervisionManager::class.java)
            if (supervisionManager == null) {
                setResult(RESULT_CANCELED)
                finish()
                return
            }
        }

        val packageName = callingPackage
        if (packageName == null) {
            Log.w(TAG, "Calling package is null. Cannot proceed with supervision setup.")
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        if (canSkipUserConfirmation(packageName)) {
            enableSupervisionAndFinish()
        } else {
            requestSupervision(savedInstanceState)
        }
    }

    /**
     * Whether explicit user confirmation can be skipped when enabling supervision.
     *
     * Explicit user confirmation can be skipped if any of the following conditions are [true]:
     *
     * The user has not yet completed the user setup flow. The calling package holds the
     * [ROLE_SYSTEM_SUPERVISION] role and is the profile owner.
     *
     * @return [true] if explicit user confirmation can be skipped; [false] otherwise.
     */
    @VisibleForTesting
    fun canSkipUserConfirmation(packageName: String): Boolean {
        val isCallerSystemSupervision = packageName == systemSupervisionPackageName
        val isCallerProfileOwner = isProfileOwner(packageName)
        if (Flags.enableSupervisionRoleConsentInUserSetup()) {
            return isCallerSystemSupervision && isCallerProfileOwner
        }
        val hasUserSetupCompleted = hasUserSetupCompleted()
        return !hasUserSetupCompleted ||
            (isCallerSystemSupervision && isCallerProfileOwner) ||
            canBypassConfirmationDialog(packageName)
    }

    fun canBypassConfirmationDialog(packageName: String): Boolean =
        isAllowedPackage(packageName) &&
            AppGlobals.getPackageManager().isDeviceUpgrading() &&
            Build.VERSION.SDK_INT_FULL == Build.VERSION_CODES_FULL.BAKLAVA_1

    @VisibleForTesting
    fun isAllowedPackage(packageName: String): Boolean {
        val resourceId =
            resources.getIdentifier(CONFIG_ALLOWED_SUPERVISION_ROLE_PACKAGES, "string", "android")
        if (resourceId == 0) {
            Log.w(TAG, "Cannot find resource for: $CONFIG_ALLOWED_SUPERVISION_ROLE_PACKAGES")
            return false
        }

        val config =
            try {
                getString(resourceId)
            } catch (e: android.content.res.Resources.NotFoundException) {
                Log.w(TAG, "Cannot get resource: $CONFIG_ALLOWED_SUPERVISION_ROLE_PACKAGES", e)
                return false
            }
        val packageNames = config.split(PACKAGES_LIST_SEPARATOR)
        return packageNames.contains(packageName)
    }

    private fun hasUserSetupCompleted(): Boolean {
        return try {
            getInt(contentResolver, USER_SETUP_COMPLETE) != 0
        } catch (_: SettingNotFoundException) {
            false
        }
    }

    private suspend fun enableSupervision(packageName: String): SupervisionEnablementResult {
        if (Flags.enableSupervisionSettingsUiUpdates()) {
            // Conditionally launch SetupSupervisionActivity if the calling package does not have
            // alternative approval methods and there is no PIN set up yet.
            if (
                !hasAlternativeApproval(packageName) &&
                    !supervisionManager.hasSupervisionCredentials()
            ) {
                val setupPinIntent = Intent(this, SetupSupervisionActivity::class.java)
                setupPinLauncher.launch(setupPinIntent)
                return SupervisionEnablementResult.PIN_SETUP_LAUNCHED
            }

            if (!grantSupervisionRole(packageName)) {
                Log.w(
                    TAG,
                    "Failed to grant supervision role for $packageName. Cannot enable supervision.",
                )
                return SupervisionEnablementResult.FAILURE
            }

            supervisionManager.setSupervisionEnabled(true)
            return SupervisionEnablementResult.SUCCESS
        } else {
            // Keep the old logic for flags.enableSupervisionSettingsUiUpdates() == false
            if (!grantSupervisionRole(packageName)) {
                Log.w(
                    TAG,
                    "Failed to grant supervision role for $packageName. Cannot enable supervision.",
                )
                return SupervisionEnablementResult.FAILURE
            }
            val supervisionManager = getSystemService(SupervisionManager::class.java)
            if (supervisionManager == null) {
                Log.w(TAG, "SupervisionManager is null or not accessible on this device.")
                return SupervisionEnablementResult.FAILURE
            }

            supervisionManager.setSupervisionEnabled(true)
            return SupervisionEnablementResult.SUCCESS
        }
    }

    private fun hasAlternativeApproval(packageName: String): Boolean {
        val intent = Intent(SupervisionManager.ACTION_CONFIRM_SUPERVISION_APPROVAL)
        intent.setPackage(packageName)
        val resolveInfos =
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfos.isNotEmpty()
    }

    private suspend fun grantSupervisionRole(packageName: String): Boolean {
        val executor = ContextCompat.getMainExecutor(this)
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager == null) {
            Log.w(TAG, "RoleManager is null. Cannot grant supervision role.")
            return false
        }
        return suspendCoroutine { continuation ->
            roleManager.addRoleHolderAsUser(
                ROLE_SUPERVISION,
                packageName,
                RoleManager.MANAGE_HOLDERS_FLAG_DONT_KILL_APP,
                user,
                executor,
            ) { isSuccessful ->
                if (!isSuccessful) {
                    Log.w(TAG, "Failed to add ROLE_SUPERVISION for package: $packageName.")
                }
                continuation.resumeWith(Result.success(isSuccessful))
            }
        }
    }

    fun requestSupervision(savedInstanceState: Bundle?) {
        if (Flags.enableSupervisionFullScreenConsent() && !hasUserSetupCompleted()) {
            val packageName = callingPackage!!
            setTheme(SetupWizardUtils.getTheme(this, intent))
            setContentView(R.layout.enable_supervision_screen)
            val layout = findViewById<GlifLayout>(R.id.setup_wizard_layout)

            try {
                val supervisionAppInfo = packageManager.getApplicationInfo(packageName, 0)
                layout.icon = packageManager.getApplicationIcon(supervisionAppInfo)
                val supervisionAppName = packageManager.getApplicationLabel(supervisionAppInfo)
                layout.headerText =
                    getString(R.string.supervision_confirmation_title, supervisionAppName)

                val description = findViewById<TextView>(R.id.supervision_description)
                description.text =
                    getString(R.string.supervision_role_holder_warning, supervisionAppName)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Could not find package info for $packageName", e)
                setResult(RESULT_CANCELED)
                finish()
                return
            }

            val mixin = layout.getMixin(FooterBarMixin::class.java)
            mixin.primaryButton =
                FooterButton.Builder(this)
                    .setText(R.string.allow)
                    .setListener { enableSupervisionAndFinish() }
                    .setButtonType(FooterButton.ButtonType.NEXT)
                    .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Primary)
                    .build()
            mixin.secondaryButton =
                FooterButton.Builder(this)
                    .setText(R.string.cancel)
                    .setListener {
                        setResult(RESULT_CANCELED)
                        finish()
                    }
                    .setButtonType(FooterButton.ButtonType.CANCEL)
                    .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Secondary)
                    .build()

            return
        }

        // Only show the dialog if it hasn't been shown before.
        // The FragmentManager will reattach the existing dialog fragment if it exists.
        if (savedInstanceState == null) {
            setFragmentResultListeners()

            val message =
                if (Flags.enableSupervisionSettingsUiUpdates()) {
                    null
                } else {
                    getIntent().getCharSequenceExtra(EXTRA_SUPERVISION_DIALOG_EXPLANATION)
                }
            val appName =
                if (Flags.enableSupervisionSettingsUiUpdates()) {
                    null
                } else {
                    getIntent().getCharSequenceExtra(EXTRA_SUPERVISION_APP_NAME)
                }

            val dialog = EnableSupervisionDialogFragment.newInstance(message, appName)
            dialog.show(supportFragmentManager, "enable_supervision_dialog")
        }
    }

    private fun setFragmentResultListeners() {
        supportFragmentManager.setFragmentResultListener(DIALOG_POSITIVE_BUTTON_CLICKED, this) {
            _,
            _ ->
            enableSupervisionAndFinish()
        }
        supportFragmentManager.setFragmentResultListener(DIALOG_NEGATIVE_BUTTON_CLICKED, this) {
            _,
            _ ->
            setResult(RESULT_CANCELED)
            finish()
        }
        supportFragmentManager.setFragmentResultListener(DIALOG_DISMISSED, this) { _, _ ->
            setResult(RESULT_CANCELED)
            if (!isFinishing) {
                finish()
            }
        }
    }

    private fun isProfileOwner(packageName: String): Boolean {
        val devicePolicyManager = getSystemService(DevicePolicyManager::class.java)
        if (devicePolicyManager == null) return false
        return devicePolicyManager.isProfileOwnerApp(packageName)
    }

    private fun enableSupervisionAndFinish() {
        val packageName = callingPackage
        if (packageName == null) {
            Log.w(TAG, "Calling package is null. Cannot proceed with supervision setup.")
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        lifecycleScope.launch {
            when (enableSupervision(packageName)) {
                SupervisionEnablementResult.SUCCESS -> {
                    Log.i(TAG, "Supervision successfully enabled for $packageName.")
                    setResult(RESULT_OK)
                    finish()
                }
                SupervisionEnablementResult.FAILURE -> {
                    Log.e(TAG, "Failed to enable supervision for $packageName.")
                    setResult(RESULT_CANCELED)
                    finish()
                }
                SupervisionEnablementResult.PIN_SETUP_LAUNCHED -> {
                    // Do nothing. Wait for the PIN setup flow to finish.
                }
            }
        }
    }

    companion object {
        /**
         * Message provided by the supervision app to be displayed as the dialog's first paragraph
         */
        const val EXTRA_SUPERVISION_DIALOG_EXPLANATION = "supervision_dialog_explanation"
        /**
         * The name of the app proposing to supervise the device. This is used in the dialog's
         * supervision warning paragraph.
         */
        const val EXTRA_SUPERVISION_APP_NAME = "supervision_app_name"
        /**
         * This config is temporary and intentionally not exposed as a system API and must be
         * accessed by name.
         */
        private const val CONFIG_ALLOWED_SUPERVISION_ROLE_PACKAGES =
            "config_allowedSupervisionRolePackages"
        /** Separator for the `config_allowedSupervisionRolePackages` list of packages. */
        private const val PACKAGES_LIST_SEPARATOR = ";"
    }
}
