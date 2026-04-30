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

import android.os.SystemProperties
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.android.keyattestation.verifier.KeyDescription
import com.android.keyattestation.verifier.VerificationResult
import com.android.keyattestation.verifier.Verifier
import com.android.keyattestation.verifier.asX509Certificate
import com.android.keyattestation.verifier.challengecheckers.ChallengeMatcher
import com.google.gson.Gson
import com.google.protobuf.ByteString
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Utility class for attestation certificate generation and validation. */
object AttestationUtils {
    const val TAG = "AttestationUtils"
    const val KEYSTORE_ALIAS = "verifier-attestation-key"

    val prodAnchors by lazy {
        val url = SystemProperties.get("android.transparency.roots_url")
        if (url == null || url.isEmpty()) {
            Log.e(TAG, "Roots URL is null or empty, skipping certificate chain validation")
            return@lazy emptySet()
        }
        try {
            Gson()
                .fromJson(URL(url).readText(), Array<String>::class.java)
                .map { TrustAnchor(it.asX509Certificate(), null) }
                .toSet()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download or parse roots", e)
            emptySet()
        }
    }

    // Enum class representing the attested build information.
    enum class AttestedBuildInformation {
        BRAND_KEY,
        PRODUCT_KEY,
        DEVICE_KEY,
        MODEL_KEY,
        BOOTLOADER_LOCKED_KEY,
        VERIFIED_BOOT_STATE_KEY,
        VERIFIED_BOOT_HASH_KEY,
        BUILD_SECURITY_LEVEL_KEY,
        IMEI_KEY,
        IMEI_2_KEY,
    }

    /**
     * Generates an attestation certificate using the Android Keystore.
     *
     * @param challenge The challenge to be used for generating the certificate.
     * @return The list of certificates in the certificate chain.
     */
    fun generateAttestationCertificate(challenge: ByteArray): List<X509Certificate>? {
        return try {
            val keyPairGenerator =
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            keyPairGenerator.initialize(
                KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                    .setAttestationIds(
                        intArrayOf(android.security.keystore.AttestationUtils.ID_TYPE_IMEI)
                    )
                    .setDevicePropertiesAttestationIncluded(true)
                    .build()
            )
            keyPairGenerator.generateKeyPair()

            val keyStore = KeyStore.getInstance("AndroidKeyStore")
            keyStore.load(null)
            keyStore
                .getCertificateChain(KEYSTORE_ALIAS)
                .orEmpty()
                .map { it as X509Certificate }
                .toList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate attestation certificate", e)
            emptyList()
        }
    }

    /**
     * Validates the certificate chain using the Android Attestation Verifier library.
     *
     * @param certList The list of certificates in the certificate chain.
     * @param challenge The challenge to be used for validating the certificate.
     * @return True if the certificate chain is valid, false otherwise.
     */
    suspend fun validateCertificateChain(
        certList: List<X509Certificate>,
        challenge: ByteArray,
    ): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (certList.isEmpty()) {
                    Log.e(TAG, "Attestation certificate is null")
                    return@withContext false
                }

                if (prodAnchors.isEmpty()) {
                    Log.e(TAG, "Prod anchors are empty, skipping certificate chain validation")
                    return@withContext false
                }

                val verifier = Verifier({ prodAnchors }, { emptySet() }, Instant::now)
                val result =
                    verifier.verify(certList, ChallengeMatcher(ByteString.copyFrom(challenge)))
                result is VerificationResult.Success
            } catch (e: Exception) {
                Log.e(TAG, "Failed to validate certificate chain", e)
                false
            }
        }

    /**
     * Extracts the build information from the attestation certificate.
     *
     * @param certs The list of certificates in the certificate chain.
     * @return The map of attested build information.
     */
    fun extractBuildInformation(
        certs: List<X509Certificate>?
    ): Map<AttestedBuildInformation, String?> {
        if (certs == null) {
            Log.e(TAG, "Attestation certificate is null")
            return emptyMap()
        }
        val cert = certs.first()
        try {
            val keyDescription = KeyDescription.parseFrom(cert)
            return mapOf<AttestedBuildInformation, String?>(
                AttestedBuildInformation.BRAND_KEY to
                    keyDescription.hardwareEnforced.attestationIdBrand,
                AttestedBuildInformation.PRODUCT_KEY to
                    keyDescription.hardwareEnforced.attestationIdProduct,
                AttestedBuildInformation.DEVICE_KEY to
                    keyDescription.hardwareEnforced.attestationIdDevice,
                AttestedBuildInformation.MODEL_KEY to
                    keyDescription.hardwareEnforced.attestationIdModel,
                AttestedBuildInformation.BOOTLOADER_LOCKED_KEY to
                    keyDescription.hardwareEnforced.rootOfTrust?.deviceLocked.toString(),
                AttestedBuildInformation.VERIFIED_BOOT_STATE_KEY to
                    keyDescription.hardwareEnforced.rootOfTrust?.verifiedBootState.toString(),
                AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY to
                    keyDescription.hardwareEnforced.rootOfTrust?.verifiedBootHash?.toHex(),
                AttestedBuildInformation.BUILD_SECURITY_LEVEL_KEY to
                    keyDescription.keyMintSecurityLevel.toString(),
                AttestedBuildInformation.IMEI_KEY to
                    keyDescription.hardwareEnforced.attestationIdImei,
                AttestedBuildInformation.IMEI_2_KEY to
                    keyDescription.hardwareEnforced.attestationIdSecondImei,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract build information", e)
            return emptyMap<AttestedBuildInformation, String?>()
        }
    }

    private fun ByteString.toHex(): String {
        return this.toByteArray()
            .map { java.lang.String.format("%02x", it) }
            .joinToString("")
            .uppercase()
    }

    internal fun toPemString(cert: X509Certificate): String? {
        try {
            val startHeader = "-----BEGIN CERTIFICATE-----"
            val endHeader = "-----END CERTIFICATE-----"
            return Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
                .chunked(64)
                .joinToString("\n")
                .let { "$startHeader\n$it\n$endHeader" }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse certificate to PEM string", e)
            return null
        }
    }
}
