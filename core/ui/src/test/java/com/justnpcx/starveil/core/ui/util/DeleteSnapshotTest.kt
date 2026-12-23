package com.justnpcx.starveil.core.ui.util

import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTarget
import com.justnpcx.starveil.core.model.SceneTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** G1: undo puts the snapshot back at its original index and wins over edits. */
class DeleteSnapshotTest {

    private fun scene(id: Long, name: String, target: SceneTarget? = null) = Scene(
        id = id,
        name = name,
        trigger = SceneTrigger.Wifi(),
        preset = RoutePreset.BYPASS_MAINLAND,
        target = target,
    )

    @Test
    fun `a deleted scene returns to its original index`() {
        val a = scene(1, "a")
        val b = scene(2, "b")
        val c = scene(3, "c")
        val restored = DeleteSnapshot.restoreSceneAt(listOf(a, c), b, 1)
        assertEquals(listOf(1L, 2L, 3L), restored.map { it.id })
    }

    @Test
    fun `a scene edited during the undo window is overwritten by the snapshot`() {
        val snapshot = scene(2, "b", SceneTarget.Node(7))
        val edited = scene(2, "edited", SceneTarget.Node(9))
        val restored = DeleteSnapshot.restoreSceneAt(listOf(scene(1, "a"), edited), snapshot, 1)
        assertEquals(snapshot, restored.first { it.id == 2L })
    }

    @Test
    fun `a scene restored after the list shrank lands at the end, not past it`() {
        val snapshot = scene(2, "b")
        val restored = DeleteSnapshot.restoreSceneAt(emptyList(), snapshot, 5)
        assertEquals(listOf(2L), restored.map { it.id })
    }

    @Test
    fun `app routes snapshot wins over a later edit and drops new routes to the node`() {
        val current = mapOf(
            "com.a" to AppRoute.Direct,
            "com.b" to AppRoute.Node(7),
            "com.c" to AppRoute.Node(7),
            "com.d" to AppRoute.Node(8),
        )
        val snapshot = mapOf("com.a" to AppRoute.Node(7))
        val restored = DeleteSnapshot.restoreAppRoutes(current, snapshot, nodeId = 7)
        assertEquals(AppRoute.Node(7), restored["com.a"])
        assertEquals(null, restored["com.b"])
        assertEquals(null, restored["com.c"])
        assertEquals(AppRoute.Node(8), restored["com.d"])
    }

    @Test
    fun `a new scene pointing at the deleted node loses the dangling target`() {
        val kept = scene(1, "kept", SceneTarget.Node(7))
        val newer = scene(2, "newer", SceneTarget.Node(7))
        val out = DeleteSnapshot.clearUnsnapshottedSceneTargets(
            listOf(kept, newer),
            snapshotIds = setOf(1L),
            nodeId = 7L,
        )
        assertEquals(SceneTarget.Node(7), out.first { it.id == 1L }.target)
        assertNull(out.first { it.id == 2L }.target)
    }
}
