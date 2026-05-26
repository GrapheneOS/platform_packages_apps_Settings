/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.connecteddevice.display

import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Unfortunately, in the world of IEEE 32-bit floats, A + X - X is not always == A
// For example: A = 1075.4271f
//              C = 1249.2203f
// For example: - A - 173.79326f = - C
// However:     - C + A = - 173.79321f
// So we need to keep track of how the movingDisplay block is attaching to otherDisplays throughout
// the calculations below. We cannot use the rect.left with its width as a proxy for rect.right. We
// have to save the "inner" or attached side and use the width or height to calculate the "external"
// side.

/** A potential X position for the display to clamp at. */
private class XCoor(
    val left: Float,
    val right: Float,

    /**
     * If present, the position of the display being attached to. If absent, indicates the X
     * position is derived from the exact drag position.
     */
    val attaching: RectF?,

    /**
     * If true, this coordinate represents an alignment snap (e.g. left-to-left) rather than an
     * adjacency snap (e.g. right-to-left).
     */
    val isSnapAlignment: Boolean = false,
)

/** A potential Y position for the display to clamp at. */
private class YCoor(
    val top: Float,
    val bottom: Float,

    /**
     * If present, the position of the display being attached to. If absent, indicates the Y
     * position is derived from the exact drag position.
     */
    val attaching: RectF?,

    /**
     * If true, this coordinate represents an alignment snap (e.g. top-to-top) rather than an
     * adjacency snap (e.g. bottom-to-top).
     */
    val isSnapAlignment: Boolean = false,
)

/**
 * Finds the optimal clamp position assuming the user has dragged the block to `movingDisplay`.
 *
 * @param otherDisplays positions of the stationary displays (every one not being dragged)
 * @param movingDisplay the position the user is current holding the block during a drag
 * @param snapThreshold maximum distance in display coordinates to snap for alignment
 * @return the clamp position as a RectF, whose dimensions will match that of `movingDisplay`
 */
fun clampPosition(
    otherDisplays: Iterable<RectF>,
    movingDisplay: RectF,
    snapThreshold: Float = 0f,
): RectF {
    /**
     * Scenarios:
     * <pre>
     * 1. Left edge of other display
     *  ---------------
     * | Main | Other |
     * ---------------
     * 2. Right edge of other display
     *  ---------------
     * | Main | Other |
     * --------------
     * 3. Left-to-left horizontal snapping
     *  ------------
     * |   Other   |
     * ------------
     *  -------
     * | Main |
     * -------
     * 4. Right-to-right horizontal snapping
     *  ------------
     * |   Other   |
     * ------------
     *       -------
     *      | Main |
     *      -------
     * </pre>
     */
    val xCoors =
        otherDisplays
            .flatMap {
                listOf(
                    // Adjacency: Attaching to left edge of `it`
                    XCoor(it.left - movingDisplay.width(), it.left, it, isSnapAlignment = false),
                    // Adjacency: Attaching to right edge of `it`
                    XCoor(it.right, it.right + movingDisplay.width(), it, isSnapAlignment = false),
                    // Alignment: Left-to-left horizontal snapping
                    XCoor(it.left, it.left + movingDisplay.width(), it, isSnapAlignment = true),
                    // Alignment: Right-to-right horizontal snapping
                    XCoor(it.right - movingDisplay.width(), it.right, it, isSnapAlignment = true),
                )
            }
            .plusElement(XCoor(movingDisplay.left, movingDisplay.right, null))

    /**
     * Scenarios:
     * <pre>
     * 1. Top edge of other display
     *  -------
     * | Main |
     * -------
     *  ------------
     * |   Other   |
     * ------------
     * 2. Bottom edge of other display
     *  ------------
     * |   Other   |
     * ------------
     *  -------
     * | Main |
     * -------
     * 3. Top-to-top vertical snapping
     *  -------  --------
     * |      | | Other |
     * | Main |  -------
     * |      |
     * -------
     * 4. Bottom-to-bottom vertical snapping
     *  -------
     * |      |
     * | Main |  --------
     * |      | | Other |
     * -------  --------
     * </pre>
     */
    val yCoors =
        otherDisplays
            .flatMap {
                listOf(
                    // Adjacency: Attaching to the top edge of `it`
                    YCoor(it.top - movingDisplay.height(), it.top, it, isSnapAlignment = false),
                    // Adjacency: Attaching to the bottom edge of `it`
                    YCoor(
                        it.bottom,
                        it.bottom + movingDisplay.height(),
                        it,
                        isSnapAlignment = false,
                    ),
                    // Alignment: Top-to-top vertical snapping
                    YCoor(it.top, it.top + movingDisplay.height(), it, isSnapAlignment = true),
                    // Alignment: Bottom-to-bottom vertical snapping
                    YCoor(it.bottom - movingDisplay.height(), it.bottom, it, isSnapAlignment = true),
                )
            }
            .plusElement(YCoor(movingDisplay.top, movingDisplay.bottom, null))

    class Cand(val x: XCoor, val y: YCoor) {
        /**
         * Returns true if the Y range of this candidate overlaps with the Y range of other display
         * block.
         */
        fun overlapsY(other: RectF) = y.top <= other.bottom && y.bottom >= other.top

        /**
         * Returns true if the X range of this candidate overlaps with the X range of other display
         * block.
         */
        fun overlapsX(other: RectF) = x.left <= other.right && x.right >= other.left
    }

    val candidateGrid = xCoors.flatMap { x -> yCoors.map { y -> Cand(x, y) } }
    val hasAttachInRange =
        candidateGrid.filter {
            val xAttaching = it.x.attaching
            val yAttaching = it.y.attaching

            if (xAttaching != null && !it.x.isSnapAlignment) {
                // X-Adjacency requires Y-overlap.
                it.overlapsY(xAttaching)
            } else if (yAttaching != null && !it.y.isSnapAlignment) {
                // Y-Adjacency requires X-overlap.
                it.overlapsX(yAttaching)
            } else {
                // Not touching any display. Alignment alone is not enough to be valid.
                false
            }
        }
    // Clamp positions closest to the user's drag position are best. Sort by increasing distance
    // from it, so the best will be first.
    // If a coordinate is within snapThreshold, we treat its distance as 0 to prioritize snapping.
    val prioritized =
        hasAttachInRange.sortedBy {
            val dx =
                if (it.x.attaching != null && abs(it.x.left - movingDisplay.left) <= snapThreshold)
                    0f
                else it.x.left - movingDisplay.left
            val dy =
                if (it.y.attaching != null && abs(it.y.top - movingDisplay.top) <= snapThreshold) 0f
                else it.y.top - movingDisplay.top
            hypot(dx, dy)
        }
    val notIntersectingAny =
        prioritized
            .asSequence()
            .map { RectF(it.x.left, it.y.top, it.x.right, it.y.bottom) }
            .filter { p -> otherDisplays.all { !intersects(p, it) } }

    // Note we return a copy of `movingDisplay` if there is no valid clamp position, which will only
    // happen if `otherDisplays` is empty or has no valid rectangles. It may not be wise to rely on
    // this behavior.
    return notIntersectingAny.firstOrNull() ?: RectF(movingDisplay)
}

/**
 * Returns true if the two rectangles intersect, with threshold allowing in-between block to fit in.
 */
private fun intersects(a: RectF, b: RectF): Boolean {
    val overlapX = min(a.right, b.right) - max(a.left, b.left)
    val overlapY = min(a.bottom, b.bottom) - max(a.top, b.top)
    return overlapX > INTERSECT_THRESHOLD && overlapY > INTERSECT_THRESHOLD
}

// Use a small threshold here because DisplayTopology forces a 1px overlap between parent and child
// displays. This is cumulative for left + right or top + bottom, so 2dp is required
private const val INTERSECT_THRESHOLD = 2.1f
