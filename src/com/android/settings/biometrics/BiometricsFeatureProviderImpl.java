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

import android.content.Context;
import android.safetycenter.SafetySourceIssue;

import androidx.annotation.NonNull;
import com.android.settings.flags.Flags;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.android.settings.biometrics.metrics.BiometricsLogger;

/**
 * Implementation of BiometricsFeatureProvider for AOSP.
 */
public class BiometricsFeatureProviderImpl implements BiometricsFeatureProvider {

    private final BiometricsSafetySourceIssueController mController;

    public BiometricsFeatureProviderImpl(@NonNull Context context) {
        this(context, new BiometricsSafetySourceIssueController(context));
    }

    @VisibleForTesting
    public BiometricsFeatureProviderImpl(@NonNull Context context,
            @NonNull BiometricsSafetySourceIssueController controller) {
        mController = controller;
    }

    @Nullable
    @Override
    public SafetySourceIssue getSafetySourceIssue(@NonNull String sourceId) {
        if (!Flags.biometricsNudge()) {
            return null;
        }
        return mController.getSafetySourceIssue(sourceId);
    }

    @Override
    public boolean isSnoozeExpired() {
        if (!Flags.biometricsNudge()) {
            return false;
        }
        return mController.isSnoozeExpired();
    }

    @Override
    public void clearSnoozeState() {
        if (!Flags.biometricsNudge()) {
            return;
        }
        mController.clearSnoozeState();
    }

    @Override
    public void clearCurrentSnoozeState() {
        if (!Flags.biometricsNudge()) {
            return;
        }
        mController.clearCurrentSnoozeState();
    }

    @Override
    public void notifySafetyIssueActionLaunched() {
    }

    @Nullable
    @Override
    public BiometricsLogger getBiometricsLogger() {
        return null;
    }
}
