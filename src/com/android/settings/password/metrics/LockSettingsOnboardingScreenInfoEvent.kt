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

package com.android.settings.password.metrics

import android.os.Parcel
import android.os.Parcelable
import com.android.settings.biometrics.metrics.OnboardingScreenInfoEvent
import com.android.settings.password.LockSettingsOnboardingProto

class LockSettingsOnboardingScreenInfoEvent
@JvmOverloads
constructor(screen: Int = 0, duration: Long = 0, actions: IntArray? = null, `in`: Parcel? = null) :
    OnboardingScreenInfoEvent(
        `in`?.readInt() ?: screen,
        `in`?.readLong() ?: duration,
        `in`?.createIntArray() ?: actions,
    ) {

    override fun toString(): String {
        return ("OnboardingScreenInfoEvent{" +
            "screen=" +
            LockSettingsOnboardingProto.OnboardingScreen.forNumber(screen) +
            ", duration=" +
            duration +
            ", action=" +
            actionsToString() +
            "}")
    }

    private fun actionsToString(): String {
        val sb = StringBuilder()
        sb.append("{")
        val actions = getActions()
        if (actions != null) {
            for (action in actions) {
                sb.append(LockSettingsOnboardingProto.OnboardingAction.forNumber(action))
                sb.append(", ")
            }
        }
        return sb.append("}").toString()
    }

    companion object CREATOR : Parcelable.Creator<LockSettingsOnboardingScreenInfoEvent> {
        override fun createFromParcel(`in`: Parcel): LockSettingsOnboardingScreenInfoEvent {
            return LockSettingsOnboardingScreenInfoEvent(`in` = `in`)
        }

        override fun newArray(size: Int): Array<LockSettingsOnboardingScreenInfoEvent?> {
            return arrayOfNulls(size)
        }
    }
}
