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

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import android.os.SystemClock
import android.util.Log
import com.android.settings.biometrics.BiometricEnrollBase.RESULT_TIMEOUT
import com.android.settings.overlay.FeatureFactory
import com.android.settings.password.ChooseLockPattern.RESULT_FINISHED
import com.android.settings.password.LockSettingsOnboardingProto
import com.android.settings.password.SetupSkipDialog.RESULT_SKIP
import com.google.android.setupcompat.util.WizardManagerHelper

/** Helper class to manage Lock Settings onboarding metrics. */
class LockSettingsOnboardingHelper
@JvmOverloads
constructor(
    var onboardingEvent: LockSettingsOnboardingEvent,
    val actions: MutableList<Int> = mutableListOf(),
    var screenId: Int = -1,
    var flowStartTime: Long = 0,
    var screenStartTime: Long = 0,
    var isTrampolineScreen: Boolean = false,
    var isMetricsUploader: Boolean = false,
) : Parcelable {

    constructor(
        `in`: Parcel
    ) : this(
        onboardingEvent =
            `in`.readParcelable(
                LockSettingsOnboardingEvent::class.java.classLoader,
                LockSettingsOnboardingEvent::class.java,
            )!!,
        actions = `in`.createIntArray()?.toMutableList() ?: mutableListOf(),
        screenId = `in`.readInt(),
        flowStartTime = `in`.readLong(),
        screenStartTime = `in`.readLong(),
        isTrampolineScreen = `in`.readByte() != 0.toByte(),
        isMetricsUploader = `in`.readByte() != 0.toByte(),
    )

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelable(onboardingEvent, flags)
        dest.writeIntArray(actions.toIntArray())
        dest.writeInt(screenId)
        dest.writeLong(flowStartTime)
        dest.writeLong(screenStartTime)
        dest.writeByte(if (isTrampolineScreen) 1 else 0)
        dest.writeByte(if (isMetricsUploader) 1 else 0)
    }

    override fun describeContents(): Int = 0

    val logger: LockSettingsLogger?
        get() = FeatureFactory.featureFactory.lockSettingsFeatureProvider.getLockSettingsLogger()

    /** Adds a user action to the current screen's metrics. */
    fun addAction(action: Int) {
        if (!isTrampolineScreen) {
            actions.add(action)
        }
    }

    /** Adds the current screen information to the onboarding event using the internal state. */
    fun addScreenInfoToEvent() {
        if (!isTrampolineScreen && screenId != -1 && screenStartTime != 0L) {
            onboardingEvent.addScreenInfo(
                LockSettingsOnboardingScreenInfoEvent(
                    screen = screenId,
                    duration = SystemClock.elapsedRealtime() - screenStartTime,
                    actions = actions.toIntArray(),
                )
            )
            actions.clear()
        }
    }

    /** Uploads the onboarding metrics. */
    fun uploadMetrics(resultCode: Int, newCredentialType: Int, addScreenInfo: Boolean) {
        if (addScreenInfo) {
            addScreenInfoToEvent()
        }
        if (isMetricsUploader && flowStartTime != 0L) {
            val logger = logger ?: return
            onboardingEvent.newCredentialType = newCredentialType
            onboardingEvent.resultCode = mapToOnboardingResult(resultCode)
            onboardingEvent.duration = SystemClock.elapsedRealtime() - flowStartTime
            logger.logSettingsLskfOnboarding(onboardingEvent)
            if (LOGGABLE) {
                Log.d(TAG, "uploadMetrics onboardingEvent=$onboardingEvent")
            }
        }
    }

    /** Prepares an intent with the onboarding event. */
    @JvmOverloads
    fun intentWithOnBoardingEvent(intent: Intent? = null): Intent {
        addScreenInfoToEvent()
        val resultIntent = intent ?: Intent()
        resultIntent.putExtra(EXTRA_KEY_ONBOARDING_EVENT, onboardingEvent.toByteArray())
        return resultIntent
    }

    private fun mapToOnboardingResult(resultCode: Int): Int {
        return when (resultCode) {
            Activity.RESULT_OK,
            RESULT_FINISHED -> LockSettingsOnboardingProto.OnboardingResult.RESULT_COMPLETED_VALUE
            Activity.RESULT_CANCELED ->
                LockSettingsOnboardingProto.OnboardingResult.RESULT_CANCEL_VALUE
            RESULT_SKIP -> LockSettingsOnboardingProto.OnboardingResult.RESULT_SKIP_VALUE
            RESULT_TIMEOUT -> LockSettingsOnboardingProto.OnboardingResult.RESULT_TIMEOUT_VALUE
            else -> LockSettingsOnboardingProto.OnboardingResult.RESULT_UNKNOWN_VALUE
        }
    }

    companion object {
        private const val TAG = "LockSettingsOnboardingHelper"
        private const val EXTRA_HELPER = "lock_settings_onboarding_helper"
        private val LOGGABLE = Build.isDebuggable()

        /** Intent extra for passing the onboarding event for metrics logging. */
        const val EXTRA_KEY_ONBOARDING_EVENT = "lock_settings_onboarding_event"

        /** Indicates that the lskf onboarding flow is triggered from safety issue. */
        const val EXTRA_KEY_FROM_SAFETY_ISSUE = "triggered_from_safety_source"

        @JvmStatic
        fun fromIntent(intent: Intent): LockSettingsOnboardingHelper? {
            val bytes = intent.getByteArrayExtra(EXTRA_KEY_ONBOARDING_EVENT)
            if (bytes != null) {
                return LockSettingsOnboardingHelper(
                    onboardingEvent = LockSettingsOnboardingEvent.fromByteArray(bytes)
                )
            }
            val event =
                intent.getParcelableExtra(
                    EXTRA_KEY_ONBOARDING_EVENT,
                    LockSettingsOnboardingEvent::class.java,
                ) ?: return null
            return LockSettingsOnboardingHelper(onboardingEvent = event)
        }

        @JvmStatic
        fun fromBundle(bundle: Bundle?): LockSettingsOnboardingHelper? {
            return bundle?.getParcelable(EXTRA_HELPER, LockSettingsOnboardingHelper::class.java)
        }

        @JvmStatic
        fun hasLogger(): Boolean {
            return FeatureFactory.featureFactory.lockSettingsFeatureProvider
                .getLockSettingsLogger() != null
        }

        @JvmStatic
        fun create(
            intent: Intent,
            userId: Int,
            initialCredentialType: Int,
        ): LockSettingsOnboardingHelper? {
            if (!hasLogger()) {
                return null
            }
            val event =
                LockSettingsOnboardingEvent().apply {
                    this.userId = userId
                    this.initialCredentialType = initialCredentialType
                    val isSuw = WizardManagerHelper.isAnySetupWizard(intent)
                    val isSafetyIssue = intent.getBooleanExtra(EXTRA_KEY_FROM_SAFETY_ISSUE, false)
                    fromSource =
                        when {
                            isSuw -> LockSettingsOnboardingProto.FromSource.FROM_SUW_VALUE
                            isSafetyIssue ->
                                LockSettingsOnboardingProto.FromSource.FROM_SAFETY_ISSUE_VALUE
                            else -> LockSettingsOnboardingProto.FromSource.FROM_SETTINGS_VALUE
                        }
                }
            return LockSettingsOnboardingHelper(onboardingEvent = event, isMetricsUploader = true)
        }

        @JvmField
        val CREATOR =
            object : Parcelable.Creator<LockSettingsOnboardingHelper> {
                override fun createFromParcel(`in`: Parcel) = LockSettingsOnboardingHelper(`in`)

                override fun newArray(size: Int) = arrayOfNulls<LockSettingsOnboardingHelper>(size)
            }
    }

    /** Saves the helper state to a bundle. */
    fun saveInstanceState(outState: Bundle) {
        outState.putParcelable(EXTRA_HELPER, this)
    }

    override fun toString(): String {
        return "LockSettingsOnboardingHelper(" +
            "onboardingEvent=$onboardingEvent, " +
            "actions=$actions, " +
            "screenId=$screenId, " +
            "flowStartTime=$flowStartTime, " +
            "screenStartTime=$screenStartTime, " +
            "isTrampolineScreen=$isTrampolineScreen, " +
            "isMetricsUploader=$isMetricsUploader)"
    }
}
