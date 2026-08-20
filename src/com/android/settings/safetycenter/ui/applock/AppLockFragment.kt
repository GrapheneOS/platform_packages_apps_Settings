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
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BulletSpan
import android.util.Log
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import com.android.internal.widget.LockPatternUtils
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.overlay.FeatureFactory
import com.android.settings.password.ChooseLockGeneric.ChooseLockGenericFragment
import com.android.settings.safetycenter.AppLockSafetySource
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.applock.AppLockAuthTracker
import com.android.settingslib.search.SearchIndexable
import com.android.settingslib.widget.BannerMessagePreference
import com.android.settingslib.widget.ButtonPreference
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
// LINT.IfChange
@SearchIndexable
class AppLockFragment : DashboardFragment() {

    private var introPreference: TopIntroPreference? = null
    private var bannerPreference: BannerMessagePreference? = null
    private var mainFooterPreference: FooterPreference? = null
    private var privateSpaceFooterPreference: FooterPreference? = null
    private var privateSpaceButtonPreference: ButtonPreference? = null

    private var biometricManager: BiometricManager? = null
    private var lockPatternUtils: LockPatternUtils? = null
    private var keyguardManager: KeyguardManager? = null
    private var cancellationSignal: CancellationSignal? = null
    private var isContentVisible: Boolean? = null

    /**
     * Launcher for the App Lock permission review flow. Shows a dialog with apps holding similar
     * permissions for user awareness before enabling App Lock on sensitive applications. Registered
     * in [setUpAppListController] during [onCreatePreferences], persisted via
     * [savePendingPackageForAppListController] during [onSaveInstanceState], and handled by
     * [AppLockMainAppListPreferenceController.onPermissionReviewResult].
     */
    private val permissionReviewLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            onPermissionReviewResult(result.resultCode, result.data)
        }

    private val isDeviceSecure: Boolean
        get() = keyguardManager?.isDeviceSecure(requireContext().userId) ?: false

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
        if (!AppLockPreferenceController.isAvailable(requireContext())) {
            Log.w(TAG, "App Lock is not available, finishing")
            activity?.finish()
            return
        }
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

        // Mark the feature as discovered upon a direct visit to the settings page.
        // This prevents future promotion cards from appearing in Safety Center or Launcher.
        val context = requireContext()
        val userId = context.userId
        AppLockSafetySource.setAppLockSettingsDiscovered(context, userId)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        introPreference = findPreference(KEY_APP_LOCK_INTRO)
        bannerPreference = findPreference(KEY_APP_LOCK_BANNER)
        mainFooterPreference = findPreference(KEY_APP_LOCK_MAIN_FOOTER)
        privateSpaceFooterPreference = findPreference(KEY_PRIVATE_SPACE_FOOTER)
        privateSpaceButtonPreference = findPreference(KEY_PRIVATE_SPACE_BUTTON_PREF)

        val context = requireContext()
        biometricManager = context.getSystemService(BiometricManager::class.java)
        keyguardManager = context.getSystemService(KeyguardManager::class.java)
        lockPatternUtils =
            FeatureFactory.featureFactory.securityFeatureProvider.getLockPatternUtils(context)

        setUpAppListController(savedInstanceState)
        setUpMainFooter()
        setUpPrivateSpacePromo()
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
        savePendingPackageForAppListController(outState)
        if (isChangingConfig) {
            saveDisplayedPackageOrderForAppListController(outState)
        }
    }

    override fun onStart() {
        super.onStart()
        // Secure the host activity against screenshot capture in the Recents screen while this
        // sensitive fragment is active and visible. This is restored in onStop.
        activity?.let { AppLockActivityHelper.setupRecentsPrivacy(it) }
        logDebug("onStart: isSecure=$isDeviceSecure, isAuthed=${AppLockAuthTracker.isAuthed}")

        if (isDeviceSecure) {
            val controller = use(AppLockMainAppListPreferenceController::class.java)
            val isLoaded = controller?.isLoaded ?: false
            if (!isLoaded) {
                setLoading(/* loading= */ true, /* animate= */ false)
            }
            if (!AppLockAuthTracker.isAuthed) {
                logDebug("onStart: secure & not authed, showing biometric prompt")
                setContentVisible(false)
                cancellationSignal = CancellationSignal()
                val context = requireContext()
                AppLockAuthHelper.showBiometricPrompt(
                    context = context,
                    cancellationSignal = cancellationSignal!!,
                    executor = context.mainExecutor,
                    callback = authenticationCallback,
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

        setLoading(/* loading= */ false, /* animate= */ false)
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
            activity?.let { AppLockActivityHelper.restoreRecentsPrivacy(it) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Reset the tracker so that if the view is recreated (e.g., fragment restored from
        // backstack), the next call to setContentVisible will always execute and apply to the new
        // views.
        isContentVisible = null
    }

    override fun onDestroy() {
        val controller = use(AppLockMainAppListPreferenceController::class.java)
        controller?.listener = null
        super.onDestroy()
    }

    private val authenticationCallback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                logDebug("Authentication succeeded, showing app preferences")
                AppLockAuthTracker.isAuthed = true
                updateBanner()
                setContentVisible(true)
                val controller = use(AppLockMainAppListPreferenceController::class.java)
                if (controller?.isLoaded == true) {
                    setLoading(/* loading= */ false, /* animate= */ true)
                }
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
                Log.w(TAG, "No activity found for ACTION_BIOMETRIC_ENROLL, falling back to " +
                        "ChooseLockGenericFragment", e)
                val extras = Bundle().apply {
                    putBoolean(ChooseLockGenericFragment.HIDE_INSECURE_OPTIONS, true)
                }
                SubSettingLauncher(requireContext())
                    .setDestination(ChooseLockGenericFragment::class.java.name)
                    .setSourceMetricsCategory(metricsCategory)
                    .setExtras(extras)
                    .launch()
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
        val banner = bannerPreference ?: return

        val enrollmentStatus = biometricManager?.enrollmentStatus
        if (enrollmentStatus.isNullOrEmpty()) {
            hideBanner()
            return
        }

        val hasFingerprint = AppLockAuthHelper.isStrongBiometricSupportedForType(
            enrollmentStatus, BiometricManager.TYPE_FINGERPRINT)
        val hasFace = AppLockAuthHelper.isStrongBiometricSupportedForType(
            enrollmentStatus, BiometricManager.TYPE_FACE)
        val titleRes = when {
            hasFingerprint && hasFace -> R.string.app_lock_promote_biometrics_banner_title_fp_face
            hasFingerprint -> R.string.app_lock_promote_biometrics_banner_title_fp
            hasFace -> R.string.app_lock_promote_biometrics_banner_title_face
            else -> null // Unknown biometric strong authenticator, hide banner.
        } ?: run {
            hideBanner()
            return
        }

        logDebug("showBiometricPromoBanner: showing promotion about missing biometrics")
        banner.setTitle(titleRes)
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
        pref.title = getAuthMethodsString(context, context.userId)
    }

    private fun getAuthMethodsString(context: Context, userId: Int): String {
        val credentialType = lockPatternUtils?.getCredentialTypeForUser(userId)

        if (credentialType == null || credentialType == LockPatternUtils.CREDENTIAL_TYPE_NONE) {
            return context.getString(R.string.app_lock_intro_auth_missing_lock)
        }

        val hasFingerprint =
            AppLockAuthHelper.hasStrongBiometricsEnrolled(
                biometricManager,
                BiometricManager.TYPE_FINGERPRINT,
            )
        val hasFace =
            AppLockAuthHelper.hasStrongBiometricsEnrolled(
                biometricManager,
                BiometricManager.TYPE_FACE,
            )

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

    private fun setUpMainFooter() {
        val pref = mainFooterPreference ?: return
        val context = requireContext()

        pref.order = MAIN_FOOTER_PREFERENCE_ORDER

        // Parse the HTML footer, trim trailing newlines introduced by the parser for block tags
        // (like </ul>), and format the list item bullet point spacing.
        val htmlSpanned =
            HtmlCompat.fromHtml(
                getString(R.string.app_lock_main_footer),
                HtmlCompat.FROM_HTML_MODE_COMPACT,
            )
        pref.summary = replaceBulletPointSpans(SpannableString(htmlSpanned.trimTrailing()))

        // Set up the "Learn More" link if a valid help URL is configured and resolvable.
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
                pref.setLearnMoreText(
                    context.getString(R.string.app_lock_page_main_footer_learn_more)
                )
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

    /**
     * Trims trailing whitespace characters (including newlines) from a [CharSequence].
     *
     * Unlike [String.trimEnd], this extension function uses [subSequence] to ensure that formatting
     * spans (e.g., [BulletSpan]) attached to a [Spanned] or [Spannable] string are preserved in the
     * trimmed result.
     */
    private fun CharSequence.trimTrailing(): CharSequence {
        var len = length
        // HtmlCompat.fromHtml often appends trailing newlines for HTML block elements (e.g.,
        // </ul>).
        // We trim them to avoid rendering extra blank vertical space on screen.
        while (len > 0 && this[len - 1].isWhitespace()) {
            len--
        }
        return subSequence(0, len)
    }

    /**
     * Configures the Private Space promo description footer and its action button. Sets their
     * order, styling, visibility, and action listeners. This should be called once when the
     * preference screen is initialized.
     */
    private fun setUpPrivateSpacePromo() {
        val privateSpaceSupported = AppLockPrivateSpacePromoFragment.isSupported(requireContext())
        privateSpaceFooterPreference?.let {
            it.setIconVisibility(View.GONE)
            it.order = MAIN_FOOTER_PREFERENCE_ORDER + 1
            it.isVisible = privateSpaceSupported
        }
        privateSpaceButtonPreference?.let {
            it.order = MAIN_FOOTER_PREFERENCE_ORDER + 2
            it.isVisible = privateSpaceSupported
            it.setOnClickListener {
                AppLockPrivateSpacePromoFragment()
                    .show(childFragmentManager, AppLockPrivateSpacePromoFragment.DIALOG_TAG)
            }
        }
    }

    /**
     * Initializes the [AppLockMainAppListPreferenceController] and restores the package name of the
     * app waiting for App Lock to be enabled from the [savedInstanceState] bundle on configuration
     * changes.
     */
    private fun setUpAppListController(savedInstanceState: Bundle?) {
        val controller = use(AppLockMainAppListPreferenceController::class.java)
        controller?.setPermissionReviewLauncher(permissionReviewLauncher)
        controller?.listener =
            object : AppLockMainAppListPreferenceController.Listener {
                override fun onAppListLoaded() {
                    if (isContentVisible == true) {
                        setLoading(/* loading= */ false, /* animate= */ true)
                    }
                }
            }
        if (savedInstanceState != null) {
            controller?.pendingAppLockEnablement =
                savedInstanceState.getParcelable(
                    KEY_PENDING_APP_LOCK_ENABLEMENT,
                    PendingAppLockEnablement::class.java,
                )
            controller?.initialPackageOrder =
                savedInstanceState.getStringArrayList(KEY_DISPLAYED_PACKAGE_ORDER)
        }
    }

    /**
     * Persists the pending package name of the app to be App Lock enabled in the [outState] bundle,
     * ensuring it is restored across configuration changes.
     */
    private fun savePendingPackageForAppListController(outState: Bundle) {
        val controller = use(AppLockMainAppListPreferenceController::class.java)
        controller?.pendingAppLockEnablement?.let {
            outState.putParcelable(KEY_PENDING_APP_LOCK_ENABLEMENT, it)
        }
    }

    /**
     * Persists the currently displayed package order in the [outState] bundle, ensuring the visual
     * order remains stable across configuration changes like screen rotation.
     */
    private fun saveDisplayedPackageOrderForAppListController(outState: Bundle) {
        val controller = use(AppLockMainAppListPreferenceController::class.java)
        controller?.getDisplayedPackageOrder()?.let {
            outState.putStringArrayList(KEY_DISPLAYED_PACKAGE_ORDER, ArrayList(it))
        }
    }

    @VisibleForTesting
    internal fun onPermissionReviewResult(resultCode: Int, data: Intent?) {
        // Extract EXTRA_PACKAGE_NAME from result data to identify exactly which app's review
        // finished, ensuring accurate state updates when multiple reviews are triggered rapidly.
        val packageName =
            data?.getStringExtra(Intent.EXTRA_PACKAGE_NAME)?.takeIf { it.isNotEmpty() }
        use(AppLockMainAppListPreferenceController::class.java)
            ?.onPermissionReviewResult(resultCode, packageName)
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

        internal const val KEY_APP_LOCK_INTRO = "app_lock_intro"
        internal const val KEY_APP_LOCK_BANNER = "app_lock_banner"
        internal const val KEY_APP_LOCK_MAIN_FOOTER = "app_lock_main_footer"
        internal const val KEY_PRIVATE_SPACE_FOOTER = "app_lock_private_space_footer"
        internal const val KEY_PRIVATE_SPACE_BUTTON_PREF = "app_lock_private_space_button_pref"
        /**
         * The base order for bottom-of-screen preferences. [FooterPreference] defaults its order to
         * [Integer.MAX_VALUE] - 1. To lay out multiple footers and buttons sequentially at the
         * bottom, we override their orders in code starting from this base value.
         * * [mainFooterPreference] is set to [MAIN_FOOTER_PREFERENCE_ORDER] (100)
         * * [privateSpaceFooterPreference] is set to [MAIN_FOOTER_PREFERENCE_ORDER] + 1 (101)
         * * [privateSpaceButtonPreference] is set to [MAIN_FOOTER_PREFERENCE_ORDER] + 2 (102)
         */
        internal const val MAIN_FOOTER_PREFERENCE_ORDER = 100
        /**
         * Key used to persist the authenticated state in [onSaveInstanceState] across configuration
         * changes (e.g. screen rotation).
         */
        private const val KEY_IS_AUTHED = "is_authed"
        /**
         * Key used to pass the pre-authenticated state from [AppLockAuthenticationActivity] as a
         * boolean extra in the fragment arguments bundle.
         */
        internal const val KEY_PRE_AUTHED = "pre_authed"
        internal val SHARED_PREFS_NAME = AppLockFragment::class.java.name + "_prefs"
        internal const val KEY_BIOMETRIC_BANNER_DISMISSED = "app_lock_biometric_banner_dismissed"

        /**
         * Key used to persist the App Lock enablement state of the app pending App Lock enablement
         * across configuration changes.
         */
        private const val KEY_PENDING_APP_LOCK_ENABLEMENT = "pending_app_lock_enablement"

        /** Key used to persist the package order of the app list across configuration changes. */
        private const val KEY_DISPLAYED_PACKAGE_ORDER = "displayed_package_order"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.safety_center_app_lock_page) {
                override fun isPageSearchEnabled(context: Context): Boolean =
                    AppLockPreferenceController.isAvailable(context)
            }
    }
}
// LINT.ThenChange(AppLockApiScreen.kt)
