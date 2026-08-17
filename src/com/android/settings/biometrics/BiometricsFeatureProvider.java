/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.biometrics;

import android.safetycenter.SafetySourceIssue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.biometrics.metrics.BiometricsLogger;

public interface BiometricsFeatureProvider {

    /** Returns a SafetySourceIssue for biometrics. */
    @Nullable
    SafetySourceIssue getSafetySourceIssue(@NonNull String sourceId);

    /**
     * Returns whether the safety warning snooze (suppression) period has expired.
     *
     * @return {@code true} if the warning was dismissed and the snooze period has expired;
     *         {@code false} otherwise.
     */
    default boolean isSnoozeExpired() {
        return false;
    }

    /**
     * Clears the snooze (dismissal) state, forcing the warning to resurface if the enrollment
     * conditions are met.
     */
    default void clearSnoozeState() {}

    /**
     * Clears the current snooze period state after a warning has resurfaced,
     * so that {@link #isSnoozeExpired()} returns {@code false} until the next dismissal,
     * while preserving the historical dismissal count.
     */
    default void clearCurrentSnoozeState() {}

    /** Notifies that the action of an issue is launched */
    void notifySafetyIssueActionLaunched();

    /** Return logger for biometrics */
    @Nullable
    BiometricsLogger getBiometricsLogger();
}
