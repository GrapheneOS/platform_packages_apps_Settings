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

package com.android.settings.safetycenter.ui.applock

import android.app.KeyguardManager
import android.app.settings.SettingsEnums
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.UserHandle
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BulletSpan
import android.util.Log
import android.view.View
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import com.android.internal.widget.LockPatternUtils
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.overlay.FeatureFactory
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.applock.AppLockAuthTracker
import com.android.settingslib.search.SearchIndexable
import com.android.settingslib.widget.BannerMessagePreference
import com.android.settingslib.widget.FooterPreference
import com.android.settingslib.widget.TopIntroPreference

/**
 * Fragment that hosts Settings UI for the App Lock feature.
 *
 * Note: This fragment dynamically modifies the host activity's recents screenshot capability. Since
 * the activity is shared, this can lead to conflicts if other fragments also attempt to manage this
 * state. If other fragments need to manage this capability, coordination should be moved to the
 * Activity level.
 */
@SearchIndexable
class AppLockFragment : DashboardFragment() {

    private var introPreference: TopIntroPreference? = null
    private var bannerPreference: BannerMessagePreference? = null
    private var footerPreference: FooterPreference? = null
    private var biometricManager: BiometricManager? = null
    private var lockPatternUtils: LockPatternUtils? = null
    private var keyguardManager: KeyguardManager? = null
    private var cancellationSignal: CancellationSignal? = null
    private var isContentVisible: Boolean? = null

    private val isDeviceSecure: Boolean
        get() = keyguardManager?.isDeviceSecure(UserHandle.myUserId()) ?: false

    private val isChangingConfig: Boolean
        get() = activity?.isChangingConfigurations ?: false

    /**
     * Whether the biometric promotion banner should be displayed.
     *
     * This returns true if the device supports strong biometrics but none are enrolled, and the
     * user has not previously dismissed the promotion.
     *
     * The dismissal preference is tracked via a boolean flag ([KEY_BIOMETRIC_BANNER_DISMISSED])
     * persisted in shared preferences ([SHARED_PREFS_NAME]). If the user removes biometrics while
     * the fragment is paused and navigates back to the UI, the banner visibility is re-evaluated in
     * [onResume] (via [updateBanner]) and will resurface unless it has been previously dismissed.
     */
    private val shouldShowBiometricPromoBanner: Boolean
        get() {
            val sharedPrefs =
                requireContext().getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
            val isDismissed =
                sharedPrefs.getBoolean(KEY_BIOMETRIC_BANNER_DISMISSED, /* defValue= */ false)
            return !isDismissed &&
                biometricManager?.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                ) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
        }

    override fun getPreferenceScreenResId(): Int = R.xml.safety_center_app_lock_page

    override fun getLogTag(): String = TAG

    override fun getMetricsCategory(): Int = SettingsEnums.APP_LOCK_SETTINGS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            if (savedInstanceState.getBoolean(KEY_IS_AUTHED, false)) {
                AppLockAuthTracker.isAuthed = true
            }
            logDebug("onCreate (recreated): restored isAuthed=${AppLockAuthTracker.isAuthed}")
        } else {
            if (arguments?.getBoolean(KEY_PRE_AUTHED, false) == true) {
                AppLockAuthTracker.isAuthed = true
            }
            logDebug("onCreate (new): arguments isAuthed=${AppLockAuthTracker.isAuthed}")
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        introPreference = findPreference(KEY_APP_LOCK_INTRO)
        bannerPreference = findPreference(KEY_APP_LOCK_BANNER)
        footerPreference = findPreference(KEY_APP_LOCK_FOOTER)

        val context = requireContext()
        biometricManager = context.getSystemService(BiometricManager::class.java)
        keyguardManager = context.getSystemService(KeyguardManager::class.java)

        lockPatternUtils =
            FeatureFactory.featureFactory.securityFeatureProvider.getLockPatternUtils(context)

        updateFooterPreference()
    }

    override fun onResume() {
        super.onResume()
        updateIntroPreference()
        updateBanner()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (isChangingConfig && AppLockAuthTracker.isAuthed) {
            outState.putBoolean(KEY_IS_AUTHED, true)
        }
    }

    override fun onStart() {
        super.onStart()
        // Secure the host activity against screenshot capture in the Recents screen while this
        // sensitive fragment is active and visible. This is restored in onStop.
        activity?.setRecentsScreenshotEnabled(false)
        logDebug("onStart: isSecure=$isDeviceSecure, isAuthed=${AppLockAuthTracker.isAuthed}")

        if (isDeviceSecure) {
            if (!AppLockAuthTracker.isAuthed) {
                logDebug("onStart: secure & not authed, showing biometric prompt")
                setContentVisible(false)
                cancellationSignal = CancellationSignal()
                val context = requireContext()
                AppLockAuthHelper.showBiometricPrompt(
                    context,
                    cancellationSignal!!,
                    context.mainExecutor,
                    authenticationCallback,
                )
            } else {
                logDebug("onStart: secure & authed, showing content")
                setContentVisible(true)
            }
        } else {
            setContentVisible(true)
        }
    }

    override fun onStop() {
        super.onStop()
        logDebug("onStop: isChangingConfig=$isChangingConfig")

        cancellationSignal?.cancel()
        cancellationSignal = null

        if (!isChangingConfig) {
            logDebug("onStop: resetting auth")
            if (!AppLockAuthTracker.isTransitioningToSpa) {
                AppLockAuthTracker.isAuthed = false
            }
            AppLockAuthTracker.isTransitioningToSpa = false
            // Hide the content and reset auth onStop rather than onPause. This ensures that in
            // multi-window mode, the content remains visible when the app loses focus (paused) but
            // is still visible. Recents preview protection is handled separately via
            // setRecentsScreenshotEnabled.
            setContentVisible(false)
            // Restore the screenshot capability for the host activity so other shared fragments
            // aren't affected. Ideally, we would restore it to the original value, but the Activity
            // API doesn't provide a getter to read the current state. We assume the default state
            // is true (framework default), and that any other shared fragment requiring this
            // capability to be disabled will manage it in its own lifecycle.
            activity?.setRecentsScreenshotEnabled(true)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Reset the tracker so that if the view is recreated (e.g., fragment restored from
        // backstack), the next call to setContentVisible will always execute and apply to the new
        // views.
        isContentVisible = null
    }

    private val authenticationCallback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                logDebug("Authentication succeeded, showing app preferences")
                AppLockAuthTracker.isAuthed = true
                updateBanner()
                setContentVisible(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                logDebug("Authentication error: $errorCode ($errString), finishing")
                activity?.finish()
            }
        }

    private fun updateBanner() {
        if (isDeviceSecure) {
            if (shouldShowBiometricPromoBanner) {
                showBiometricPromoBanner()
            } else {
                hideBanner()
            }
        } else {
            resetBiometricBannerDismissed()
            showMissingLskfBanner()
        }
    }

    /**
     * Resets the dismissed state of the biometric promotion banner in shared preferences.
     *
     * This ensures that if the user removes their screen lock, the biometric promo banner dismissal
     * state is cleared, allowing it to potentially be shown again if biometrics are not enrolled
     * after a screen lock is re-established.
     */
    private fun resetBiometricBannerDismissed() {
        val sharedPrefs =
            requireContext().getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
        if (sharedPrefs.getBoolean(KEY_BIOMETRIC_BANNER_DISMISSED, /* defValue= */ false)) {
            sharedPrefs
                .edit()
                .putBoolean(KEY_BIOMETRIC_BANNER_DISMISSED, /* value= */ false)
                .apply()
        }
    }

    /**
     * Configures the warning banner when the device does not have a secure screen lock set up.
     *
     * This displays a warning banner directing the user to add a PIN, pattern, or password.
     */
    private fun showMissingLskfBanner() {
        logDebug("showMissingLskfBanner: showing warning about missing lock screen")
        val banner = bannerPreference ?: return
        banner.setTitle(R.string.app_lock_missing_lskf_banner_title)
        banner.setSummary(R.string.app_lock_missing_lskf_banner_summary)
        banner.setAttentionLevel(BannerMessagePreference.AttentionLevel.MEDIUM)
        banner.setPositiveButtonText(R.string.app_lock_missing_lskf_banner_positive_button)
        banner.setPositiveButtonOnClickListener {
            val enrollCredentialIntent =
                Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                }
            try {
                startActivity(enrollCredentialIntent)
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "Unable to start screen lock setup: $e")
            }
        }
        // Remove negative button if it was set by the promo banner state.
        banner.setNegativeButtonText(null)
        banner.setNegativeButtonOnClickListener(null)
        banner.isVisible = true
    }

    /**
     * Configures the promotion banner when biometrics are not enrolled.
     *
     * This displays a promotion banner directing the user to add face or fingerprint unlock.
     */
    private fun showBiometricPromoBanner() {
        logDebug("showBiometricPromoBanner: showing promotion about missing biometrics")
        val banner = bannerPreference ?: return
        banner.setTitle(R.string.app_lock_promote_biometrics_banner_title)
        banner.setSummary(R.string.app_lock_promote_biometrics_banner_summary)
        banner.setAttentionLevel(BannerMessagePreference.AttentionLevel.LOW)
        banner.setPositiveButtonText(R.string.app_lock_promote_biometrics_banner_positive_button)
        banner.setPositiveButtonOnClickListener {
            val enrollBiometricsIntent =
                Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.BIOMETRIC_STRONG,
                    )
                }
            try {
                startActivity(enrollBiometricsIntent)
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "Unable to start biometric enrollment: $e")
            }
        }
        banner.setNegativeButtonText(R.string.app_lock_promote_biometrics_banner_negative_button)
        banner.setNegativeButtonOnClickListener {
            val sharedPrefs =
                requireContext().getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
            sharedPrefs.edit().putBoolean(KEY_BIOMETRIC_BANNER_DISMISSED, /* value= */ true).apply()
            hideBanner()
        }
        banner.isVisible = true
    }

    private fun hideBanner() {
        bannerPreference?.isVisible = false
    }

    /**
     * Toggles the visibility of the fragment root view and the activity top bar. Uses
     * [isContentVisible] to skip redundant calls and avoid layout overhead.
     */
    private fun setContentVisible(visible: Boolean) {
        if (isContentVisible == visible) {
            logDebug("setContentVisible: already $visible, skipping")
            return
        }
        isContentVisible = visible

        val visibility = if (visible) View.VISIBLE else View.INVISIBLE

        view?.visibility = visibility
        activity
            ?.findViewById<View>(com.android.settingslib.collapsingtoolbar.R.id.collapsing_toolbar)
            ?.visibility = visibility
        activity?.findViewById<View>(R.id.action_bar)?.visibility = visibility
    }

    private fun updateIntroPreference() {
        val pref = introPreference ?: return
        val context = requireContext()
        pref.title = getAuthMethodsString(context, UserHandle.myUserId())
    }

    private fun getAuthMethodsString(context: Context, userId: Int): String {
        val credentialType = lockPatternUtils?.getCredentialTypeForUser(userId)

        if (credentialType == null || credentialType == LockPatternUtils.CREDENTIAL_TYPE_NONE) {
            return context.getString(R.string.app_lock_intro_auth_missing_lock)
        }

        val enrollmentStatus = biometricManager?.enrollmentStatus ?: emptyMap()
        val fingerprintStatus = enrollmentStatus[BiometricManager.TYPE_FINGERPRINT]
        val hasFingerprint =
            fingerprintStatus != null &&
                fingerprintStatus.strength == BiometricManager.Authenticators.BIOMETRIC_STRONG &&
                fingerprintStatus.enrollmentCount > 0

        val faceStatus = enrollmentStatus[BiometricManager.TYPE_FACE]
        val hasFace =
            faceStatus != null &&
                faceStatus.strength == BiometricManager.Authenticators.BIOMETRIC_STRONG &&
                faceStatus.enrollmentCount > 0

        val stringRes =
            when (credentialType) {
                LockPatternUtils.CREDENTIAL_TYPE_PATTERN -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_intro_auth_fp_face_pattern
                    } else if (hasFingerprint) {
                        R.string.app_lock_intro_auth_fp_pattern
                    } else if (hasFace) {
                        R.string.app_lock_intro_auth_face_pattern
                    } else {
                        R.string.app_lock_intro_auth_pattern
                    }
                }
                LockPatternUtils.CREDENTIAL_TYPE_PIN -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_intro_auth_fp_face_pin
                    } else if (hasFingerprint) {
                        R.string.app_lock_intro_auth_fp_pin
                    } else if (hasFace) {
                        R.string.app_lock_intro_auth_face_pin
                    } else {
                        R.string.app_lock_intro_auth_pin
                    }
                }
                else -> {
                    if (hasFingerprint && hasFace) {
                        R.string.app_lock_intro_auth_fp_face_password
                    } else if (hasFingerprint) {
                        R.string.app_lock_intro_auth_fp_password
                    } else if (hasFace) {
                        R.string.app_lock_intro_auth_face_password
                    } else {
                        R.string.app_lock_intro_auth_password
                    }
                }
            }

        return context.getString(stringRes)
    }

    private fun updateFooterPreference() {
        val pref = footerPreference ?: return
        val context = requireContext()

        pref.summary =
            replaceBulletPointSpans(
                SpannableString(
                    HtmlCompat.fromHtml(
                        getString(R.string.app_lock_page_footer),
                        HtmlCompat.FROM_HTML_MODE_COMPACT,
                    )
                )
            )
        val helpUrl = context.getString(com.android.internal.R.string.config_appLockHelpLink)
        if (helpUrl.isNotBlank()) {
            val trimmedUrl = helpUrl.trim()
            val uri =
                if (
                    trimmedUrl.startsWith("http://", ignoreCase = true) ||
                        trimmedUrl.startsWith("https://", ignoreCase = true)
                ) {
                    trimmedUrl.toUri()
                } else {
                    "https://$trimmedUrl".toUri()
                }
            val intent = Intent(Intent.ACTION_VIEW, uri)
            if (intent.resolveActivity(context.packageManager) != null) {
                pref.setLearnMoreAction {
                    try {
                        context.startActivity(intent)
                    } catch (e: ActivityNotFoundException) {
                        Log.e(TAG, "Failed to launch the help link $e")
                    }
                }
                pref.setLearnMoreText(context.getString(R.string.app_lock_page_learn_more))
            }
        }
    }

    private fun replaceBulletPointSpans(spannable: Spannable): Spannable {
        for (bulletSpan in
            spannable.getSpans(/* start= */ 0, spannable.length, BulletSpan::class.java)) {
            // It is not possible to change the gap width on an existing BulletSpan. Therefore, we
            // need to create a new BulletSpan with the correct gap width and remove the original
            // BulletSpan that had the wrong gap width.
            spannable.setSpan(
                BulletSpan(BULLET_SPAN_GAP_WIDTH),
                spannable.getSpanStart(bulletSpan),
                spannable.getSpanEnd(bulletSpan),
                spannable.getSpanFlags(bulletSpan),
            )
            spannable.removeSpan(bulletSpan)
        }
        return spannable
    }

    private fun logDebug(msg: String) {
        if (DEBUG) {
            Log.d(TAG, msg)
        }
    }

    companion object {
        private const val TAG = "AppLockFragment"
        private const val BULLET_SPAN_GAP_WIDTH = 40
        private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)

        const val KEY_APP_LOCK_INTRO = "app_lock_intro"
        const val KEY_APP_LOCK_FOOTER = "app_lock_footer"
        /**
         * Key used to persist the authenticated state in [onSaveInstanceState] across configuration
         * changes (e.g. screen rotation).
         */
        private const val KEY_IS_AUTHED = "is_authed"
        /**
         * Key used to pass the pre-authenticated state from [AppLockAuthenticationActivity] as a
         * boolean extra in the fragment arguments bundle.
         */
        const val KEY_PRE_AUTHED = "pre_authed"
        internal val SHARED_PREFS_NAME = AppLockFragment::class.java.name + "_prefs"
        internal const val KEY_APP_LOCK_BANNER = "app_lock_banner"
        internal const val KEY_BIOMETRIC_BANNER_DISMISSED = "app_lock_biometric_banner_dismissed"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.safety_center_app_lock_page) {
                override fun isPageSearchEnabled(context: Context): Boolean =
                    AppLockPreferenceController.isAvailable(context)
            }
    }
}
