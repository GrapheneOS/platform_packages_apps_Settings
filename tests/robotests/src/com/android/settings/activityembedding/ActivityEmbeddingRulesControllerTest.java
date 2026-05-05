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

package com.android.settings.activityembedding;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;

import androidx.window.WindowSdkExtensions;
import androidx.window.embedding.SplitAttributes;
import androidx.window.embedding.SplitController;
import androidx.window.embedding.SplitPairFilter;
import androidx.window.embedding.SplitPairRule;

import com.android.settings.testutils.shadow.ShadowActivityEmbeddingUtils;
import com.android.settings.testutils.shadow.ShadowRuleController;
import com.android.settings.testutils.shadow.ShadowSplitController;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowActivityEmbeddingUtils.class,
        ShadowRuleController.class,
        ShadowSplitController.class,
        ActivityEmbeddingRulesControllerTest.ShadowWindowSdkExtensions.class
})
public class ActivityEmbeddingRulesControllerTest {

    private Context mContext;
    private ActivityEmbeddingRulesController mController;
    private SplitController mMockSplitController;

    @Before
    public void setUp() {
        mContext = createMockContextWithMaxWidth(468);
        mMockSplitController = mock(SplitController.class);
        ShadowSplitController.setSplitController(mMockSplitController);
        mController = new ActivityEmbeddingRulesController(mContext);
    }

    @After
    public void tearDown() {
        ShadowRuleController.reset();
    }

    @Test
    public void registerTwoPanePairRuleForSearchInPrimaryPane_addsRuleWithWildcard() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);

        ComponentName searchComponent = new ComponentName(mContext, "SearchActivity");
        ActivityEmbeddingRulesController.registerTwoPanePairRuleForSearchInPrimaryPane(
                mContext, searchComponent, null /* secondaryIntentAction */);

        SplitPairRule rule = (SplitPairRule) ShadowRuleController.getAddedRules().get(0);
        SplitPairFilter filter = rule.getFilters().iterator().next();
        assertThat(ShadowRuleController.getAddedRules()).hasSize(1);
        assertThat(filter.getPrimaryActivityName()).isEqualTo(searchComponent);
        assertThat(filter.getSecondaryActivityName().getClassName()).isEqualTo("*");
        assertThat(filter.getSecondaryActivityIntentAction()).isNull();
    }

    @Test
    public void calculateSplitAttributes_belowMaxWidth_returnsDefaultRatio() {
        // Set up default split attributes.
        float defaultRatio = ActivityEmbeddingUtils.getSplitRatio(mContext);
        SplitAttributes defaultAttributes = new SplitAttributes.Builder()
                .setSplitType(SplitAttributes.SplitType.ratio(defaultRatio))
                .setLayoutDirection(SplitAttributes.LayoutDirection.LOCALE)
                .build();
        int maxPrimaryPaneWidthDp = ActivityEmbeddingUtils.getPrimaryPaneMaxWidthDp(mContext);
        // Window width is less than the max primary pane width.
        float windowWidthDp = (maxPrimaryPaneWidthDp / defaultRatio) - 100f;

        // Calculate the actual split attributes.
        SplitAttributes actual = mController.calculateSplitAttributes(
                defaultAttributes,
                /* areDefaultConstraintsSatisfied= */ true,
                windowWidthDp,
                defaultRatio,
                maxPrimaryPaneWidthDp);

        // Assert that the split attributes are the same as the default attributes.
        assertThat(actual.getSplitType()).isEqualTo(SplitAttributes.SplitType.ratio(defaultRatio));
    }

    @Test
    public void calculateSplitAttributes_aboveMaxWidth_returnsCappedRatio() {
        // Set up default split attributes.
        float defaultRatio = ActivityEmbeddingUtils.getSplitRatio(mContext);
        SplitAttributes defaultAttributes = new SplitAttributes.Builder()
                .setSplitType(SplitAttributes.SplitType.ratio(defaultRatio))
                .setLayoutDirection(SplitAttributes.LayoutDirection.LOCALE)
                .build();
        int maxPrimaryPaneWidthDp = ActivityEmbeddingUtils.getPrimaryPaneMaxWidthDp(mContext);
        // Window width is greater than the max primary pane width.
        float windowWidthDp = (maxPrimaryPaneWidthDp / defaultRatio) + 1000f;
        float expectedRatio = maxPrimaryPaneWidthDp / windowWidthDp;

        // Calculate the actual split attributes.
        SplitAttributes actual = mController.calculateSplitAttributes(
                defaultAttributes,
                /* areDefaultConstraintsSatisfied= */ true,
                windowWidthDp,
                defaultRatio,
                maxPrimaryPaneWidthDp);

        // Assert that the split attributes are the same as the expected attributes.
        assertThat(actual.getSplitType()).isEqualTo(SplitAttributes.SplitType.ratio(expectedRatio));
    }

    @Test
    public void calculateSplitAttributes_constraintsNotSatisfied_returnsExpandContainers() {
        // Set up default split attributes.
        float defaultRatio = ActivityEmbeddingUtils.getSplitRatio(mContext);
        SplitAttributes defaultAttributes = new SplitAttributes.Builder()
                .setSplitType(SplitAttributes.SplitType.ratio(defaultRatio))
                .setLayoutDirection(SplitAttributes.LayoutDirection.LOCALE)
                .build();
        int maxPrimaryPaneWidthDp = ActivityEmbeddingUtils.getPrimaryPaneMaxWidthDp(mContext);
        // Window width is greater than the max primary pane width.
        float windowWidthDp = (maxPrimaryPaneWidthDp / defaultRatio) + 1000f;

        // Default constraints are not satisfied, so the split attributes should fall back to
        // expandContainers (stacked).
        SplitAttributes actual = mController.calculateSplitAttributes(
                defaultAttributes,
                /* areDefaultConstraintsSatisfied= */ false,
                windowWidthDp,
                defaultRatio,
                maxPrimaryPaneWidthDp);

        // Assert that the split attributes are expandContainers when default constraints are not
        // satisfied.
        assertThat(actual.getSplitType()).isEqualTo(SplitAttributes.SplitType.SPLIT_TYPE_EXPAND);
    }

    @Test
    public void initRules_searchInPrimaryPaneEnabled_registersCalculator() {
        // Set up the shadow class to enable embedding activity and search in primary pane.
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        mController = new ActivityEmbeddingRulesController(mContext);

        mController.initRules();

        verify(mMockSplitController).setSplitAttributesCalculator(any());
    }

    @Test
    public void initRules_searchInPrimaryPaneDisabled_doesNotRegisterCalculator() {
        // Set up the shadow class to enable embedding activity and disable search in primary pane.
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(false);
        mController = new ActivityEmbeddingRulesController(mContext);

        mController.initRules();

        verify(mMockSplitController, never()).setSplitAttributesCalculator(any());
    }

    @Test
    public void initRules_primaryPaneMaxWidthIsZero_doesNotRegisterCalculator() {
        // Set up the shadow class to enable embedding activity and search in primary pane.
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        Context customContext = createMockContextWithMaxWidth(0);
        mController = new ActivityEmbeddingRulesController(customContext);

        mController.initRules();

        verify(mMockSplitController, never()).setSplitAttributesCalculator(any());
    }

    private Context createMockContextWithMaxWidth(int maxPrimaryPaneWidthDp) {
        Context baseContext = RuntimeEnvironment.application;
        return new ContextWrapper(baseContext) {
            @Override
            public Resources getResources() {
                return new Resources(
                        baseContext.getResources().getAssets(),
                        baseContext.getResources().getDisplayMetrics(),
                        baseContext.getResources().getConfiguration()) {
                    @Override
                    public int getInteger(int id) {
                        if (id == com.android.settings.R.integer
                                .config_activity_embed_primary_pane_max_width_dp) {
                            return maxPrimaryPaneWidthDp;
                        }
                        return super.getInteger(id);
                    }
                };
            }
        };
    }

    @Implements(WindowSdkExtensions.class)
    public static class ShadowWindowSdkExtensions {
        @Implementation
        public int getExtensionVersion() {
            return 2;
        }
    }
}
