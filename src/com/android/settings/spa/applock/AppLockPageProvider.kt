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

package com.android.settings.spa.applock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.internal.app.AppLockPermissionReviewActivity
import com.android.settings.R
import com.android.settings.safetycenter.ui.applock.AppLockActivityHelper
import com.android.settings.safetycenter.ui.applock.AppLockAuthHelper
import com.android.settings.safetycenter.ui.applock.AppLockPreferenceController
import com.android.settings.safetycenter.ui.applock.AppLockResultHelper
import com.android.settings.safetycenter.ui.applock.PendingAppLockEnablement
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spaprivileged.template.app.AppListPage
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG_LIST_PAGE = "AppLockListPage"
private const val TAG_AUTH_SCREEN = "AppLockAuthScreen"

/**
 * [SettingsPageProvider] for the App Lock settings page.
 *
 * Provides navigation details, the entry preference, and the page composition for the App Lock
 * applications list in the SPA architecture.
 */
object AppLockPageProvider : SettingsPageProvider {
    override val name = "AppLockList"

    @Composable
    override fun Page(arguments: Bundle?) {
        AppLockListPage()
    }

    @VisibleForTesting
    var injector: Injector = Injector()
        private set

    /** Sets the [Injector] for testing purposes. */
    @VisibleForTesting
    fun setInjectorForTesting(injector: Injector?) {
        if (!Build.isDebuggable()) {
            throw SecurityException("Injector should only be set in debuggable builds.")
        }
        this.injector = injector ?: Injector()
    }

    /** An injector class for dependency injection, allowing for easier testing of App Lock. */
    @VisibleForTesting
    open class Injector {
        open fun onPermissionReviewResult(callback: (ActivityResult) -> Unit) {}
    }
}

/**
 * Main Composable function for the App Lock Settings page. Renders the [AppListPage] component with
 * the [AppLockListModel] for the full user only, as App Lock does not support work profiles.
 *
 * This function acts as a security gate for the App Lock applications list. It:
 * 1. Checks if the device has a secure lock screen (finishes the activity if it becomes insecure).
 * 2. Observes the [AppLockAuthTracker] state, rendering the [AppLockListPageContent] if
 *    authenticated, or the [AppLockAuthScreen] to request authentication.
 * 3. Monitors the activity lifecycle to automatically lock the screen (reset authentication state)
 *    when the user navigates away (e.g. presses Home), while preserving it when returning to the
 *    main settings page (Back press).
 */
@Composable
fun AppLockListPage() {
    val context = LocalContext.current
    val keyguardManager =
        remember(context) { context.getSystemService(KeyguardManager::class.java) }
    val isDeviceSecure = remember { keyguardManager?.isDeviceSecure(context.userId) ?: false }
    val isAuthedState by AppLockAuthTracker.isAuthedFlow.collectAsState()
    val isAuthed = !isDeviceSecure || isAuthedState

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val activity = context.findActivity()

        if (!AppLockPreferenceController.isAvailable(context)) {
            Log.w(TAG_LIST_PAGE, "App Lock is not available, finishing SPA page")
            activity?.finish()
            return@DisposableEffect onDispose {}
        }

        // Secure the host activity against screenshot capture and customize Recents colors while
        // this sensitive page is active. Privacy is restored in both ON_STOP and onDispose:
        // 1. ON_STOP handles the app being backgrounded (e.g., user goes Home), ensuring the
        // Recents switcher appearance is restored.
        // 2. onDispose handles internal navigation, preventing these privacy settings from
        // leaking to other pages sharing the same host Activity.
        // Note: Restoration is skipped during configuration changes (rotation) to prevent UI
        // flickering.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                val secure = keyguardManager?.isDeviceSecure(context.userId) ?: false
                if (!secure) {
                    logDebugListPage("Device is insecure, finishing SPA page")
                    activity?.finish()
                } else if (activity != null) {
                    AppLockActivityHelper.setupRecentsPrivacy(activity)
                }
            }
            if (event == Lifecycle.Event.ON_STOP) {
                if (activity != null && !activity.isChangingConfigurations) {
                    if (!activity.isFinishing) {
                        logDebugListPage("ON_STOP: resetting auth (navigated away)")
                        AppLockAuthTracker.isAuthed = false
                    }
                    AppLockActivityHelper.restoreRecentsPrivacy(activity)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity != null && !activity.isChangingConfigurations) {
                AppLockActivityHelper.restoreRecentsPrivacy(activity)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = if (isAuthed) 1f else 0f }
                    .then(if (isAuthed) Modifier else Modifier.clearAndSetSemantics {})
        ) {
            AppLockListPageContent()
        }

        if (!isAuthed) {
            AppLockAuthScreen()
        }
    }
}

@Composable
private fun AppLockListPageContent() {
    val context = LocalContext.current
    val repository = remember(context) { AppLockRepository(context) }
    val listModel = rememberAppLockListModel(context, repository)

    AppListPage(
        title = stringResource(R.string.app_lock_page_title),
        listModel = listModel,
        supportProfiles = false,
        noMoreOptions = true,
        customAppInfoFlags = PackageManager.GET_APP_LOCK_INFO,
    )
}

/**
 * Creates and remembers the [AppLockListModel], encapsulating the pending package state and
 * activity result launcher required to manage the permission review flow before App Lock is
 * enabled.
 */
@Composable
private fun rememberAppLockListModel(
    context: Context,
    repository: AppLockRepository,
): AppLockListModel {
    var pendingAppLockEnablement by rememberSaveable {
        mutableStateOf<PendingAppLockEnablement?>(null)
    }
    var pendingRecordToEnableAppLock by remember { mutableStateOf<AppLockRecord?>(null) }

    val onPermissionReviewResult: (ActivityResult) -> Unit = { result ->
        val pendingEnablement = pendingAppLockEnablement
        // Prefer the package name returned in the result Intent over pendingAppLockEnablement
        // to prevent race conditions if multiple permission review flows were initiated
        // rapidly.
        val packageName = result.data?.getStringExtra(Intent.EXTRA_PACKAGE_NAME)
            ?.takeIf { it.isNotEmpty() } ?: pendingEnablement?.packageName
        val record = pendingRecordToEnableAppLock
        // Clear the pending state only if the review that just completed matches the pending
        // target.
        if (pendingEnablement != null && packageName == pendingEnablement.packageName) {
            pendingAppLockEnablement = null
            pendingRecordToEnableAppLock = null
        }
        if (packageName != null && result.resultCode == Activity.RESULT_OK) {
            // pendingRecordToEnableAppLock uses [remember], which is scoped to the current
            // composition and is lost during configuration changes (e.g., screen rotation). In
            // contrast, pendingAppLockEnablement uses [rememberSaveable], which persists
            // across configuration changes. Furthermore, [packageName] is extracted directly
            // from the result data. If [record] is null due to a screen rotation while the
            // review dialog was open, OR if [record] points to a different app because the user
            // rapidly toggled multiple apps in succession while the review dialog was open, we
            // gracefully fall back to enabling App Lock directly via [setPackageAppLockEnabled]
            // for the specific [packageName] returned in the result data (or using the
            // persisted package name if the result data is not available).
            if (record != null && record.app.packageName == packageName) {
                val success = record.controller.setEnabled(enabled = true)
                if (!success) {
                    AppLockResultHelper.showEnablementFailureToast(context, record.label)
                }
            } else {
                val success =
                    context.packageManager.setPackageAppLockEnabled(
                        packageName,
                        /* enabled= */ true,
                    )
                if (!success && pendingEnablement != null &&
                    packageName == pendingEnablement.packageName
                ) {
                    AppLockResultHelper.showEnablementFailureToast(
                        context,
                        pendingEnablement.packageLabel,
                    )
                }
            }
        }
    }

    AppLockPageProvider.injector.onPermissionReviewResult(onPermissionReviewResult)

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
            onResult = onPermissionReviewResult,
        )

    return remember(context, repository, launcher) {
        AppLockListModel(context, repository) { record, reviewType ->
            pendingAppLockEnablement =
                PendingAppLockEnablement(record.app.packageName, record.label)
            pendingRecordToEnableAppLock = record
            val intent =
                AppLockPermissionReviewActivity.createIntent(
                    record.app.packageName,
                    reviewType,
                    /* shouldFinishWithAffinity = */ false,
                )
            launcher.launch(intent)
        }
    }
}

private enum class AuthResult {
    SUCCESS,
    USER_CANCELLED,
    SYSTEM_CANCELLED,
}

@Composable
private fun AppLockAuthScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Use a trigger state to start authentication on activity ON_START.
    var triggerAuthCount by remember { mutableStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                triggerAuthCount++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(triggerAuthCount) {
        if (triggerAuthCount == 0 || activity == null) return@LaunchedEffect

        logDebugAuthScreen("Triggering auth (triggerCount=$triggerAuthCount)")
        val cancellationSignal = CancellationSignal()
        val result = suspendCancellableCoroutine { continuation ->
            val callback =
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        if (continuation.isActive) {
                            continuation.resume(AuthResult.SUCCESS)
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        logDebugAuthScreen("onAuthenticationError: $errorCode ($errString)")
                        if (continuation.isActive) {
                            if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                                continuation.resume(AuthResult.SYSTEM_CANCELLED)
                            } else {
                                continuation.resume(AuthResult.USER_CANCELLED)
                            }
                        }
                    }
                }
            AppLockAuthHelper.showBiometricPrompt(
                context,
                cancellationSignal,
                context.mainExecutor,
                callback,
            )
            continuation.invokeOnCancellation { cancellationSignal.cancel() }
        }
        when (result) {
            AuthResult.SUCCESS -> AppLockAuthTracker.isAuthed = true
            AuthResult.USER_CANCELLED -> activity.finish()
            AuthResult.SYSTEM_CANCELLED -> {
                // System cancelled (e.g. went home). We don't finish.
                // When user returns, ON_START will trigger again and increment
                // triggerAuthCount.
            }
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(
                Unit
            ) {},
        contentAlignment = Alignment.Center,
    ) {
        // Render a blank screen to block content
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private fun logDebugListPage(msg: String) {
    if (Build.isDebuggable() && Log.isLoggable(TAG_LIST_PAGE, Log.DEBUG)) {
        Log.d(TAG_LIST_PAGE, msg)
    }
}

private fun logDebugAuthScreen(msg: String) {
    if (Build.isDebuggable() && Log.isLoggable(TAG_AUTH_SCREEN, Log.DEBUG)) {
        Log.d(TAG_AUTH_SCREEN, msg)
    }
}
