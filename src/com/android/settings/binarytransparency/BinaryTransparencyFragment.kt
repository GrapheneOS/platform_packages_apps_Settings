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

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.preference.Preference
import com.android.keyattestation.verifier.VerifiedBootState
import com.android.settings.R
import com.android.settings.binarytransparency.AttestationUtils.AttestedBuildInformation
import com.android.settings.dashboard.DashboardFragment
import com.android.settingslib.widget.FooterPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fragment for displaying binary transparency information. */
class BinaryTransparencyFragment() : DashboardFragment() {

    private val expandableInformation: MutableMap<String, Boolean> = mutableMapOf<String, Boolean>()

    override fun getPreferenceScreenResId() = R.xml.binary_transparency_screen

    override fun getLogTag() = TAG

    override fun getMetricsCategory() = SettingsEnums.ANDROID_OS_VERIFICATION

    override fun onAttach(context: Context) {
        super.onAttach(context)

        lifecycleScope.launch {
            setFooterPreference()
            generateAndValidateKeyAttestationCertificate()
        }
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

    private suspend fun getBuildInformation(
        challenge: ByteArray
    ): Map<AttestedBuildInformation, String?> {
        val certs = AttestationUtils.generateAttestationCertificate(challenge)
        if (certs == null) {
            Log.e(TAG, "Failed to generate attestation certificate")
            return emptyMap<AttestedBuildInformation, String?>()
        }

        if (!AttestationUtils.validateCertificateChain(certs, challenge)) {
            Log.e(TAG, "Failed to validate attestation certificate")
            return emptyMap<AttestedBuildInformation, String?>()
        }

        return AttestationUtils.extractBuildInformation(certs)
    }

    private suspend fun displayBuildInformation(
        buildInformation: Map<AttestedBuildInformation, String?>
    ) {
        withStarted {
            val vbmetaDigest = buildInformation[AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY]

            // TODO(b/498739337): fetchBuildInformation(vbmetaDigest) from the server.
            val bootloaderLocked = buildInformation[AttestedBuildInformation.BOOTLOADER_LOCKED_KEY]

            if (bootloaderLocked != null) {
                expandableInformation[BOOTLOADER_LOCKED_KEY] = bootloaderLocked.toBoolean()
            }

            val rootedBuild = buildInformation[AttestedBuildInformation.VERIFIED_BOOT_STATE_KEY]
            if (rootedBuild != null) {
                expandableInformation[ROOT_ACCESS_KEY] =
                    rootedBuild.equals(VerifiedBootState.VERIFIED.toString(), ignoreCase = true)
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
        private const val VERIFIER_WEB_SERVICE_URL = ""
        private const val BINARY_TRANSPARENCY_API_URL = ""
        private const val BINARY_TRANSPARENCY_API_PATH = "/v1:fetchBuildInformation/vbmeta/"
        private const val DEVICE_INFO_PREFERENCE_KEY = "abt_device_information_preference"
        private const val FOOTER_PREFERENCE_KEY = "abt_footer_preference_key"

        private const val CHALLENGE_LENGTH = 32

        public const val CERTIFIED_BUILD_KEY = "abt_official_certified_build_preference_group"
        public const val BUILD_PREVALENCE_KEY = "abt_build_prevalence_preference_group"
        public const val BOOTLOADER_LOCKED_KEY = "abt_bootloader_locked_preference_group"
        public const val ROOT_ACCESS_KEY = "abt_root_access_preference_group"
    }
}
