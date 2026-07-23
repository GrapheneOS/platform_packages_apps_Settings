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

package com.android.settings.security.simprotection.model;

import static com.google.common.base.Preconditions.checkArgument;

import androidx.annotation.NonNull;

/**
 * Base class representing a specific UI action requested by the ViewModel. Designed as a closed
 * hierarchy to guarantee mutually exclusive, valid UI states.
 */
public abstract sealed class ActionRequest {

    /** Action to prompt the user for biometric authentication. */
    public static final class PromptBiometrics extends ActionRequest {}

    /** Action to show the standard SIM PIN entry dialog. */
    public static final class ShowEnterCurrentPinDialog extends ActionRequest {
        private final int mAttemptsRemaining;

        public ShowEnterCurrentPinDialog() {
            mAttemptsRemaining = 0;
        }

        public ShowEnterCurrentPinDialog(int attemptsRemaining) {
            checkArgument(
                    attemptsRemaining >= 1,
                    "0 attempts remaining is invalid for parameterized constructor");
            mAttemptsRemaining = attemptsRemaining;
        }

        public int getAttemptsRemaining() {
            return mAttemptsRemaining;
        }
    }

    /**
     * Action to show the PIN entry dialog with a warning that the previously entered PIN failed
     * format validation.
     */
    public static final class ShowInvalidPinFormatDialog extends ActionRequest {}

    /**
     * Action to show the PIN entry dialog with a warning that the entered PIN was incorrect,
     * including the number of hardware attempts remaining.
     */
    public static final class ShowIncorrectPinDialog extends ActionRequest {
        /** The number of unlock attempts remaining before the SIM is locked. */
        private final int mAttemptsRemaining;

        /**
         * @param attemptsRemaining The number of attempts remaining before SIM lock.
         */
        public ShowIncorrectPinDialog(int attemptsRemaining) {
            checkArgument(attemptsRemaining >= 1, "0 attempts remaining, can't show dialog");

            this.mAttemptsRemaining = attemptsRemaining;
        }

        /**
         * @return The number of unlock attempts remaining before the SIM is locked.
         */
        public int getAttemptsRemaining() {
            return mAttemptsRemaining;
        }
    }

    /** Action to display a newly generated SIM PIN to the user. */
    public static final class ShowGeneratedPin extends ActionRequest {
        /** The automatically generated PIN. */
        @NonNull private final String mGeneratedPin;

        /**
         * @param generatedPin The PIN string to display.
         */
        public ShowGeneratedPin(@NonNull String generatedPin) {
            this.mGeneratedPin = generatedPin;
        }

        /**
         * @return The automatically generated PIN.
         */
        @NonNull
        public String getGeneratedPin() {
            return mGeneratedPin;
        }
    }

    /** Action to indicate failure in fetching the platform-managed PIN. */
    public static final class ShowFetchPinErrorDialog extends ActionRequest {}

    /** Action to prompt the user to enter a new SIM PIN. */
    public static final class ShowNewPinDialog extends ActionRequest {}

    /** Action to prompt the user to enter a new SIM PIN with a hint (invalid format). */
    public static final class ShowNewPinWithHintDialog extends ActionRequest {}

    /** Action to prompt the user to confirm the new SIM PIN. */
    public static final class ShowConfirmNewPinDialog extends ActionRequest {}

    /** Action to prompt the user to confirm the new SIM PIN after a mismatch. */
    public static final class ShowConfirmNewPinAfterMismatchDialog extends ActionRequest {}

    /** Action to prompt the user to confirm the new SIM PIN with a hint (invalid format). */
    public static final class ShowConfirmNewPinWithHintDialog extends ActionRequest {}
}
