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

package com.android.settings.binarytransparency

import android.app.AlertDialog
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.binarytransparency.AttestationUtils.AttestedBuildInformation
import com.android.settings.dashboard.DashboardFragment
import com.android.settingslib.widget.FooterPreference
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
import java.security.cert.X509Certificate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fragment for displaying binary transparency information. */
class BinaryTransparencyFragment() : DashboardFragment() {

    private val expandableInformation: MutableMap<String, OptionData> =
        mutableMapOf<String, OptionData>()

    override fun getPreferenceScreenResId() = R.xml.binary_transparency_screen

    override fun getLogTag() = TAG

    override fun getMetricsCategory() = SettingsEnums.ANDROID_OS_VERIFICATION

    override fun onAttach(context: Context) {
        super.onAttach(context)

        lifecycleScope.launch { setFooterPreference() }
        lifecycleScope.launch { generateAndValidateKeyAttestationCertificate() }
    }

    private suspend fun setFooterPreference() {
        withStarted {
            val learnMoreIntent = Intent(Intent.ACTION_VIEW)
            learnMoreIntent.data = Uri.parse("https://www.android.com/safety/security/")
            val footerPreference =
                preferenceScreen.findPreference(FOOTER_PREFERENCE_KEY) as FooterPreference?
            if (footerPreference != null) {
                footerPreference.setLearnMoreText(requireActivity().getString(R.string.learn_more))
                footerPreference.setLearnMoreAction { startActivity(learnMoreIntent) }
            }
        }
    }

    private suspend fun generateAndValidateKeyAttestationCertificate() {
        Log.i(TAG, "generateAndValidateKeyAttestationCertificate")
        val challenge = ByteArray(CHALLENGE_LENGTH)
        java.security.SecureRandom().nextBytes(challenge)

        val buildInformation = withContext(Dispatchers.IO) { getBuildInformation(challenge) }

        displayBuildInformation(buildInformation)
    }

    private fun showAlertDialogAndTerminateActivity(titleResId: Int, messageResId: Int) {
        Log.i(TAG, "showAlertDialogAndTerminateActivity")
        requireActivity().runOnUiThread {
            val inflater = requireActivity().layoutInflater
            val view = inflater.inflate(R.layout.abt_error_dialog, null)

            view.findViewById<TextView>(R.id.dialog_title).setText(titleResId)
            view.findViewById<TextView>(R.id.dialog_message).setText(messageResId)

            val dialog =
                AlertDialog.Builder(requireActivity()).setView(view).setCancelable(false).create()

            view.findViewById<MaterialButton>(R.id.dialog_button).setOnClickListener {
                dialog.dismiss()
                requireActivity().finish()
            }

            dialog.show()
        }
    }

    private suspend fun getBuildInformation(
        challenge: ByteArray
    ): Map<AttestedBuildInformation, String?> {
        val certs: List<X509Certificate>
        try {
            certs = AttestationUtils.generateAttestationCertificate(challenge)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get build information", e)
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_device_failure_title,
                R.string.abt_error_dialog_device_failure,
            )
            return emptyMap()
        }
        Log.i(TAG, "certs: $certs")

        if (AttestationUtils.getProdAnchors().isEmpty()) {
            Log.e(TAG, "Could not download trust anchors")
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_network_error_title,
                R.string.abt_error_dialog_network_error,
            )
            return emptyMap()
        }

        if (!AttestationUtils.validateCertificateChain(certs, challenge)) {
            Log.e(TAG, "Failed to validate attestation certificate")
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_device_failure_title,
                R.string.abt_error_dialog_device_failure,
            )
            return emptyMap()
        }

        val buildInformation = AttestationUtils.extractBuildInformation(certs)

        val vbmetaDigest = buildInformation[AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY]
        if (vbmetaDigest == null || vbmetaDigest.isEmpty()) {
            Log.e(TAG, "could not get verified boot hash")
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_device_failure_title,
                R.string.abt_error_dialog_device_failure,
            )
            return emptyMap()
        }
        val info: String
        try {
            info = getBuildInformationFromNetwork(vbmetaDigest)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get build information from network", e)
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_network_error_title,
                R.string.abt_error_dialog_network_error,
            )
            return emptyMap()
        }
        if (info.isNotEmpty()) {
            val mutableMap = mutableMapOf<String, String>()
            val mapping: Map<String, String> =
                try {
                    Gson().fromJson(info, mutableMap::class.java)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse server response", e)
                    mutableMap
                }
            if (mapping.containsKey("distributionLevel")) {
                expandableInformation[BUILD_PREVALENCE_KEY] =
                    OptionData.PrevalenceData(
                        mapping["distributionLevel"] == "DISTRIBUTION_LEVEL_LARGE"
                    )
            }
            if (mapping.containsKey("certifiedBuild")) {
                expandableInformation[CERTIFIED_BUILD_KEY] =
                    OptionData.PlayProtectData(mapping["certifiedBuild"] == "APPROVED_BUILD")
            }
        } else {
            Log.e(TAG, "Server returned empty response")
            showAlertDialogAndTerminateActivity(
                R.string.abt_error_dialog_network_error_title,
                R.string.abt_error_dialog_network_error,
            )
            return emptyMap()
        }

        return buildInformation
    }

    private fun getBuildInformationFromNetwork(vbmetaDigest: String): String {
        val url =
            Uri.parse(BINARY_TRANSPARENCY_API_URL)
                .buildUpon()
                .appendEncodedPath(BINARY_TRANSPARENCY_API_PATH)
                .appendPath(vbmetaDigest)
                .build()
        Log.i(TAG, "url: $url")
        return NetworkUtils.readFromNetwork(url.toString())
    }

    private suspend fun displayBuildInformation(
        buildInformation: Map<AttestedBuildInformation, String?>
    ) {
        withStarted {
            val bootloaderLocked = buildInformation[AttestedBuildInformation.BOOTLOADER_LOCKED_KEY]
            if (bootloaderLocked != null) {
                expandableInformation[BOOTLOADER_LOCKED_KEY] =
                    OptionData.BootloaderData(bootloaderLocked.toBoolean())
            }

            val verifiedBootState =
                buildInformation[AttestedBuildInformation.VERIFIED_BOOT_STATE_KEY]
            if (verifiedBootState != null) {
                val bootStatus =
                    when (verifiedBootState) {
                        "VERIFIED" -> BootStatus.VERIFIED
                        "SELF_SIGNED" -> BootStatus.SELF_SIGNED
                        "UNVERIFIED" -> BootStatus.UNVERIFIED
                        "FAILED" -> BootStatus.FAILED
                        else -> BootStatus.UNVERIFIED // Default fallback
                    }
                expandableInformation[BOOT_STATE_KEY] = OptionData.BootData(bootStatus)
            }

            use(ExpandableOptionsPreferenceController::class.java)
                .setExpandableInformation(expandableInformation)

            use(ExpandableOptionsPreferenceController::class.java)
                .displayPreference(preferenceScreen)
            setDeviceInformationPreference(buildInformation)
        }
    }

    private fun setDeviceInformationPreference(buildInfo: Map<AttestedBuildInformation, String?>) {
        val preference = preferenceScreen.findPreference(DEVICE_INFO_PREFERENCE_KEY) as Preference?

        val extra: Bundle? = preference?.extras

        extra?.putString(
            DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation,
            buildInfo[AttestedBuildInformation.MODEL_KEY] ?: "",
        )
        extra?.putString(
            DeviceIdentifierFragment.DeviceIdentifier.BUILD_NUMBER.representation,
            android.os.Build.ID ?: "",
        )
        extra?.putString(
            DeviceIdentifierFragment.DeviceIdentifier.BOOT_HASH.representation,
            buildInfo[AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY] ?: "",
        )
        extra?.putString(
            DeviceIdentifierFragment.DeviceIdentifier.IMEI.representation,
            getImeiInformation(
                buildInfo[AttestedBuildInformation.IMEI_KEY] ?: "",
                buildInfo[AttestedBuildInformation.IMEI_2_KEY] ?: "",
            ),
        )
    }

    private fun getImeiInformation(imei: String, imei2: String): String {
        if (imei2 != "") {
            return "$imei\n$imei2"
        }
        return imei
    }

    companion object {
        private const val TAG = "BinaryTransparencyFragment"
        private const val BINARY_TRANSPARENCY_API_URL =
            "https://androidbinarytransparency.googleapis.com"
        private const val BINARY_TRANSPARENCY_API_PATH = "v1:fetchBuildInformation/vbmeta"
        private const val DEVICE_INFO_PREFERENCE_KEY = "abt_device_information_preference"
        private const val FOOTER_PREFERENCE_KEY = "abt_footer_preference_key"

        private const val CHALLENGE_LENGTH = 32

        public const val CERTIFIED_BUILD_KEY = "abt_official_certified_build_preference_group"
        public const val BUILD_PREVALENCE_KEY = "abt_build_prevalence_preference_group"
        public const val BOOTLOADER_LOCKED_KEY = "abt_bootloader_locked_preference_group"
        public const val BOOT_STATE_KEY = "abt_boot_state_preference_group"
    }
}
