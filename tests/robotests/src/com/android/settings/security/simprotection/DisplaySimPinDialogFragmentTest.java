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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.credentials.CreateCredentialResponse;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.CreateCredentialCancellationException;
import androidx.credentials.exceptions.CreateCredentialException;
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException;
import androidx.fragment.app.FragmentFactory;
import androidx.fragment.app.testing.FragmentScenario;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowSubscriptionManager;
import org.robolectric.shadows.ShadowToast;


import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowAutoManagedSimPinHelper.class,
            DisplaySimPinDialogFragmentTest.ShadowCredentialManager.class,
            DisplaySimPinDialogFragmentTest.ShadowCredentialManagerCompanion.class
        })
public class DisplaySimPinDialogFragmentTest {

    private static final String TITLE = "Test Title";
    private static final String MESSAGE = "Test Message";
    private static final String PIN = "1234";
    private static final int SUB_ID = 1;

    private Context mContext;
    private ShadowSubscriptionManager mShadowSubscriptionManager;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        SubscriptionManager subscriptionManager =
                mContext.getSystemService(SubscriptionManager.class);
        mShadowSubscriptionManager = Shadow.extract(subscriptionManager);
    }

    @After
    public void tearDown() {
        ShadowAutoManagedSimPinHelper.reset();
        ShadowCredentialManager.reset();
        ShadowCredentialManagerCompanion.reset();
    }

    @Test
    public void newInstance_argumentsSet() {
        DisplaySimPinDialogFragment fragment =
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID);
        Bundle args = fragment.getArguments();
        assertThat(args.getString("title")).isEqualTo(TITLE);
        assertThat(args.getString("message")).isEqualTo(MESSAGE);
        assertThat(args.getString("pin")).isEqualTo(PIN);
        assertThat(args.getInt("subscription_id")).isEqualTo(SUB_ID);
        assertThat(args.getBoolean("show_save_button")).isTrue();
    }

    @Test
    public void newInstance_argumentsSet_showSaveButton() {
        DisplaySimPinDialogFragment fragment =
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID, false);
        Bundle args = fragment.getArguments();
        assertThat(args.getString("title")).isEqualTo(TITLE);
        assertThat(args.getString("message")).isEqualTo(MESSAGE);
        assertThat(args.getString("pin")).isEqualTo(PIN);
        assertThat(args.getInt("subscription_id")).isEqualTo(SUB_ID);
        assertThat(args.getBoolean("show_save_button")).isFalse();
    }

    @Test
    public void onCreate_parametersExtracted() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    TextView titleView = view.findViewById(R.id.dialog_title);
                    TextView messageView = view.findViewById(R.id.dialog_message);
                    assertThat(titleView.getText().toString()).isEqualTo(TITLE);
                    assertThat(messageView.getText().toString()).isEqualTo(MESSAGE);
                });
    }

    @Test
    public void onCreateDialog_pinNotNull_saveButtonVisible() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    assertThat(saveButton.getVisibility()).isEqualTo(View.VISIBLE);
                });
    }

    @Test
    public void onCreateDialog_pinNotNull_showSaveButtonFalse_saveButtonGone() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID, false)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    assertThat(saveButton.getVisibility()).isEqualTo(View.GONE);
                });
    }

    @Test
    public void onCreateDialog_pinNull_saveButtonGone() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, null, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    assertThat(saveButton.getVisibility()).isEqualTo(View.GONE);
                });
    }

    @Test
    public void onCreateDialog_pinEmpty_saveButtonGone() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, "", SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    assertThat(saveButton.getVisibility()).isEqualTo(View.GONE);
                });
    }

    @Test
    public void getSimUsername_hasPhoneNumber_hasCarrier_returnsCarrierAndPhoneNumber() {
        setupActiveSubscription(SUB_ID, "Vodafone", "+447517100111", null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM Vodafone +447517100111");
                });
    }

    @Test
    public void getSimUsername_hasPhoneNumber_noCarrier_returnsOnlyPhoneNumber() {
        setupActiveSubscription(SUB_ID, null, "+447517100111", null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM +447517100111");
                });
    }

    @Test
    public void getSimUsername_noPhoneNumber_hasCarrier_hasIccId_returnsCarrierAndIccId() {
        setupActiveSubscription(SUB_ID, "EE", null, "123456789873");

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM EE #9873");
                });
    }

    @Test
    public void getSimUsername_noPhoneNumber_noCarrier_hasIccId_returnsOnlyIccId() {
        setupActiveSubscription(SUB_ID, null, null, "123456784843");

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM #4843");
                });
    }

    @Test
    public void getSimUsername_noPhoneNumber_hasCarrier_noIccId_returnsCarrierOnly() {
        setupActiveSubscription(SUB_ID, "Vodafone", null, null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM Vodafone");
                });
    }

    @Test
    public void getSimUsername_noPhoneNumber_noCarrier_noIccId_returnsWorstFallback() {
        setupActiveSubscription(SUB_ID, null, null, null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM");
                });
    }

    @Test
    public void getSimUsername_nullSubInfo_noPhoneNumber_returnsWorstFallback() {
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(new ArrayList<>());
        ShadowAutoManagedSimPinHelper.sPhoneNumber = null;

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM");
                });
    }

    @Test
    public void getSimUsername_emptyDisplayName_hasCarrierName_fallsBackToCarrierName() {
        setupActiveSubscription(SUB_ID, "", "VodafoneCarrier", "+447517100111", null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM VodafoneCarrier +447517100111");
                });
    }

    @Test
    public void getSimUsername_hasPhoneNumber_hasCountryIso_formatsToE164() {
        setupActiveSubscription(SUB_ID, "Carrier", null, "US", "6505551234", null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    String username = fragment.getSimUsername(mContext, SUB_ID);
                    assertThat(username).isEqualTo("SIM Carrier +16505551234");
                });
    }

    @Test
    public void onDismiss_publishesFragmentResult() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AtomicBoolean resultReceived = new AtomicBoolean(false);
                    fragment.getParentFragmentManager()
                            .setFragmentResultListener(
                                    DisplaySimPinDialogFragment.ACTION_DISPLAY_SIM_PIN_DISMISSED,
                                    fragment,
                                    (requestKey, bundle) ->
                                            resultReceived.set(
                                                    bundle.getBoolean(
                                                            DisplaySimPinDialogFragment
                                                            .ACTION_DISPLAY_SIM_PIN_DISMISSED)));

                    fragment.onDismiss(fragment.getDialog());

                    assertThat(resultReceived.get()).isTrue();
                });
    }

    @Test
    public void saveToCredentialManager_onResult_dialogCloses() {
        CredentialManager mockCredentialManager = mock(CredentialManager.class);
        ShadowCredentialManager.sCredentialManager = mockCredentialManager;
        ShadowCredentialManagerCompanion.sCredentialManager = mockCredentialManager;

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    saveButton.performClick();

                    ArgumentCaptor<
                                    CredentialManagerCallback<
                                            CreateCredentialResponse, CreateCredentialException>>
                            captor = ArgumentCaptor.forClass(CredentialManagerCallback.class);
                    verify(mockCredentialManager)
                            .createCredentialAsync(any(), any(), any(), any(), captor.capture());

                    captor.getValue().onResult(mock(CreateCredentialResponse.class));

                    assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(
                            mContext.getString(R.string.sim_pin_saved_successfully));
                    assertThat(dialog.isShowing()).isFalse();
                });
    }

    @Test
    public void saveToCredentialManager_onCancellation_dialogRemainsShowing() {
        CredentialManager mockCredentialManager = mock(CredentialManager.class);
        ShadowCredentialManager.sCredentialManager = mockCredentialManager;
        ShadowCredentialManagerCompanion.sCredentialManager = mockCredentialManager;

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    saveButton.performClick();

                    ArgumentCaptor<
                                    CredentialManagerCallback<
                                            CreateCredentialResponse, CreateCredentialException>>
                            captor = ArgumentCaptor.forClass(CredentialManagerCallback.class);
                    verify(mockCredentialManager)
                            .createCredentialAsync(any(), any(), any(), any(), captor.capture());

                    captor.getValue()
                            .onError(new CreateCredentialCancellationException("User cancelled"));

                    assertThat(dialog.isShowing()).isTrue();
                });
    }

    @Test
    public void saveToCredentialManager_onError_dialogRemainsShowing() {
        CredentialManager mockCredentialManager = mock(CredentialManager.class);
        ShadowCredentialManager.sCredentialManager = mockCredentialManager;
        ShadowCredentialManagerCompanion.sCredentialManager = mockCredentialManager;

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    saveButton.performClick();

                    ArgumentCaptor<
                                    CredentialManagerCallback<
                                            CreateCredentialResponse, CreateCredentialException>>
                            captor = ArgumentCaptor.forClass(CredentialManagerCallback.class);
                    verify(mockCredentialManager)
                            .createCredentialAsync(any(), any(), any(), any(), captor.capture());

                    captor.getValue().onError(new CreateCredentialNoCreateOptionException());

                    assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(
                            mContext.getString(R.string.sim_pin_saving_no_password_manager));
                    assertThat(dialog.isShowing()).isTrue();
                });
    }

    @Test
    public void saveToCredentialManager_onGenericError_dialogRemainsShowing() {
        CredentialManager mockCredentialManager = mock(CredentialManager.class);
        ShadowCredentialManager.sCredentialManager = mockCredentialManager;
        ShadowCredentialManagerCompanion.sCredentialManager = mockCredentialManager;

        FragmentScenario<DisplaySimPinDialogFragment> scenario =
                FragmentScenario.launch(
                        DisplaySimPinDialogFragment.class,
                        DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID)
                                .getArguments(),
                        R.style.Theme_Settings,
                        (FragmentFactory) null);
        scenario.onFragment(
                fragment -> {
                    AlertDialog dialog = (AlertDialog) fragment.getDialog();
                    View view = dialog.getWindow().getDecorView();
                    Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
                    saveButton.performClick();

                    ArgumentCaptor<
                                    CredentialManagerCallback<
                                            CreateCredentialResponse, CreateCredentialException>>
                            captor = ArgumentCaptor.forClass(CredentialManagerCallback.class);
                    verify(mockCredentialManager)
                            .createCredentialAsync(any(), any(), any(), any(), captor.capture());

                    captor.getValue().onError(mock(CreateCredentialException.class));

                    assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(
                            mContext.getString(R.string.sim_pin_saving_generic_error));
                    assertThat(dialog.isShowing()).isTrue();
                });
    }

    @Test
    public void shouldShowIcon_portrait_returnsTrue() {
        DisplaySimPinDialogFragment fragment = new DisplaySimPinDialogFragment();
        Configuration config = new Configuration();
        config.orientation = Configuration.ORIENTATION_PORTRAIT;
        config.fontScale = 1.5f;
        config.screenHeightDp = 300;

        assertThat(fragment.shouldShowIcon(config)).isTrue();
    }

    @Test
    public void shouldShowIcon_landscape_fontSmall_heightLarge_returnsTrue() {
        DisplaySimPinDialogFragment fragment = new DisplaySimPinDialogFragment();
        Configuration config = new Configuration();
        config.orientation = Configuration.ORIENTATION_LANDSCAPE;
        config.fontScale = 1.0f;
        config.screenHeightDp = 700;

        assertThat(fragment.shouldShowIcon(config)).isTrue();
    }

    @Test
    public void shouldShowIcon_landscape_fontTooLarge_returnsFalse() {
        DisplaySimPinDialogFragment fragment = new DisplaySimPinDialogFragment();
        Configuration config = new Configuration();
        config.orientation = Configuration.ORIENTATION_LANDSCAPE;
        config.fontScale = 1.2f;
        config.screenHeightDp = 700;

        assertThat(fragment.shouldShowIcon(config)).isFalse();
    }

    @Test
    public void shouldShowIcon_landscape_screenTooShort_returnsFalse() {
        DisplaySimPinDialogFragment fragment = new DisplaySimPinDialogFragment();
        Configuration config = new Configuration();
        config.orientation = Configuration.ORIENTATION_LANDSCAPE;
        config.fontScale = 1.0f;
        config.screenHeightDp = 500;

        assertThat(fragment.shouldShowIcon(config)).isFalse();
    }

    private void setupActiveSubscription(
            int subId,
            String displayName,
            String carrierName,
            String countryIso,
            String phoneNumber,
            String iccId) {
        SubscriptionInfo info =
                ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
                        .setId(subId)
                        .setSimSlotIndex(0)
                        .setDisplayName(displayName)
                        .setCarrierName(carrierName)
                        .setCountryIso(countryIso)
                        .setIccId(iccId)
                        .buildSubscriptionInfo();
        List<SubscriptionInfo> list = new ArrayList<>();
        list.add(info);
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(list);

        ShadowAutoManagedSimPinHelper.sPhoneNumber = phoneNumber;
    }

    private void setupActiveSubscription(
            int subId, String displayName, String carrierName, String phoneNumber, String iccId) {
        setupActiveSubscription(subId, displayName, carrierName, null, phoneNumber, iccId);
    }

    private void setupActiveSubscription(
            int subId, String displayName, String phoneNumber, String iccId) {
        setupActiveSubscription(subId, displayName, null, null, phoneNumber, iccId);
    }

    @Implements(CredentialManager.class)
    public static class ShadowCredentialManager {
        public static CredentialManager sCredentialManager;

        @Implementation
        protected static CredentialManager create(Context context) {
            return sCredentialManager;
        }

        public static void reset() {
            sCredentialManager = null;
        }
    }

    @Implements(CredentialManager.Companion.class)
    public static class ShadowCredentialManagerCompanion {
        public static CredentialManager sCredentialManager;

        @Implementation
        protected CredentialManager create(Context context) {
            return sCredentialManager;
        }

        public static void reset() {
            sCredentialManager = null;
        }
    }
}
