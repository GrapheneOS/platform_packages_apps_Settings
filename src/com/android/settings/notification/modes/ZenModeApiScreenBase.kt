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

package com.android.settings.notification.modes

import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.os.Bundle
import android.provider.Settings
import android.service.notification.ZenPolicy
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.ApiPreconditions
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.notification.modes.ZenMode
import com.android.settingslib.notification.modes.ZenModesBackend

/**
 * Common functions to all ZenMode-related [PreferencesApiScreen]. Like [ZenModeFragmentBase] it
 * handles getting the "current" mode from parameters, and common validations.
 *
 * All the PreferenceScreen subclasses that implement this interface and use its methods should also
 * receive the mode name as [PARAM_MODE_NAME].
 */
interface ZenModeApiScreenBase {

    fun ApiOperationContext.zenBackend(): ZenModesBackend = ZenModesBackend.getInstance(context)

    /**
     * Gets the "current" [ZenMode] based on the screen parameters (a mode with a name matching the
     * value of [PARAM_MODE_NAME]). Might be `null`.
     */
    fun ApiOperationContext.getMode(): ZenMode? {
        val modeName = parameters.getRequired(PARAM_MODE_NAME)
        return zenBackend().getModes().find { it.name == modeName }
    }

    /**
     * Gets the "current" [ZenMode] based on the screen parameters (a mode with a name matching the
     * value of [PARAM_MODE_NAME]). Throws [IllegalStateException] if there is no such mode.
     */
    fun ApiOperationContext.requireMode(): ZenMode {
        return checkNotNull(getMode()) {
            "No mode exists with the specified name (${parameters.getRequired(PARAM_MODE_NAME)})"
        }
    }

    /**
     * Maps the [parameters] of a Zen Mode preferences screen to the corresponding Fragment [Bundle]
     * extras. To do this, we get the "current" [ZenMode] (a mode with a name matching the value of
     * [PARAM_MODE_NAME]) and get its id. Throws [IllegalStateException] if there is no such mode.
     */
    fun ApiOperationContext.modeToExtras(extras: Bundle) {
        val mode = requireMode()
        extras.putString(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID, mode.id)
    }

    enum class Validation {
        IS_ENABLED,
        HAS_INTERRUPTION_FILTER,
        CAN_EDIT_POLICY,
    }

    /** Applies common validations for Zen Mode [ApiPreconditions] (must exist, be enabled, etc). */
    fun ApiOperationContext.validateMode(validations: Set<Validation>): ApiPreconditions {
        val mode = getMode()
        if (mode == null) {
            return Custom("Mode not found", stability = PreconditionStability.UNSTABLE)
        }
        if (Validation.IS_ENABLED in validations && !mode.isEnabled) {
            return Custom(
                "Mode '${mode.name}' is disabled",
                stability = PreconditionStability.UNSTABLE,
            )
        }
        if (
            Validation.HAS_INTERRUPTION_FILTER in validations &&
                mode.interruptionFilter == INTERRUPTION_FILTER_ALL
        ) {
            return Custom(
                "Mode '${mode.name}' is set to block no interruptions",
                stability = PreconditionStability.UNSTABLE,
            )
        }
        if (Validation.CAN_EDIT_POLICY in validations && !mode.canEditPolicy()) {
            return Custom(
                "The policy of mode '${mode.name}' cannot be edited at this time",
                stability = PreconditionStability.UNSTABLE,
            )
        }
        return Allowed
    }

    /** Updates and saves the screen's [ZenMode] applying the changes from [update] */
    fun ApiOperationContext.updateMode(update: ZenMode.() -> Unit) {
        val mode = requireMode()
        update(mode)
        zenBackend().updateMode(mode)
    }

    /** Updates and saves the screen [ZenMode]'s [ZenPolicy] applying the changes from [update] */
    fun ApiOperationContext.updatePolicy(update: ZenPolicy.Builder.() -> ZenPolicy.Builder) {
        updateMode { policy = ZenPolicy.Builder(policy).update().build() }
    }

    companion object {
        const val PARAM_MODE_NAME = "MODE_NAME"
    }
}
