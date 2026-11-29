package io.groovin.expandablebox

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.constrainHeight
import kotlin.math.roundToInt


@Composable
fun ExpandableBox(
    modifier: Modifier = Modifier,
    swipeDirection: ExpandableBoxSwipeDirection = ExpandableBoxSwipeDirection.SwipeUpToExpand,
    expandableBoxState: ExpandableBoxState = rememberExpandableBoxState(initialValue = ExpandableBoxStateValue.Fold),
    foldHeight: Dp,
    halfExpandHeight: Dp = foldHeight,
    expandHeight: Dp = Dp.Unspecified,
    swipeGestureEnabled: Boolean = true,
    nestedScrollEnabled: Boolean = true,
    newAnchorsWithAnimated: Boolean = true,
    content: @Composable ExpandableBoxScope.() -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
    ) {
        val density = LocalDensity.current
        val expandHeightPx = with(density) { if (expandHeight != Dp.Unspecified) expandHeight.toPx() else maxHeight.toPx() }
        val foldHeightPx = with(density) { foldHeight.toPx().coerceAtMost(expandHeightPx) }
        val halfExpandHeightPx = with(density) { halfExpandHeight.toPx().coerceIn(foldHeightPx, expandHeightPx) }
        val progressAnchors = remember(foldHeightPx, halfExpandHeightPx, expandHeightPx) {
            ExpansionProgressAnchors(foldHeightPx, halfExpandHeightPx, expandHeightPx)
        }
        val anchors = if (foldHeight == halfExpandHeight) {
            mapOf(
                foldHeightPx to ExpandableBoxStateValue.Fold,
                expandHeightPx to ExpandableBoxStateValue.Expand
            )
        } else {
            mapOf(
                foldHeightPx to ExpandableBoxStateValue.Fold,
                halfExpandHeightPx to ExpandableBoxStateValue.HalfExpand,
                expandHeightPx to ExpandableBoxStateValue.Expand
            )
        }

        val nestedScrollConnection = remember(nestedScrollEnabled, expandableBoxState) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (!nestedScrollEnabled) return super.onPreScroll(available, source)
                    val delta = available.y
                    return if (delta < 0) {
                        Offset(0f, -expandableBoxState.performDrag(-delta))
                    } else {
                        super.onPreScroll(available, source)
                    }
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (!nestedScrollEnabled) return super.onPostScroll(consumed, available, source)
                    val delta = available.y
                    val progressState = expandableBoxState.progressValue
                    return if (source == NestedScrollSource.UserInput || progressState != ExpandableBoxStateValue.Expand) {
                        Offset(0f, -expandableBoxState.performDrag(-delta))
                    } else {
                        super.onPostScroll(consumed, available, source)
                    }
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!nestedScrollEnabled) return super.onPreFling(available)
                    val progressState = expandableBoxState.progressValue
                    if (progressState != ExpandableBoxStateValue.Expand && progressState != ExpandableBoxStateValue.Fold) {
                        expandableBoxState.performFling(velocity = -available.y)
                        return available
                    } else {
                        return super.onPreFling(available)
                    }
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (!nestedScrollEnabled) return super.onPostFling(consumed, available)
                    expandableBoxState.performFling(velocity = -available.y)
                    return super.onPostFling(consumed, available)
                }
            }
        }
        val isDownDirection = remember(swipeDirection) { swipeDirection == ExpandableBoxSwipeDirection.SwipeUpToExpand }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .expandableBoxSwipeable(
                    state = expandableBoxState,
                    anchors = anchors,
                    progressAnchors = progressAnchors,
                    enabled = swipeGestureEnabled && (foldHeightPx > 0 || expandableBoxState.completedValue != ExpandableBoxStateValue.Fold),
                    orientation = Orientation.Vertical,
                    reverseDirection = isDownDirection,
                    thresholds = { _, _ -> FractionalThreshold(0.7f) },
                    resistance = ExpandableBoxSwipeableDefaults.resistanceConfig(anchors.keys, 0f, 0f), //Prevent moving animation when over swiping
                    newAnchorsWithAnimated = newAnchorsWithAnimated
                )
                .nestedScroll(nestedScrollConnection)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        // Read animated height during measurement, not composition.
                        val height = constraints.constrainHeight(
                            expandableBoxState.correctedOffset.roundToInt().coerceAtLeast(0)
                        )
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = height, maxHeight = height)
                        )
                        layout(placeable.width, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
            ) {
                val scope = remember(expandableBoxState, progressAnchors, this) {
                    ExpandableBoxScope(expandableBoxState, progressAnchors, this)
                }
                scope.content()
            }
        }
    }
}
