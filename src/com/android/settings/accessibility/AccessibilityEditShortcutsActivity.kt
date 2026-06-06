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

package com.android.settings.accessibility

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import com.android.internal.accessibility.util.AccessibilityUtils.isUserSetupCompleted
import com.android.settings.SettingsActivity
import com.android.settings.accessibility.setupwizard.AccessibilitySetupWizardActivity
import com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_FIRST_RUN
import com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_SETUP_FLOW

/**
 * A trampoline activity that intercepts accessibility shortcut settings requests.
 *
 * This activity serves as a redirection host. If the device setup is incomplete and the
 * corresponding feature flag is enabled, it redirects the user to the SUW edit screen.
 *
 * If setup is complete, it falls through to the standard [SettingsActivity] behavior to show the
 * regular edit shortcuts preference screen.
 */
class AccessibilityEditShortcutsActivity : SettingsActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Flags.enableSetuplibInA11ySetupPage() && !isUserSetupCompleted(this)) {
            // Create the redirect intent
            val suwIntent =
                Intent(intent).apply {
                    component =
                        ComponentName(
                            packageName,
                            AccessibilitySetupWizardActivity::class.java.name,
                        )
                    // Ensure the redirection intent explicitly carries the SUW flags
                    putExtra(EXTRA_IS_SETUP_FLOW, true)
                    putExtra(EXTRA_IS_FIRST_RUN, true)
                }

            // Simple existence check
            if (packageManager.resolveActivity(suwIntent, 0) != null) {
                startActivity(suwIntent)
                finish()
                return
            }
        }
    }
}
