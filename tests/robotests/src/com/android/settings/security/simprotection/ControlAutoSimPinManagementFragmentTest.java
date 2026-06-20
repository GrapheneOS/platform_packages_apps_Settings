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

package com.android.settings.security.simprotection;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.fragment.app.Fragment;

import com.android.settings.network.SubscriptionUtil;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settingslib.core.AbstractPreferenceController;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import com.android.settingslib.core.instrumentation.VisibilityLoggerMixin;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        com.android.settings.testutils.shadow.ShadowFragment.class,
})
public class ControlAutoSimPinManagementFragmentTest {

    private TestFragment mFragment;
    private Context mContext;
    private FakeFeatureFactory mFeatureFactory;

    @Mock
    private TelephonyManager mTelephonyManager;
    @Mock
    private SubscriptionManager mSubscriptionManager;
    @Mock
    private KeyguardManager mKeyguardManager;

    @Mock
    private ShowAutoManagedSimPinController mShowAutoManagedSimPinController;
    @Mock
    private ManualSimProtectionModePreferenceController
            mManualSimProtectionModePreferenceController;
    @Mock
    private AutomaticSimProtectionModePreferenceController
            mAutomaticSimProtectionModePreferenceController;
    @Mock
    private ChangeSimPinPreferenceController mChangeSimPinPreferenceController;
    @Mock
    private SimPinProtectionToggleController mSimPinProtectionToggleController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mFragment = spy(new TestFragment());
        mFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFeatureFactory.dashboardFeatureProvider
                .getTilesForCategory(any()))
                .thenReturn(null);

        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);
        when(mContext.getSystemService(KeyguardManager.class)).thenReturn(mKeyguardManager);
        when(mTelephonyManager.createForSubscriptionId(anyInt())).thenReturn(mTelephonyManager);
        when(mKeyguardManager.isDeviceSecure()).thenReturn(true);

        SubscriptionInfo.Builder builder = new SubscriptionInfo.Builder();
        builder.setDisplayName("Test");
        builder.setCarrierName("fake carrier name");
        builder.setId(1234);
        builder.setSimSlotIndex(0);
        builder.setEmbedded(false);
        SubscriptionInfo subscriptionInfo = builder.build();
        List<SubscriptionInfo> subscriptionInfoList = new ArrayList<>();
        subscriptionInfoList.add(subscriptionInfo);

        when(mSubscriptionManager.getAvailableSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getActiveSubscriptionInfo(anyInt()))
                .thenReturn(subscriptionInfo);
        when(mSubscriptionManager.getActiveSubscriptionInfoList())
                .thenReturn(subscriptionInfoList);
        when(mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(anyInt()))
                .thenReturn(subscriptionInfo);

        SubscriptionUtil.setActiveSubscriptionsForTesting(subscriptionInfoList);
        SubscriptionUtil.setAvailableSubscriptionsForTesting(subscriptionInfoList);

        ReflectionHelpers.setField(
                mFragment, "mVisibilityLoggerMixin", mock(VisibilityLoggerMixin.class));

        doReturn(mContext).when(mFragment).getContext();

        doReturn(mShowAutoManagedSimPinController).when(mFragment)
                .use(ShowAutoManagedSimPinController.class);
        doReturn(mManualSimProtectionModePreferenceController).when(mFragment)
                .use(ManualSimProtectionModePreferenceController.class);
        doReturn(mAutomaticSimProtectionModePreferenceController).when(mFragment)
                .use(AutomaticSimProtectionModePreferenceController.class);
        doReturn(mChangeSimPinPreferenceController).when(mFragment)
                .use(ChangeSimPinPreferenceController.class);
        doReturn(mSimPinProtectionToggleController).when(mFragment)
                .use(SimPinProtectionToggleController.class);

        mFragment.onAttach(mContext);
    }

    @After
    public void tearDown() {
        SubscriptionUtil.setActiveSubscriptionsForTesting(null);
        SubscriptionUtil.setAvailableSubscriptionsForTesting(null);
    }

    @Test
    public void onCreate_hasShowPinDialogExtraAndValidSubId_showsPinDialog() {
        int subId = 123;
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(Settings.EXTRA_SUB_ID, subId);
        mFragment.setArguments(args);

        mFragment.onCreate(null);

        verify(mShowAutoManagedSimPinController).showPinDialog(subId);
    }

    @Test
    public void onCreate_hasShowPinDialogExtraButInvalidSubId_doesNotShowPinDialog() {
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        mFragment.setArguments(args);

        mFragment.onCreate(null);

        verify(mShowAutoManagedSimPinController, never()).showPinDialog(anyInt());
    }

    @Test
    public void onCreate_noShowPinDialogExtra_doesNotShowPinDialog() {
        Bundle args = new Bundle();
        args.putInt(Settings.EXTRA_SUB_ID, 123);
        mFragment.setArguments(args);

        mFragment.onCreate(null);

        verify(mShowAutoManagedSimPinController, never()).showPinDialog(anyInt());
    }

    @Test
    public void onCreate_nullArguments_doesNotCrash() {
        mFragment.setArguments(null);

        mFragment.onCreate(null);

        verify(mShowAutoManagedSimPinController, never()).showPinDialog(anyInt());
    }

    @Test
    public void onCreate_savedInstanceStateNotNull_doesNotShowPinDialog() {
        int subId = 123;
        Bundle args = new Bundle();
        args.putBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, true);
        args.putInt(Settings.EXTRA_SUB_ID, subId);
        mFragment.setArguments(args);

        Bundle savedInstanceState = new Bundle();
        mFragment.onCreate(savedInstanceState);

        verify(mShowAutoManagedSimPinController, never()).showPinDialog(anyInt());
    }

    public static class TestFragment extends ControlAutoSimPinManagementFragment {
        @Override
        public <T extends AbstractPreferenceController> T use(Class<T> clazz) {
            return super.use(clazz);
        }
    }
}
