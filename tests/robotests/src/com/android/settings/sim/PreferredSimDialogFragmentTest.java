/*
 * Copyright (C) 2019 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.settings.sim;

import static com.android.settings.sim.SimDialogActivity.PREFERRED_PICK;
import static com.android.settings.sim.SimDialogActivity.PREFERRED_SIM;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.UserManager;
import android.telephony.SubscriptionInfo;
import android.telephony.TelephonyManager;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.network.SubscriptionUtil;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowAlertDialogCompat.class)
public class PreferredSimDialogFragmentTest {
    private static final int SIM1_ID = 111;
    private static final int SIM2_ID = 222;
    private static final String SIM1_NAME = "sim111";
    private static final String SIM2_NAME = "sim222";

    private TestSimDialogActivity mActivity;
    @Mock private TelephonyManager mTelephonyManager;
    @Mock private UserManager mUserManager;
    @Mock private DialogInterface mDialogInterface;

    private SubscriptionInfo mSim1;
    private SubscriptionInfo mSim2;
    private PreferredSimDialogFragment mFragment;

    public static class TestSimDialogActivity extends SimDialogActivity {
        SubscriptionInfo mPreferredSub;
        boolean mIsValidPreferredPick = true;
        int mSelectedDialogType = -1;
        int mSelectedSubId = -1;

        @Override
        public boolean isUiRestricted() {
            return false;
        }

        @Override
        public SubscriptionInfo getPreferredSubscriptionWithExtraPreferredSim() {
            return mPreferredSub;
        }

        @Override
        public boolean isValidSubscriptionInfoForPreferredPick(SubscriptionInfo info) {
            if (info == null) {
                return false;
            }
            return mIsValidPreferredPick;
        }

        @Override
        public void onSubscriptionSelected(int dialogType, int subId) {
            mSelectedDialogType = dialogType;
            mSelectedSubId = subId;
        }
    }

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mSim1 = new SubscriptionInfo.Builder()
                .setId(SIM1_ID)
                .setSimSlotIndex(0)
                .setDisplayName(SIM1_NAME)
                .build();
        mSim2 = new SubscriptionInfo.Builder()
                .setId(SIM2_ID)
                .setSimSlotIndex(1)
                .setDisplayName(SIM2_NAME)
                .build();

        SubscriptionUtil.setAvailableSubscriptionsForTesting(Arrays.asList(mSim1, mSim2));
        SubscriptionUtil.setActiveSubscriptionsForTesting(Arrays.asList(mSim1, mSim2));

        final Application application = ApplicationProvider.getApplicationContext();
        shadowOf(application).setSystemService(Context.TELEPHONY_SERVICE, mTelephonyManager);
        shadowOf(application).setSystemService(Context.USER_SERVICE, mUserManager);
        when(mTelephonyManager.createForSubscriptionId(anyInt())).thenReturn(mTelephonyManager);
        when(mTelephonyManager.isDataCapable()).thenReturn(true);
        when(mTelephonyManager.isVoiceCapable()).thenReturn(true);

        final Intent intent = new Intent()
                .putExtra(SimDialogActivity.DIALOG_TYPE_KEY, PREFERRED_PICK)
                .putExtra(PREFERRED_SIM, 0);
        final ActivityController<TestSimDialogActivity> controller =
                Robolectric.buildActivity(TestSimDialogActivity.class, intent);
        mActivity = controller.get();
        mActivity.mPreferredSub = mSim1;
        mActivity.mIsValidPreferredPick = true;
        controller.setup();

        mFragment = spy((PreferredSimDialogFragment) mActivity.getSupportFragmentManager()
                .findFragmentByTag(Integer.toString(PREFERRED_PICK)));
    }

    @After
    public void tearDown() {
        SubscriptionUtil.setAvailableSubscriptionsForTesting(null);
        SubscriptionUtil.setActiveSubscriptionsForTesting(null);
    }

    @Test
    public void onCreateDialog_nullSubscription_dismissesAndFinishesActivity() {
        mActivity.mPreferredSub = null;
        mActivity.mIsValidPreferredPick = false;

        mFragment.onCreateDialog(null);

        verify(mFragment).dismiss();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreateDialog_invalidSubscription_dismissesAndFinishesActivity() {
        mActivity.mPreferredSub = mSim1;
        mActivity.mIsValidPreferredPick = false;

        mFragment.onCreateDialog(null);

        verify(mFragment).dismiss();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreateDialog_mobileDataAlreadyOn_dismissesAndFinishesActivity() {
        mActivity.mPreferredSub = mSim1;
        mActivity.mIsValidPreferredPick = true;
        when(mTelephonyManager.isDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER))
                .thenReturn(true);

        mFragment.onCreateDialog(null);

        verify(mFragment).dismiss();
        assertThat(mActivity.isFinishing()).isTrue();
    }

    @Test
    public void onCreateDialog_validSubscription_setsTitleAndMessage() {
        mActivity.mPreferredSub = mSim1;
        mActivity.mIsValidPreferredPick = true;
        when(mTelephonyManager.isDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER))
                .thenReturn(false);

        final AlertDialog dialog = (AlertDialog) mFragment.onCreateDialog(null);

        assertThat(dialog).isNotNull();
        final ShadowAlertDialogCompat shadowDialog = ShadowAlertDialogCompat.shadowOf(dialog);
        assertThat(shadowDialog.getMessage().toString()).contains(SIM1_NAME);
        verify(mFragment, never()).dismiss();
        assertThat(mActivity.isFinishing()).isFalse();
    }

    @Test
    public void onClick_positiveButton_callsOnSubscriptionSelected() {
        mActivity.mPreferredSub = mSim1;

        mFragment.onClick(mDialogInterface, DialogInterface.BUTTON_POSITIVE);

        assertThat(mActivity.mSelectedDialogType).isEqualTo(PREFERRED_PICK);
        assertThat(mActivity.mSelectedSubId).isEqualTo(SIM1_ID);
    }

    @Test
    public void onClick_negativeButton_doesNotCallOnSubscriptionSelected() {
        mActivity.mPreferredSub = mSim1;

        mFragment.onClick(mDialogInterface, DialogInterface.BUTTON_NEGATIVE);

        assertThat(mActivity.mSelectedDialogType).isEqualTo(-1);
        assertThat(mActivity.mSelectedSubId).isEqualTo(-1);
    }

    @Test
    public void getMetricsCategory_returnsExpectedCategory() {
        assertThat(mFragment.getMetricsCategory())
                .isEqualTo(SettingsEnums.DIALOG_PREFERRED_SIM_PICKER);
    }
}
