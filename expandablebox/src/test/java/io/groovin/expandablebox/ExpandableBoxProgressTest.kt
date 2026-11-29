package io.groovin.expandablebox

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ExpandableBoxProgressTest {
    @Test
    fun phasesAndFractionsPreserveTwoAndThreeAnchorBehavior() {
        val three = ExpansionProgressAnchors(100f, 300f, 600f)
        assertEquals(ExpandableBoxStateValue.Fold, three.stateAt(100f))
        assertEquals(ExpandableBoxStateValue.Folding, three.stateAt(200f))
        assertEquals(ExpandableBoxStateValue.HalfExpand, three.stateAt(300f))
        assertEquals(ExpandableBoxStateValue.Expanding, three.stateAt(450f))
        assertEquals(ExpandableBoxStateValue.Expand, three.stateAt(600f))
        assertEquals(2f / 3f, three.progressAt(200f), 0.0001f)
        assertEquals(0f, three.progressAt(300f), 0f)
        assertEquals(0.5f, three.progressAt(450f), 0f)

        val two = ExpansionProgressAnchors(100f, 100f, 600f)
        assertEquals(ExpandableBoxStateValue.Fold, two.stateAt(100f))
        assertEquals(ExpandableBoxStateValue.Expanding, two.stateAt(350f))
        assertEquals(0.5f, two.progressAt(350f), 0f)
    }

    @Test
    fun zeroAndCoincidentHeightsKeepFiniteFractions() {
        val zeroFold = ExpansionProgressAnchors(0f, 0f, 600f)
        assertEquals(1f, zeroFold.progressAt(0f), 0f)
        assertEquals(0.5f, zeroFold.progressAt(300f), 0f)
        val coincident = ExpansionProgressAnchors(100f, 600f, 600f)
        assertEquals(ExpandableBoxStateValue.HalfExpand, coincident.stateAt(600f))
        assertEquals(1f, coincident.progressAt(600f), 0f)
        val allEqual = ExpansionProgressAnchors(100f, 100f, 100f)
        assertEquals(ExpandableBoxStateValue.Fold, allEqual.stateAt(100f))
        assertEquals(1f, allEqual.progressAt(100f), 0f)
    }

    @Test
    fun phaseOnlyReaderIsNotInvalidatedByEveryDragDelta() {
        val state = initializedState()
        state.performDrag(50f) // Folding
        Snapshot.sendApplyNotifications()
        observeInvalidations({ state.progressValue }) { invalidations ->
            state.performDrag(25f) // Still Folding
            Snapshot.sendApplyNotifications()
            assertEquals(0, invalidations())
            state.performDrag(125f) // HalfExpand, immediately visible without composition
            assertEquals(ExpandableBoxStateValue.HalfExpand, state.progressValue)
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations())
        }
    }

    @Test
    fun scopeConstructionDoesNotSubscribeToAnimationButProgressGetterDoes() {
        val state = initializedState()
        state.performDrag(50f)
        Snapshot.sendApplyNotifications()
        lateinit var scope: ExpandableBoxScope
        observeInvalidations({ scope = ExpandableBoxScope(state, state.progressAnchors!!, TestBoxScope) }) { invalidations ->
            val oldHash = scope.hashCode()
            val snapshot = scope.copy()
            state.performDrag(25f)
            Snapshot.sendApplyNotifications()
            assertEquals(0, invalidations())
            assertEquals(oldHash, scope.hashCode())
            assertNotEquals(snapshot.progress, scope.progress)
            assertEquals(snapshot.progress, snapshot.component1(), 0f)
        }
        observeInvalidations({ scope.progress }) { invalidations ->
            state.performDrag(25f)
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations())
        }
    }

    @Test
    fun changingHeightsUpdatesPhaseWithoutWritingItFromComposition() {
        val state = initializedState()
        state.performDrag(150f)
        assertEquals(ExpandableBoxStateValue.Folding, state.progressValue)
        state.progressAnchors = ExpansionProgressAnchors(100f, 200f, 600f)
        assertEquals(ExpandableBoxStateValue.Expanding, state.progressValue)
        assertEquals(0.125f, state.progressAnchors!!.progressAt(state.correctedOffset), 0f)
    }

    @Test
    fun scopeUsesCurrentGeometryBeforeAnchorSynchronization() {
        val state = ExpandableBoxState(ExpandableBoxStateValue.HalfExpand)
        state.ensureInit(mapOf(300f to ExpandableBoxStateValue.HalfExpand))
        val scope = ExpandableBoxScope(state, ExpansionProgressAnchors(100f, 300f, 600f), TestBoxScope)
        assertEquals(ExpandableBoxStateValue.HalfExpand, scope.progressState)
        assertEquals(0f, scope.progress, 0f)
        val resized = ExpandableBoxScope(state, ExpansionProgressAnchors(100f, 200f, 600f), TestBoxScope)
        assertEquals(ExpandableBoxStateValue.Expanding, resized.progressState)
        assertEquals(0.25f, resized.progress, 0f)
    }

    private fun initializedState() = ExpandableBoxState(ExpandableBoxStateValue.Fold).apply {
        progressAnchors = ExpansionProgressAnchors(100f, 300f, 600f)
        ensureInit(mapOf(100f to ExpandableBoxStateValue.Fold, 600f to ExpandableBoxStateValue.Expand))
    }

    private fun observeInvalidations(read: () -> Unit, verify: (() -> Int) -> Unit) {
        var count = 0
        val observer = SnapshotStateObserver { it() }
        observer.start()
        try {
            observer.observeReads(Any(), { count++ }, read)
            verify { count }
        } finally {
            observer.stop()
            observer.clear()
        }
    }

    private object TestBoxScope : BoxScope {
        override fun Modifier.align(alignment: Alignment): Modifier = this
        override fun Modifier.matchParentSize(): Modifier = this
    }
}
