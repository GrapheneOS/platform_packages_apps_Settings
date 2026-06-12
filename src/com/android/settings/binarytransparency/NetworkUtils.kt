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

import android.net.Uri
import android.util.Log
import com.android.settings.binarytransparency.AttestationUtils.toPemString
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.X509Certificate

/** Utility class for network operations. */
object NetworkUtils {

    const val TAG = "BinaryTransparencyNetworkUtils"

    /**
     * Reads data from a network URL.
     *
     * @param url The URL to read from.
     * @return The data read from the URL as a string.
     * @throws IOException If the connection fails or returns a non-OK response.
     */
    fun readFromNetwork(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 2000
        connection.readTimeout = 2000
        connection.requestMethod = "GET"
        connection.connect()
        return if (connection.responseCode == HttpURLConnection.HTTP_OK) {
            connection.inputStream.bufferedReader().use { it.readText() }
        } else {
            Log.e(TAG, "Service failed to return OK, response code: ${connection.responseCode}")
            throw IOException("Response code: ${connection.responseCode}")
        }
    }

    /**
     * Posts the attestation certificate to the web app.
     *
     * @param sessionId The session ID.
     * @param certs The list of certificates in the certificate chain.
     */
    fun postAttestationToWebApp(sessionId: String, certs: List<X509Certificate>) {
        val certsBase64 = certs.map { toPemString(it) }.joinToString("\n")
        val uri =
            Uri.parse(VerifyAnotherDeviceActivity.WEB_APP_URL)
                .buildUpon()
                .appendPath("session")
                .appendPath(sessionId)
                .build()
        val url = URL(uri.toString())
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/x-pem-file")

        java.io.OutputStreamWriter(connection.outputStream).use { it.write(certsBase64) }

        if (connection.responseCode == HttpURLConnection.HTTP_OK) {
            Log.i(TAG, "Successfully posted attestation to web app")
        } else {
            Log.e(TAG, "Failed to post attestation, response code: ${connection.responseCode}")
            throw RuntimeException("Response code: ${connection.responseCode}")
        }
    }
}
