package com.justnpcx.starveil.core.ui.util

import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.Scene

/**
 * G1: the pure half of "undo restores the snapshot, even when the world moved".
 *
 * The view models own the reads and writes; these functions decide what the
 * restored value is, so the rules — original index, snapshot wins over a later
 * edit, references to a deleted node are not left dangling — can be tested
 * without a database.
 */
object DeleteSnapshot {

    /**
     * Put [snapshot] back at [index], replacing any row with the same id.
     *
     * A scene added while the undo window was open keeps its place; a scene
     * whose id matches the snapshot is overwritten by the snapshot (even if it
     * was edited or moved), because the user asked to undo the delete and the
     * snapshot is the state they were looking at.
     */
    fun restoreSceneAt(scenes: List<Scene>, snapshot: Scene, index: Int): List<Scene> {
        val out = scenes.toMutableList()
        val existing = out.indexOfFirst { it.id == snapshot.id }
        if (existing >= 0) {
            out[existing] = snapshot
        } else {
            out.add(index.coerceIn(0, out.size), snapshot)
        }
        return out
    }

    /**
     * Restore the app-route entries captured for a deleted node.
     *
     * Every package that pointed at the node is put back to its snapshot value,
     * and a route added to the deleted node during the window is removed rather
     * than left pointing at an id that is about to come back with different
     * semantics. Unrelated packages are untouched.
     */
    fun restoreAppRoutes(
        current: Map<String, AppRoute>,
        snapshot: Map<String, AppRoute>,
        nodeId: Long,
    ): Map<String, AppRoute> {
        val out = current.toMutableMap()
        out.keys.removeAll { key ->
            key in snapshot || (out[key] as? AppRoute.Node)?.profileId == nodeId
        }
        out.putAll(snapshot)
        return out
    }

    /** Clear scene targets that point at [nodeId] but were not in the snapshot. */
    fun clearUnsnapshottedSceneTargets(
        scenes: List<Scene>,
        snapshotIds: Set<Long>,
        nodeId: Long,
    ): List<Scene> = scenes.map { scene ->
        val target = scene.target as? com.justnpcx.starveil.core.model.SceneTarget.Node
        if (scene.id !in snapshotIds && target?.profileId == nodeId) {
            scene.copy(target = null)
        } else {
            scene
        }
    }
}
