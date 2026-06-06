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

import java.security.cert.X509Certificate
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(NetworkUtils::class)
class ShadowNetworkUtils {
    companion object {
        var postAttestationToWebAppBehavior: ((String, List<X509Certificate>) -> Unit) = { _, _ -> }
        var readFromNetworkBehavior: () -> String = { "{}" }

        fun reset() {
            postAttestationToWebAppBehavior = { _, _ -> }
            readFromNetworkBehavior = { "{}" }
        }
    }

    @Implementation
    fun readFromNetwork(url: String): String {
        return readFromNetworkBehavior()
    }

    @Implementation
    fun postAttestationToWebApp(sessionId: String, certs: List<X509Certificate>) {
        return postAttestationToWebAppBehavior(sessionId, certs)
    }
}
