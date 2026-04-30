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

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.android.settings.R
import com.android.settings.binarytransparency.AttestationUtils.AttestedBuildInformation
import com.google.android.setupcompat.template.FooterBarMixin
import com.google.android.setupcompat.template.FooterButton
import com.google.android.setupdesign.GlifLayout
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.X509Certificate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fragment for step 4 of verifying the device with another device. */
class VerifyAnotherDeviceStep4Fragment : Fragment() {

    private val handler = Handler(Looper.getMainLooper())
    private val navigateToResult = Runnable {
        if (isAdded) {
            (activity as? VerifyAnotherDeviceActivity)?.showStep(VerifyAnotherDeviceActivity.RESULT)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.verify_another_device_step4, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val glifLayout = view.findViewById<GlifLayout>(R.id.setup_wizard_layout)
        val mixin = glifLayout.getMixin(FooterBarMixin::class.java)

        mixin.secondaryButton =
            FooterButton.Builder(requireContext())
                .setText(R.string.cancel)
                .setListener { activity?.finish() }
                .setButtonType(FooterButton.ButtonType.CANCEL)
                .setTheme(com.google.android.setupdesign.R.style.SudGlifButton_Secondary)
                .build()

        lifecycleScope.launch {
            val activity = activity as? VerifyAnotherDeviceActivity ?: return@launch
            val scannedInfo = activity.scannedInformation
            if (scannedInfo.isEmpty()) {
                Log.e(TAG, "Scanned information is empty")
                handler.post(navigateToResult)
                return@launch
            }

            // 2. Split the information to get challenge and session id
            // Assuming format is session_id/challenge
            var parts = scannedInfo.split("/")
            if (parts.size <= 2) {
                Log.e(TAG, "Invalid scanned information format: $scannedInfo")
                handler.post(navigateToResult)
                return@launch
            }
            parts = parts.takeLast(2)
            val challengeString = parts.first()
            val sessionId = parts.last()
            Log.i(TAG, "sessionId: $sessionId, challengeString: $challengeString")
            val challengeBytes = challengeString.toByteArray(Charsets.UTF_8)

            // 3. use the challenge to generate attestation certificate via Android Keystore
            val buildInfo =
                withContext(Dispatchers.IO) {
                    val certs = AttestationUtils.generateAttestationCertificate(challengeBytes)
                    Log.i(TAG, "certs size: ${certs?.size}")
                    if (certs == null) {
                        Log.e(TAG, "Failed to generate attestation certificate")
                        return@withContext emptyMap<AttestedBuildInformation, String?>()
                    }

                    // 4. Post the attestation certificate to the web app with session id
                    postAttestationToWebApp(sessionId, certs)

                    // 5. Take the information from the attestation certificate and pass it to the
                    // next step
                    AttestationUtils.extractBuildInformation(certs)
                }

            activity.buildInformation = buildInfo
            handler.post(navigateToResult)
        }
    }

    private suspend fun postAttestationToWebApp(sessionId: String, certs: List<X509Certificate>) {
        try {
            val certsBase64 = certs.map { AttestationUtils.toPemString(it) }.joinToString("\n")
            val url = URL("${VERIFIER_WEB_SERVICE_URL}/session/$sessionId")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-pem-file")

            OutputStreamWriter(connection.outputStream).use { it.write(certsBase64) }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                Log.i(TAG, "Successfully posted attestation to web app")
            } else {
                Log.e(TAG, "Failed to post attestation, response code: ${connection.responseCode}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error posting attestation to web app", e)
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(navigateToResult)
        super.onDestroyView()
    }

    companion object {
        private const val TAG = "VerifyAnotherDeviceStep4Fragment"
        // TODO(b/480983004) - Update the URL to the prod URL once it is available.
        private const val VERIFIER_WEB_SERVICE_URL =
            "https://abt-webapp-186767687372.us-west1.run.app"
    }
}
