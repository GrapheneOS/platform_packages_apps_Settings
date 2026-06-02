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

package com.android.settings.widget;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * A {@link LinearLayoutManager} that prevents multiple scroll requests when
 * the same child of {@link RecyclerView} repeatedly requests visibility
 * when focus is changed.
 */
public class SingleFocusScrollLinearLayoutManager extends LinearLayoutManager {

    private int mLastFocusedPosition = RecyclerView.NO_POSITION;

    public SingleFocusScrollLinearLayoutManager(Context context) {
        super(context);
    }

    @Override
    public boolean requestChildRectangleOnScreen(
            @NonNull RecyclerView parent,
            @NonNull View child,
            @NonNull Rect rect,
            boolean immediate,
            boolean focusedChildVisible) {
        int currentPosition = parent.getChildAdapterPosition(child);
        if (currentPosition == mLastFocusedPosition) {
            return false;
        }
        mLastFocusedPosition = currentPosition;
        return super.requestChildRectangleOnScreen(
            parent, child, rect, immediate, focusedChildVisible);
    }
}
