package io.groovin.expandablebox

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Expansion values are read on demand so content that doesn't use [progress] doesn't
 * subscribe to every animation frame. Live scopes compare by state and geometry rather
 * than their changing values. [copy] creates a snapshot of the current values.
 */
@Stable
class ExpandableBoxScope private constructor(
    private val snapshot: Values?,
    private val state: ExpandableBoxState?,
    private val geometry: ExpansionProgressAnchors?,
    private val innerBoxScope: BoxScope
) : BoxScope {
    constructor(
        progress: Float,
        progressState: ExpandableBoxStateValue,
        completedState: ExpandableBoxStateValue,
        innerBoxScope: BoxScope
    ) : this(Values(progress, progressState, completedState), null, null, innerBoxScope)

    internal constructor(
        state: ExpandableBoxState,
        geometry: ExpansionProgressAnchors,
        innerBoxScope: BoxScope
    ) : this(null, state, geometry, innerBoxScope)

    // Capture current geometry directly: initial composition and resized content must
    // not wait for the swipeable modifier's anchor synchronization effect.
    private val liveProgress = if (state != null && geometry != null) {
        derivedStateOf(structuralEqualityPolicy()) { geometry.progressAt(state.correctedOffset) }
    } else null
    private val livePhase = if (state != null && geometry != null) {
        derivedStateOf(structuralEqualityPolicy()) { geometry.stateAt(state.correctedOffset) }
    } else null

    val progress: Float get() = snapshot?.progress ?: liveProgress!!.value
    val progressState: ExpandableBoxStateValue get() = snapshot?.progressState ?: livePhase!!.value
    val completedState: ExpandableBoxStateValue get() = snapshot?.completedState ?: state!!.completedValue

    // Preserve the former data class's constructor, destructuring and copy API.
    operator fun component1(): Float = progress
    operator fun component2(): ExpandableBoxStateValue = progressState
    operator fun component3(): ExpandableBoxStateValue = completedState

    fun copy(
        progress: Float = this.progress,
        progressState: ExpandableBoxStateValue = this.progressState,
        completedState: ExpandableBoxStateValue = this.completedState,
        innerBoxScope: BoxScope = this.innerBoxScope
    ): ExpandableBoxScope = ExpandableBoxScope(progress, progressState, completedState, innerBoxScope)

    // Live scopes compare by state identity, keeping equality stable as the animation advances.
    override fun equals(other: Any?): Boolean = this === other ||
        (other is ExpandableBoxScope && snapshot == other.snapshot &&
            state === other.state && geometry == other.geometry && innerBoxScope == other.innerBoxScope)

    override fun hashCode(): Int {
        var result = snapshot?.hashCode() ?: System.identityHashCode(state)
        if (state != null) result = 31 * result + geometry.hashCode()
        result = 31 * result + innerBoxScope.hashCode()
        return result
    }

    override fun toString(): String =
        "ExpandableBoxScope(progress=$progress, progressState=$progressState, " +
            "completedState=$completedState, innerBoxScope=$innerBoxScope)"

    @Stable
    override fun Modifier.align(alignment: Alignment): Modifier = with(innerBoxScope) {
        this@align.align(alignment)
    }

    @Stable
    override fun Modifier.matchParentSize(): Modifier = with(innerBoxScope) {
        this@matchParentSize.matchParentSize()
    }

    private data class Values(
        val progress: Float,
        val progressState: ExpandableBoxStateValue,
        val completedState: ExpandableBoxStateValue
    )
}
