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

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.security.cert.X509Certificate
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NetworkUtilsTest {

    @Test
    fun readFromNetwork_invalidUrl_throwsIOException() {
        // Verifies that IOException is thrown when network operations fail.
        assertThrows(IOException::class.java) {
            NetworkUtils.readFromNetwork("http://invalid.url.that.should.fail")
        }
    }

    @Test
    fun postAttestationToWebApp_networkException_safelyCaught() {
        val mockCert = mock(X509Certificate::class.java)
        `when`(mockCert.encoded).thenReturn("test_bytes".toByteArray())

        // This should not throw any exception because of the try-catch block.
        NetworkUtils.postAttestationToWebApp("test_session", listOf(mockCert))

        // If we reach here, it didn't crash.
        assertThat(true).isTrue()
    }
}
