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

package com.android.settings.network.telephony

import android.content.Context
import android.content.SharedPreferences
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.SidecarFragment
import com.android.settings.network.EnableMultiSimSidecar
import com.android.settings.network.SimOnboardingActivity
import com.android.settings.network.SimOnboardingActivity.Companion.CallbackType
import com.android.settings.network.SimOnboardingActivity.Companion.ErrorType
import com.android.settings.network.SimOnboardingViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class SimOnboardingActivityTest {
    private var subInfoListener: SubscriptionManager.OnSubscriptionsChangedListener? = null

    private val mockSubscriptionManager =
        mock<SubscriptionManager> {
            on { addOnSubscriptionsChangedListener(any(), any()) } doAnswer
                {
                    subInfoListener =
                        it.arguments[1] as SubscriptionManager.OnSubscriptionsChangedListener
                    subInfoListener?.onSubscriptionsChanged()
                }
        }

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            on { getSystemService(SubscriptionManager::class.java) } doReturn
                mockSubscriptionManager
            on { getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) } doReturn
                mockSubscriptionManager
        }

    private val mockViewModel = mock<SimOnboardingViewModel>()
    private lateinit var activity: MockSimOnboardingActivity

    @Before
    fun setUp() {
        SimOnboardingActivity.onboardingService.clear()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity = MockSimOnboardingActivity()
            activity.context = context
            activity.scope = CoroutineScope(Dispatchers.Main.immediate)
            activity.customViewModel = mockViewModel
            activity.showProgressDialog = mutableStateOf(false)
            activity.showStartingDialog = mutableStateOf(false)
            activity.showDsdsProgressDialog = mutableStateOf(false)
            activity.showError = mutableStateOf(ErrorType.ERROR_NONE)
        }
    }

    @After
    fun tearDown() {
        SimOnboardingActivity.onboardingService.clear()
    }

    @Test
    fun setProgressState_writesToSharedPreferences() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.setProgressState(SubscriptionActionDialogActivity.PROGRESS_IS_SHOWING)

            val prefs =
                context.getSharedPreferences(
                    SubscriptionActionDialogActivity.SIM_ACTION_DIALOG_PREFS,
                    Context.MODE_PRIVATE,
                )
            assertThat(
                    prefs.getInt(
                        SubscriptionActionDialogActivity.KEY_PROGRESS_STATE,
                        SubscriptionActionDialogActivity.PROGRESS_IS_NOT_SHOWING,
                    )
                )
                .isEqualTo(SubscriptionActionDialogActivity.PROGRESS_IS_SHOWING)
        }
    }

    @Test
    fun setProgressDialog_enableTrue_updatesStateAndPrefs() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.showProgressDialog = mutableStateOf(false)
            activity.setProgressDialog(true)

            assertThat(activity.showProgressDialog.value).isTrue()
            val prefs =
                context.getSharedPreferences(
                    SubscriptionActionDialogActivity.SIM_ACTION_DIALOG_PREFS,
                    Context.MODE_PRIVATE,
                )
            assertThat(
                    prefs.getInt(
                        SubscriptionActionDialogActivity.KEY_PROGRESS_STATE,
                        SubscriptionActionDialogActivity.PROGRESS_IS_NOT_SHOWING,
                    )
                )
                .isEqualTo(SubscriptionActionDialogActivity.PROGRESS_IS_SHOWING)
        }
    }

    @Test
    fun setProgressDialog_enableFalse_updatesStateAndPrefs() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.showProgressDialog = mutableStateOf(true)
            activity.setProgressDialog(false)

            assertThat(activity.showProgressDialog.value).isFalse()
            val prefs =
                context.getSharedPreferences(
                    SubscriptionActionDialogActivity.SIM_ACTION_DIALOG_PREFS,
                    Context.MODE_PRIVATE,
                )
            assertThat(
                    prefs.getInt(
                        SubscriptionActionDialogActivity.KEY_PROGRESS_STATE,
                        SubscriptionActionDialogActivity.PROGRESS_IS_SHOWING,
                    )
                )
                .isEqualTo(SubscriptionActionDialogActivity.PROGRESS_IS_NOT_SHOWING)
        }
    }

    @Test
    fun callbackListener_error_dismissesProgressDialog() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.showProgressDialog = mutableStateOf(true)
            activity.callbackListener(CallbackType.CALLBACK_ERROR)

            assertThat(activity.showProgressDialog.value).isFalse()
        }
    }

    @Test
    fun callbackListener_whenFinishing_abortsCommand() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.isFinished = true
            activity.showProgressDialog = mutableStateOf(true)
            activity.callbackListener(CallbackType.CALLBACK_ERROR)

            assertThat(activity.showProgressDialog.value).isTrue()
        }
    }

    @Test
    fun initServiceData_initializesOnboardingServiceTargetSubId() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity.initServiceData(context, TEST_SUB_ID) {}

            assertThat(SimOnboardingActivity.onboardingService.targetSubId).isEqualTo(TEST_SUB_ID)
        }
    }

    @Test
    fun startSimSwitching_targetSubInfoNull_finishesActivity() = runBlocking {
        SimOnboardingActivity.onboardingService.targetSubId =
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        SimOnboardingActivity.onboardingService.targetSubInfo = null

        activity.startSimSwitching()

        assertThat(activity.isFinished).isTrue()
    }

    @Test
    fun startSimSwitching_targetSimAlreadyActive_savesResultAndCallsCallback() = runBlocking {
        val targetSubInfo =
            SubscriptionInfo.Builder()
                .setId(TEST_SUB_ID)
                .setSimSlotIndex(0)
                .setDisplayName("SIM 1")
                .build()
        SimOnboardingActivity.onboardingService.targetSubId = TEST_SUB_ID
        SimOnboardingActivity.onboardingService.targetSubInfo = targetSubInfo

        var receivedCallback: CallbackType? = null
        activity.callbackListener = { receivedCallback = it }

        activity.startSimSwitching()

        verify(mockViewModel).saveSimOnboardingResult(SimOnboardingActivity.onboardingService)
        assertThat(receivedCallback).isEqualTo(CallbackType.CALLBACK_SETUP_NAME)
    }

    @Test
    fun startSimSwitching_targetSimNotActive_callsStartSimSwitchingOnViewModel() = runBlocking {
        val targetSubInfo =
            SubscriptionInfo.Builder()
                .setId(TEST_SUB_ID)
                .setSimSlotIndex(SubscriptionManager.INVALID_SIM_SLOT_INDEX)
                .setDisplayName("SIM 1")
                .build()
        SimOnboardingActivity.onboardingService.targetSubId = TEST_SUB_ID
        SimOnboardingActivity.onboardingService.targetSubInfo = targetSubInfo

        activity.startSimSwitching()

        verify(mockViewModel).startSimSwitching(targetSubInfo, null)
    }

    @Test
    fun checkSimIsReadyAndGoNext_withSelectedSubInfoList_callsSaveResultAndSetupName() =
        runBlocking {
            val subInfo1 =
                SubscriptionInfo.Builder()
                    .setId(TEST_SUB_ID)
                    .setSimSlotIndex(0)
                    .setDisplayName("SIM 1")
                    .build()
            val subInfo2 =
                SubscriptionInfo.Builder()
                    .setId(TEST_SUB_ID_2)
                    .setSimSlotIndex(1)
                    .setDisplayName("SIM 2")
                    .build()

            mockSubscriptionManager.stub {
                on { isSubscriptionEnabled(TEST_SUB_ID) } doReturn true
                on { isSubscriptionEnabled(TEST_SUB_ID_2) } doReturn true
            }

            SimOnboardingActivity.onboardingService.targetSubId = TEST_SUB_ID
            SimOnboardingActivity.onboardingService.addItemForSelectedSim(subInfo1)
            SimOnboardingActivity.onboardingService.addItemForSelectedSim(subInfo2)

            var receivedCallback: CallbackType? = null
            activity.callbackListener = { receivedCallback = it }

            activity.checkSimIsReadyAndGoNext()

            verify(mockViewModel).saveSimOnboardingResult(SimOnboardingActivity.onboardingService)
            assertThat(receivedCallback).isEqualTo(CallbackType.CALLBACK_SETUP_NAME)
        }

    @Test
    fun checkSimIsReadyAndGoNext_emptySelectedSubInfoList_usesTargetSubId() = runBlocking {
        mockSubscriptionManager.stub { on { isSubscriptionEnabled(TEST_SUB_ID) } doReturn true }

        SimOnboardingActivity.onboardingService.targetSubId = TEST_SUB_ID

        var receivedCallback: CallbackType? = null
        activity.callbackListener = { receivedCallback = it }

        activity.checkSimIsReadyAndGoNext()

        verify(mockViewModel).saveSimOnboardingResult(SimOnboardingActivity.onboardingService)
        assertThat(receivedCallback).isEqualTo(CallbackType.CALLBACK_SETUP_NAME)
    }

    @Test
    fun handleEnableMultiSimSidecarStateChange_error_updatesErrorStateAndCallback() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val mockSidecar =
                mock<EnableMultiSimSidecar> { on { state } doReturn SidecarFragment.State.ERROR }
            activity.enableMultiSimSidecar = mockSidecar
            activity.showDsdsProgressDialog.value = true

            var receivedCallback: CallbackType? = null
            activity.callbackListener = { receivedCallback = it }

            activity.handleEnableMultiSimSidecarStateChange()

            verify(mockSidecar).reset()
            assertThat(activity.showDsdsProgressDialog.value).isFalse()
            assertThat(activity.showError.value).isEqualTo(ErrorType.ERROR_ENABLE_DSDS)
            assertThat(receivedCallback).isEqualTo(CallbackType.CALLBACK_ERROR)
        }
    }

    inner class MockSimOnboardingActivity : SimOnboardingActivity() {
        var isFinished = false

        override fun getApplicationContext(): Context = context

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
            context.getSharedPreferences(name, mode)

        override fun isFinishing(): Boolean = isFinished

        override fun finish() {
            isFinished = true
            super.finish()
        }
    }

    private companion object {
        const val TEST_SUB_ID = 123
        const val TEST_SUB_ID_2 = 456
    }
}
