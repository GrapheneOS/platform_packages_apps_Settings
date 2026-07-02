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

import android.content.Context;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentFactory;
import androidx.fragment.app.testing.FragmentScenario;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowSubscriptionManager;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowAutoManagedSimPinHelper.class})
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
        SubscriptionManager subscriptionManager = mContext.getSystemService(
                SubscriptionManager.class);
        mShadowSubscriptionManager = Shadow.extract(subscriptionManager);
    }

    @After
    public void tearDown() {
        ShadowAutoManagedSimPinHelper.reset();
    }

    @Test
    public void newInstance_argumentsSet() {
        DisplaySimPinDialogFragment fragment = DisplaySimPinDialogFragment.newInstance(TITLE,
                MESSAGE, PIN, SUB_ID);
        Bundle args = fragment.getArguments();
        assertThat(args.getString("title")).isEqualTo(TITLE);
        assertThat(args.getString("message")).isEqualTo(MESSAGE);
        assertThat(args.getString("pin")).isEqualTo(PIN);
        assertThat(args.getInt("subscription_id")).isEqualTo(SUB_ID);
    }

    @Test
    public void onCreate_parametersExtracted() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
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
        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            AlertDialog dialog = (AlertDialog) fragment.getDialog();
            View view = dialog.getWindow().getDecorView();
            Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
            assertThat(saveButton.getVisibility()).isEqualTo(View.VISIBLE);
        });
    }

    @Test
    public void onCreateDialog_pinNull_saveButtonGone() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, null,
                        SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            AlertDialog dialog = (AlertDialog) fragment.getDialog();
            View view = dialog.getWindow().getDecorView();
            Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
            assertThat(saveButton.getVisibility()).isEqualTo(View.GONE);
        });
    }

    @Test
    public void onCreateDialog_pinEmpty_saveButtonGone() {
        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, "", SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            AlertDialog dialog = (AlertDialog) fragment.getDialog();
            View view = dialog.getWindow().getDecorView();
            Button saveButton = view.findViewById(R.id.save_to_credential_manager_button);
            assertThat(saveButton.getVisibility()).isEqualTo(View.GONE);
        });
    }

    @Test
    public void getSimUsername_validSubInfo_hasPhoneNumber_returnsFullUsername() {
        setupActiveSubscription(SUB_ID, "My Carrier", "1234567890");

        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            String username = fragment.getSimUsername(mContext, SUB_ID);
            String expectedSuffix = mContext.getString(
                    R.string.sim_credential_manager_username_suffix);
            assertThat(username).isEqualTo("My Carrier - #7890 " + expectedSuffix);
        });
    }

    @Test
    public void getSimUsername_validSubInfo_noPhoneNumber_returnsUsernameWithoutPhone() {
        setupActiveSubscription(SUB_ID, "My Carrier", null);

        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            String username = fragment.getSimUsername(mContext, SUB_ID);
            String expectedSuffix = mContext.getString(
                    R.string.sim_credential_manager_username_suffix);
            assertThat(username).isEqualTo("My Carrier " + expectedSuffix);
        });
    }

    @Test
    public void getSimUsername_invalidSubInfo_hasPhoneNumber_returnsUsernameWithPhoneOnly() {
        // No active subscription setup for SUB_ID
        ShadowAutoManagedSimPinHelper.sPhoneNumber = "1234567890";

        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            String username = fragment.getSimUsername(mContext, SUB_ID);
            String expectedSuffix = mContext.getString(
                    R.string.sim_credential_manager_username_suffix);
            assertThat(username).isEqualTo("#7890 " + expectedSuffix);
        });
    }

    @Test
    public void getSimUsername_invalidSubInfo_noPhoneNumber_returnsSuffixOnly() {
        // No active subscription setup, no phone number
        ShadowAutoManagedSimPinHelper.sPhoneNumber = null;

        FragmentScenario<DisplaySimPinDialogFragment> scenario = FragmentScenario.launch(
                DisplaySimPinDialogFragment.class,
                DisplaySimPinDialogFragment.newInstance(TITLE, MESSAGE, PIN, SUB_ID).getArguments(),
                R.style.Theme_Settings,
                (FragmentFactory) null
        );
        scenario.onFragment(fragment -> {
            String username = fragment.getSimUsername(mContext, SUB_ID);
            String expectedSuffix = mContext.getString(
                    R.string.sim_credential_manager_username_suffix);
            assertThat(username).isEqualTo(expectedSuffix);
        });
    }

    private void setupActiveSubscription(int subId, String displayName, String phoneNumber) {
        SubscriptionInfo info = ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
                .setId(subId)
                .setSimSlotIndex(0)
                .setDisplayName(displayName)
                .buildSubscriptionInfo();
        List<SubscriptionInfo> list = new ArrayList<>();
        list.add(info);
        mShadowSubscriptionManager.setActiveSubscriptionInfoList(list);

        ShadowAutoManagedSimPinHelper.sPhoneNumber = phoneNumber;
    }
}
