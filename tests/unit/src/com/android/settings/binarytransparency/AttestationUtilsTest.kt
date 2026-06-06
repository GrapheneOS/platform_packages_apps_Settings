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

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.security.cert.X509Certificate
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@RunWith(AndroidJUnit4::class)
class AttestationUtilsTest {

    @Test
    fun extractBuildInformation_emptyCerts_returnsEmptyMap() {
        val result = AttestationUtils.extractBuildInformation(emptyList())

        assertThat(result).isEmpty()
    }

    @Test
    fun toPemString_validCert_returnsCorrectPemFormat() {
        val mockCert = mock(X509Certificate::class.java)
        `when`(mockCert.encoded).thenReturn("test_bytes".toByteArray())

        val pem = AttestationUtils.toPemString(mockCert)

        assertThat(pem).startsWith("-----BEGIN CERTIFICATE-----")
        assertThat(pem).endsWith("-----END CERTIFICATE-----")
        assertThat(pem).contains("dGVzdF9ieXRlcw==")
    }
}
