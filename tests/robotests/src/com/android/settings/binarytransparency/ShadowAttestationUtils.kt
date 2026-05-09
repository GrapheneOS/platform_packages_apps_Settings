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

import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import org.mockito.Mockito.mock
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(AttestationUtils::class)
class ShadowAttestationUtils {

    companion object {
        var generateAttestationCertificateBehavior: () -> List<X509Certificate> = {
            listOf(mock(X509Certificate::class.java))
        }
        var trustAnchorsBehavior: () -> Set<TrustAnchor> = {
            setOf(TrustAnchor(mock(X509Certificate::class.java), null))
        }
        var validateCertificateChainResult: Boolean = true
        var extractBuildInformationResult: Map<AttestationUtils.AttestedBuildInformation, String?> =
            mapOf(AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY to "test_hash")

        fun reset() {
            generateAttestationCertificateBehavior = { listOf(mock(X509Certificate::class.java)) }
            trustAnchorsBehavior = { setOf(TrustAnchor(mock(X509Certificate::class.java), null)) }
            validateCertificateChainResult = true
            extractBuildInformationResult =
                mapOf(
                    AttestationUtils.AttestedBuildInformation.VERIFIED_BOOT_HASH_KEY to "test_hash"
                )
        }
    }

    @Implementation
    fun generateAttestationCertificate(challenge: ByteArray): List<X509Certificate> {
        return generateAttestationCertificateBehavior()
    }

    @Implementation
    fun getProdAnchors(): Set<TrustAnchor> {
        return trustAnchorsBehavior()
    }

    @Implementation
    fun validateCertificateChain(certs: List<X509Certificate>, challenge: ByteArray): Boolean {
        return validateCertificateChainResult
    }

    @Implementation
    fun extractBuildInformation(
        certs: List<X509Certificate>
    ): Map<AttestationUtils.AttestedBuildInformation, String?> {
        return extractBuildInformationResult
    }
}
