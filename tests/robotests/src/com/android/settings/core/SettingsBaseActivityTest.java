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

package com.android.settings.core;

import static com.android.settingslib.collapsingtoolbar.R.id.collapsing_toolbar;
import static com.google.common.truth.Truth.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import android.content.res.Resources;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;

import com.android.settings.R;
import com.android.settings.flags.Flags;
import com.android.settings.testutils.shadow.ShadowActivityEmbeddingUtils;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowActivityEmbeddingUtils.class})
public class SettingsBaseActivityTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @After
    public void tearDown() {
        ShadowActivityEmbeddingUtils.reset();
    }

    @Test
    @DisableFlags(Flags.FLAG_FIXED_EMBEDDED_HEADER_SIZE)
    public void onCreate_flagDisabledNotEmbedded_usesCollapsingLayout() {
        ShadowActivityEmbeddingUtils.setIsAlreadyEmbedded(false);

        TestActivity activity = Robolectric.buildActivity(TestActivity.class)
                .setup().get();

        // Verify that it doesn't use the non-collapsing layout.
        // We can check if the content view is inflated correctly.
        // Collapsing layout should have the collapsing toolbar ID.
        View toolbar = activity.findViewById(collapsing_toolbar);
        assertThat(toolbar).isNotNull();
    }

    @Test
    @EnableFlags(Flags.FLAG_FIXED_EMBEDDED_HEADER_SIZE)
    public void onCreate_flagEnabledAndXmlTrueEmbedded_usesNonCollapsingLayout() {
        ShadowActivityEmbeddingUtils.setIsAlreadyEmbedded(true);

        TestActivityXmlTrue activity = Robolectric.buildActivity(TestActivityXmlTrue.class)
                .setup().get();

        // Non-collapsing layout does NOT have the collapsing_toolbar ID.
        View toolbar = activity.findViewById(collapsing_toolbar);
        assertThat(toolbar).isNull();

        // But it should have the action_bar (Toolbar) from
        // non_collapsing_toolbar_content_layout.xml
        View actionBar = activity.findViewById(R.id.action_bar);
        assertThat(actionBar).isNotNull();
    }

    @Test
    @DisableFlags(Flags.FLAG_FIXED_EMBEDDED_HEADER_SIZE)
    public void onCreate_flagDisabledEmbeddedButXmlTrue_usesCollapsingLayout() {
        ShadowActivityEmbeddingUtils.setIsAlreadyEmbedded(true);

        TestActivityXmlTrue activityXmlTrue = Robolectric.buildActivity(
                TestActivityXmlTrue.class).setup().get();

        // With AND logic, if flag is disabled, it should fall back to collapsing layout
        View toolbar = activityXmlTrue.findViewById(collapsing_toolbar);
        assertThat(toolbar).isNotNull();
    }

    @Test
    @EnableFlags(Flags.FLAG_FIXED_EMBEDDED_HEADER_SIZE)
    public void onCreate_flagEnabledEmbeddedButXmlFalse_usesCollapsingLayout() {
        ShadowActivityEmbeddingUtils.setIsAlreadyEmbedded(true);

        // TestActivity has XML false by default
        TestActivity activity = Robolectric.buildActivity(TestActivity.class)
                .setup().get();

        // With AND logic, if XML is false, it should fall back to collapsing layout
        View toolbar = activity.findViewById(collapsing_toolbar);
        assertThat(toolbar).isNotNull();
    }

    @Test
    @DisableFlags(Flags.FLAG_FIXED_EMBEDDED_HEADER_SIZE)
    public void onCreate_flagDisabledEmbeddedXmlFalse_usesCollapsingLayout() {
        ShadowActivityEmbeddingUtils.setIsAlreadyEmbedded(true);

        TestActivity activity = Robolectric.buildActivity(TestActivity.class)
                .setup().get();

        View toolbar = activity.findViewById(collapsing_toolbar);
        assertThat(toolbar).isNotNull();
    }

    public static class TestActivity extends SettingsBaseActivity {
    }

    public static class TestActivityXmlTrue extends SettingsBaseActivity {
        private Resources mResources;

        @Override
        public Resources getResources() {
            if (mResources == null) {
                mResources = spy(super.getResources());
                doReturn(true).when(mResources)
                        .getBoolean(R.bool.config_fixed_embedded_header_size);
            }
            return mResources;
        }
    }
}
