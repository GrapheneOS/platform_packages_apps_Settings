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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.network.telephony.ConvertToEsimPreferenceController;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settingslib.core.AbstractPreferenceController;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ProtectSimPrimaryScreenFragmentTest {

    private TestFragment mFragment;
    private Context mContext;

    @Mock private AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    @Mock private SubscriptionManager mSubscriptionManager;
    @Mock private TelephonyManager mTelephonyManager;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mFragment = spy(new TestFragment());
        doReturn(mContext).when(mFragment).getContext();
        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);
        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mTelephonyManager.createForSubscriptionId(any(Integer.class)))
                .thenReturn(mTelephonyManager);
        FakeFeatureFactory.setupForTest();
    }

    @Test
    public void onAttach_shouldSetSlotIndexOnControllers() {
        SimPinProtectionToggleController controller0 = mock(SimPinProtectionToggleController.class);
        when(controller0.getPreferenceKey()).thenReturn("toggle_0");
        SimPinProtectionToggleController controller1 = mock(SimPinProtectionToggleController.class);
        when(controller1.getPreferenceKey()).thenReturn("toggle_1");

        List<SimPinProtectionToggleController> toggleControllers = new ArrayList<>();
        toggleControllers.add(controller0);
        toggleControllers.add(controller1);

        ChangeSimPinPreferenceController changeController0 =
                mock(ChangeSimPinPreferenceController.class);
        when(changeController0.getPreferenceKey()).thenReturn("change_0");
        ChangeSimPinPreferenceController changeController1 =
                mock(ChangeSimPinPreferenceController.class);
        when(changeController1.getPreferenceKey()).thenReturn("change_1");

        List<ChangeSimPinPreferenceController> changeControllers = new ArrayList<>();
        changeControllers.add(changeController0);
        changeControllers.add(changeController1);

        List<ConvertToEsimPreferenceController> convertControllers = new ArrayList<>();
        ConvertToEsimPreferenceController convertController0 =
                mock(ConvertToEsimPreferenceController.class);
        when(convertController0.getPreferenceKey()).thenReturn("esim_conversion_0");
        ConvertToEsimPreferenceController convertController1 =
                mock(ConvertToEsimPreferenceController.class);
        when(convertController1.getPreferenceKey()).thenReturn("esim_conversion_1");
        convertControllers.add(convertController0);
        convertControllers.add(convertController1);

        doReturn(toggleControllers).when(mFragment).useAll(SimPinProtectionToggleController.class);
        doReturn(changeControllers).when(mFragment).useAll(ChangeSimPinPreferenceController.class);
        doReturn(convertControllers)
                .when(mFragment)
                .useAll(ConvertToEsimPreferenceController.class);

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(0)).thenReturn(10);
        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(1)).thenReturn(11);

        mFragment.onAttach(mContext, mAutoManagedSimPinHelper);

        verify(controller0).init(0, mFragment);
        verify(controller1).init(1, mFragment);
        verify(changeController0).init(0, mFragment);
        verify(changeController1).init(1, mFragment);
        verify(convertController0).init(10, mFragment);
        verify(convertController1).init(11, mFragment);
    }

    @Test
    public void getPreferenceScreenResId_shouldBeCorrect() {
        assertThat(mFragment.getPreferenceScreenResId())
                .isEqualTo(R.xml.automatic_sim_lock_protection_settings);
    }

    @Test
    public void onResume_shouldInitSlotHeadersWithCarrierName() {
        mFragment.onAttach(mContext, mAutoManagedSimPinHelper);

        PreferenceCategory category0 = new PreferenceCategory(mContext);
        PreferenceCategory category1 = new PreferenceCategory(mContext);

        doReturn(category0).when(mFragment).findPreference("category_sim_card_slot_0");
        doReturn(category1).when(mFragment).findPreference("category_sim_card_slot_1");

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(0)).thenReturn(0);
        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(1)).thenReturn(1);

        SubscriptionInfo subInfo0 = mock(SubscriptionInfo.class);
        when(subInfo0.getCarrierName()).thenReturn("Carrier 0");
        when(mSubscriptionManager.getActiveSubscriptionInfo(0)).thenReturn(subInfo0);

        SubscriptionInfo subInfo1 = mock(SubscriptionInfo.class);
        when(subInfo1.getCarrierName()).thenReturn("Carrier 1");
        when(mSubscriptionManager.getActiveSubscriptionInfo(1)).thenReturn(subInfo1);

        mFragment.onResume();

        assertThat(category0.getTitle().toString()).isEqualTo("Carrier 0");
        assertThat(category1.getTitle().toString()).isEqualTo("Carrier 1");
    }

    @Test
    public void onResume_noActiveSlots_shouldHideHeaders() {
        mFragment.onAttach(mContext, mAutoManagedSimPinHelper);

        PreferenceCategory category0 = new PreferenceCategory(mContext);

        doReturn(category0).when(mFragment).findPreference("category_sim_card_slot_0");

        when(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(0))
                .thenReturn(SubscriptionManager.INVALID_SUBSCRIPTION_ID);

        mFragment.onResume();

        assertThat(category0.isVisible()).isFalse();
    }

    public static class TestFragment extends ProtectSimPrimaryScreenFragment {
        @Override
        public <T extends AbstractPreferenceController> T use(Class<T> clazz) {
            return super.use(clazz);
        }

        @Override
        public <T extends AbstractPreferenceController> List<T> useAll(Class<T> clazz) {
            return super.useAll(clazz);
        }

        @Override
        public <T extends Preference> T findPreference(CharSequence key) {
            return super.findPreference(key);
        }
    }
}
