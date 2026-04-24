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

package com.android.settings.network.telephony;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.euicc.EuiccManager;

import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.internal.telephony.flags.Flags;
import com.android.settings.network.MobileNetworkRepository;
import com.android.settingslib.mobile.dataservice.SubscriptionInfoEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ConvertToEsimPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final int SUB_ID = 1;
    private static final int CARRIER_ID = 1001;
    private static final String PREF_KEY = "esim_conversion_toggle";
    private static final String EUICC_PACKAGE_NAME = "com.android.euicc";

    private Context mContext;
    private ConvertToEsimPreferenceController mController;
    private Preference mPreference;

    @Mock
    private SubscriptionManager mSubscriptionManager;
    @Mock
    private EuiccManager mEuiccManager;
    @Mock
    private PackageManager mPackageManager;
    @Mock
    private SubscriptionInfo mSubscriptionInfo;
    @Mock
    private MobileNetworkRepository mMobileNetworkRepository;
    @Mock
    private LifecycleOwner mLifecycleOwner;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        mContext = spy(activity);

        when(mContext.getSystemService(SubscriptionManager.class)).thenReturn(mSubscriptionManager);
        when(mContext.getSystemService(Context.EUICC_SERVICE)).thenReturn(mEuiccManager);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);

        when(mSubscriptionManager.getActiveSubscriptionInfo(SUB_ID)).thenReturn(mSubscriptionInfo);
        when(mSubscriptionInfo.getCarrierId()).thenReturn(CARRIER_ID);
        when(mSubscriptionInfo.isEmbedded()).thenReturn(false);

        when(mEuiccManager.isPsimConversionSupported(CARRIER_ID)).thenReturn(true);

        setupValidEuiccComponent();

        MobileNetworkRepository.setTestInstance(mMobileNetworkRepository);

        mController = new ConvertToEsimPreferenceController(mContext, PREF_KEY);
        mController.init(SUB_ID, mLifecycleOwner);
        mPreference = new Preference(mContext);
        mPreference.setKey(PREF_KEY);
    }

    @After
    public void tearDown() {
        MobileNetworkRepository.setTestInstance(null);
    }

    @Test
    public void onStart_registersToMobileNetworkRepository() {
        mController.onStart();

        verify(mMobileNetworkRepository).addRegister(mLifecycleOwner, mController, SUB_ID);
        verify(mMobileNetworkRepository).updateEntity();
    }

    @Test
    public void onStop_unregistersFromMobileNetworkRepository() {
        mController.onStop();

        verify(mMobileNetworkRepository).removeRegister(mController);
    }

    @Test
    @DisableFlags(Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION)
    @EnableFlags(android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI)
    public void getAvailabilityStatus_flagDisabled_returnsConditionallyUnavailable() {
        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void getAvailabilityStatus_subInfoNull_returnsConditionallyUnavailable() {
        when(mSubscriptionManager.getActiveSubscriptionInfo(SUB_ID)).thenReturn(null);

        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void getAvailabilityStatus_psimConversionNotSupported_returnsConditionallyUnavailable() {
        when(mEuiccManager.isPsimConversionSupported(CARRIER_ID)).thenReturn(false);

        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void getAvailabilityStatus_noValidEuiccComponent_returnsConditionallyUnavailable() {
        when(mPackageManager.queryIntentActivities(any(Intent.class), anyInt()))
                .thenReturn(Collections.emptyList());

        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void getAvailabilityStatus_isEmbedded_returnsConditionallyUnavailable() {
        when(mSubscriptionInfo.isEmbedded()).thenReturn(true);

        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void getAvailabilityStatus_allConditionsMet_returnsAvailable() {
        int status = mController.getAvailabilityStatus(SUB_ID);

        assertThat(status).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void onActiveSubInfoChanged_matchingSubId_triggersUpdate() {
        ConvertToEsimPreferenceController spyController = spy(mController);

        SubscriptionInfoEntity mockEntity = mock(SubscriptionInfoEntity.class);
        when(mockEntity.getSubId()).thenReturn(SUB_ID);
        List<SubscriptionInfoEntity> list = new ArrayList<>();
        list.add(mockEntity);

        spyController.onActiveSubInfoChanged(list);

        verify(spyController).update();
    }

    @Test
    public void onActiveSubInfoChanged_nonMatchingSubId_doesNotTriggerUpdate() {
        ConvertToEsimPreferenceController spyController = spy(mController);

        SubscriptionInfoEntity mockEntity = mock(SubscriptionInfoEntity.class);
        when(mockEntity.getSubId()).thenReturn(999);
        List<SubscriptionInfoEntity> list = new ArrayList<>();
        list.add(mockEntity);

        spyController.onActiveSubInfoChanged(list);

        verify(spyController, never()).update();
    }

    @Test
    public void handlePreferenceTreeClick_correctKey_launchesIntent() {
        boolean handled = mController.handlePreferenceTreeClick(mPreference);
        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);

        assertThat(handled).isTrue();
        verify(mContext).startActivity(intentCaptor.capture());
        Intent capturedIntent = intentCaptor.getValue();
        assertThat(capturedIntent.getAction())
                .isEqualTo(EuiccManager.ACTION_CONVERT_TO_EMBEDDED_SUBSCRIPTION);
        assertThat(capturedIntent.getIntExtra("subId", -1))
                .isEqualTo(SUB_ID);
    }

    @Test
    public void handlePreferenceTreeClick_wrongKey_returnsFalse() {
        Preference wrongPreference = new Preference(mContext);
        wrongPreference.setKey("some_other_key");

        boolean handled = mController.handlePreferenceTreeClick(wrongPreference);

        assertThat(handled).isFalse();
        verify(mContext, never()).startActivity(any(Intent.class));
    }

    @Test
    public void update_preferenceNull_doesNotCrash() {
        // Do not call displayPreference, so mPreference remains null inside the controller.
        // Calling update() should return early and not throw a NullPointerException.
        mController.update();
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void update_isAvailableAndAirplaneModeOff_preferenceVisibleAndEnabled() {
        ConvertToEsimPreferenceController spyController = spy(mController);
        doReturn(AVAILABLE).when(spyController).getAvailabilityStatus(SUB_ID);
        spyController.notifyAirplaneModeChanged(false);
        PreferenceScreen screen = mock(PreferenceScreen.class);
        when(screen.findPreference(PREF_KEY)).thenReturn(mPreference);
        spyController.displayPreference(screen);

        spyController.update();

        assertThat(mPreference.isVisible()).isTrue();
        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void update_isUnavailable_preferenceInvisible() {
        ConvertToEsimPreferenceController spyController = spy(mController);
        doReturn(CONDITIONALLY_UNAVAILABLE).when(spyController).getAvailabilityStatus(SUB_ID);
        PreferenceScreen screen = mock(PreferenceScreen.class);
        when(screen.findPreference(PREF_KEY)).thenReturn(mPreference);
        spyController.displayPreference(screen);

        spyController.update();

        assertThat(mPreference.isVisible()).isFalse();
    }

    @Test
    @EnableFlags({
            Flags.FLAG_SUPPORT_PSIM_TO_ESIM_CONVERSION,
            android.security.Flags.FLAG_ENABLE_AUTO_SIM_PIN_UI
    })
    public void update_isAvailableAndAirplaneModeOn_preferenceVisibleButDisabled() {
        ConvertToEsimPreferenceController spyController = spy(mController);
        doReturn(AVAILABLE).when(spyController).getAvailabilityStatus(SUB_ID);
        spyController.notifyAirplaneModeChanged(true);
        PreferenceScreen screen = mock(PreferenceScreen.class);
        when(screen.findPreference(PREF_KEY)).thenReturn(mPreference);
        spyController.displayPreference(screen);

        spyController.update();

        assertThat(mPreference.isVisible()).isTrue();
        assertThat(mPreference.isEnabled()).isFalse();
    }

    /**
     * Helper method to build a fully valid ResolveInfo that passes the strict security and priority
     * checks within isValidEuiccComponent().
     */
    private void setupValidEuiccComponent() {
        ResolveInfo info = new ResolveInfo();

        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.packageName = EUICC_PACKAGE_NAME;
        serviceInfo.name = "TestEuiccService";
        serviceInfo.permission = Manifest.permission.BIND_EUICC_SERVICE;
        info.serviceInfo = serviceInfo;

        IntentFilter filter = new IntentFilter();
        filter.setPriority(100);
        info.filter = filter;

        when(mPackageManager.queryIntentActivities(any(Intent.class), anyInt()))
                .thenReturn(Collections.singletonList(info));
        when(mPackageManager.checkPermission(
                Manifest.permission.WRITE_EMBEDDED_SUBSCRIPTIONS, EUICC_PACKAGE_NAME))
                .thenReturn(PackageManager.PERMISSION_GRANTED);
    }
}
