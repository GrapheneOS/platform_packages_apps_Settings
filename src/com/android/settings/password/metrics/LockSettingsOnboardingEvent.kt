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
import com.android.settings.password.LockSettingsOnboardingProto

class LockSettingsOnboardingEvent(`in`: Parcel? = null) : Parcelable {
    var initialCredentialType: Int = `in`?.readInt() ?: 0
    var newCredentialType: Int = `in`?.readInt() ?: 0
    var fromSource: Int = `in`?.readInt() ?: 0
    var userId: Int = `in`?.readInt() ?: 0
    var duration: Long = `in`?.readLong() ?: 0
    var resultCode: Int = `in`?.readInt() ?: 0
    val screenInfos: MutableList<LockSettingsOnboardingScreenInfoEvent> =
        `in`?.createTypedArrayList(LockSettingsOnboardingScreenInfoEvent.CREATOR) ?: mutableListOf()

    /** Add screen info */
    fun addScreenInfo(screenInfo: LockSettingsOnboardingScreenInfoEvent) {
        screenInfos.add(screenInfo)
    }

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(initialCredentialType)
        dest.writeInt(newCredentialType)
        dest.writeInt(fromSource)
        dest.writeInt(userId)
        dest.writeLong(duration)
        dest.writeInt(resultCode)
        dest.writeTypedList(screenInfos)
    }

    fun toByteArray(): ByteArray {
        val parcel = Parcel.obtain()
        writeToParcel(parcel, 0)
        val bytes = parcel.marshall()
        parcel.recycle()
        return bytes
    }

    override fun toString(): String {
        return ("LockSettingsOnboardingEvent{" +
            "mInitialCredentialType=" +
            LockSettingsOnboardingProto.CredentialType.forNumber(initialCredentialType) +
            ", mNewCredentialType=" +
            LockSettingsOnboardingProto.CredentialType.forNumber(newCredentialType) +
            ", mSource=" +
            LockSettingsOnboardingProto.FromSource.forNumber(fromSource) +
            ", mUserId=" +
            userId +
            ", mTotalTime=" +
            duration +
            ", mResultCode=" +
            LockSettingsOnboardingProto.OnboardingResult.forNumber(resultCode) +
            ", mScreenInfos=" +
            screenInfosToString() +
            "}")
    }

    private fun screenInfosToString(): String {
        val sb = StringBuilder()
        sb.append("{")
        for (screenInfo in screenInfos) {
            sb.append(screenInfo.toString())
            sb.append(", ")
        }
        return sb.append("}").toString()
    }

    companion object CREATOR : Parcelable.Creator<LockSettingsOnboardingEvent> {
        override fun createFromParcel(`in`: Parcel): LockSettingsOnboardingEvent {
            return LockSettingsOnboardingEvent(`in`)
        }

        override fun newArray(size: Int): Array<LockSettingsOnboardingEvent?> {
            return arrayOfNulls(size)
        }

        @JvmStatic
        fun fromByteArray(bytes: ByteArray): LockSettingsOnboardingEvent {
            val parcel = Parcel.obtain()
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            val event = CREATOR.createFromParcel(parcel)
            parcel.recycle()
            return event
        }
    }
}
