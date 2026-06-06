/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.testutils.shadow;

import android.app.Activity;
import android.content.Context;

import androidx.window.embedding.SplitController;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Resetter;

/**
 * Shadow class for {@link SplitController} to test embedding activity features.
 */
@Implements(SplitController.class)
public class ShadowSplitController {
    private static boolean sIsActivityEmbedded;
    private static boolean sIsSplitAttributesCalculatorRegistered;
    private static SplitController sInstance;

    @Implementation
    protected static boolean isActivityEmbedded(Activity activity) {
        return sIsActivityEmbedded;
    }

    public static void setIsActivityEmbedded(boolean isActivityEmbedded) {
        sIsActivityEmbedded = isActivityEmbedded;
    }

    public static boolean isSplitAttributesCalculatorRegistered() {
        return sIsSplitAttributesCalculatorRegistered;
    }

    @Implementation
    public void setSplitAttributesCalculator(Object calculator) {
        sIsSplitAttributesCalculatorRegistered = true;
    }

    @Implementation
    public static SplitController getInstance(Context context) {
        return sInstance;
    }

    public static void setSplitController(SplitController splitController) {
        sInstance = splitController;
    }

    @Resetter
    public static void reset() {
        sIsActivityEmbedded = false;
        sIsSplitAttributesCalculatorRegistered = false;
        sInstance = null;
    }
}

