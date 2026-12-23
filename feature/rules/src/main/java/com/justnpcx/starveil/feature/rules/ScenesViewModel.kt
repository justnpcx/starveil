package com.justnpcx.starveil.feature.rules

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import com.justnpcx.starveil.core.ui.util.DeleteSnapshot
import com.justnpcx.starveil.core.ui.util.RestoreEvent
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** P1: a local write failed; the bar offers the sentence and the retry. */
data class ScenesError(
    @StringRes val messageRes: Int,
    val retry: () -> Unit,
)

data class ScenesUiState(
    val scenes: List<Scene> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    val groups: List<ProxyGroup> = emptyList(),
    /** The scene that matched last, or 0 when none has. */
    val activeSceneId: Long = 0L,
    /**
     * When that scene last rebuilt the tunnel, or 0 when it matched without
     * changing anything. The badge can then say "active" honestly and add a
     * time only when there is one.
     */
    val activeAppliedAtMs: Long = 0L,
    /** The first read has not answered yet: show the static skeleton. */
    val loading: Boolean = true,
) {
    val isEmpty: Boolean get() = !loading && scenes.isEmpty()
}

/**
 * The scene list.
 *
 * Everything is stored, nothing is held: the list is small, it is edited rarely,
 * and keeping a copy here would only give it a second place to drift.
 */
@HiltViewModel
class ScenesViewModel @Inject constructor(
    private val preferences: PreferencesRepository,
    profiles: ProfileRepository,
    groups: GroupRepository,
    private val applyState: com.justnpcx.starveil.core.data.scene.SceneApplyState,
    private val undo: UndoBus,
) : ViewModel() {

    /** A1: the scene an undo just restored, for focus return. */
    private val _restoredEvent = MutableStateFlow<RestoreEvent?>(null)
    val restoredEvent: StateFlow<RestoreEvent?> = _restoredEvent.asStateFlow()
    private var restoreSeq = 0


    // Not a flow on the controller: it is a plain fact written from a service.
    // Two seconds is enough for a badge that changes when a network changes.
    private data class Applied(val sceneId: Long, val atMs: Long)
    private val activeScene = kotlinx.coroutines.flow.MutableStateFlow(Applied(0L, 0L))

    private val error = MutableStateFlow<ScenesError?>(null)
    val lastError: StateFlow<ScenesError?> = error.asStateFlow()
    private var retryAction: (() -> Unit)? = null

    private fun setError(action: () -> Unit) {
        retryAction = action
        error.value = ScenesError(R.string.scenes_error, action)
    }

    private fun clearError() {
        error.value = null
        retryAction = null
    }

    fun retryFailed() {
        val action = retryAction ?: return
        error.value = null
        action()
    }

    private suspend fun writeScenes(scenes: List<Scene>, onFailure: () -> Unit): Boolean =
        runCatching { preferences.setScenes(scenes) }.fold(
            onSuccess = { clearError(); true },
            onFailure = { setError(onFailure); false },
        )

    init {
        viewModelScope.launch {
            while (true) {
                activeScene.value = Applied(applyState.lastSceneId, applyState.lastAppliedAtMs)
                kotlinx.coroutines.delay(2_000)
            }
        }
    }

    val uiState: StateFlow<ScenesUiState> = combine(
        preferences.scenes,
        profiles.observeAll(),
        groups.observeAll(),
        activeScene,
    ) { scenes, nodes, groups, active ->
        ScenesUiState(
            scenes = scenes,
            profiles = nodes,
            groups = groups,
            activeSceneId = active.sceneId,
            activeAppliedAtMs = active.atMs,
            loading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ScenesUiState(),
    )

    /**
     * Adds a scene, or replaces the one with the same id.
     *
     * New scenes go last: order is priority, and appending is the least
     * surprising place for something the user just created.
     */
    fun save(scene: Scene) {
        viewModelScope.launch {
            val current = uiState.value.scenes
            val existing = current.indexOfFirst { it.id == scene.id }
            val updated = if (existing >= 0) {
                current.toMutableList().also { it[existing] = scene }
            } else {
                current + scene
            }
            writeScenes(updated) { save(scene) }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            writeScenes(uiState.value.scenes.filterNot { it.id == id }) { delete(id) }
        }
    }

    /**
     * G1: hard delete + snapshot of the scene and its index, with undo.
     *
     * Restoring puts the scene back at its original index with the same id and
     * target. If it was edited during the window the snapshot wins and the bar
     * says the references were restored.
     */
    fun deleteWithUndo(scene: Scene) {
        viewModelScope.launch {
            val current = preferences.scenes.first()
            val index = current.indexOfFirst { it.id == scene.id }
            val snapshot = current.getOrNull(index) ?: scene
            if (!writeScenes(current.filterNot { it.id == scene.id }) { deleteWithUndo(scene) }) {
                return@launch
            }
            undo.show(R.string.scenes_deleted, listOf(snapshot.name)) {
                fun restore() {
                    viewModelScope.launch {
                        val now = preferences.scenes.first()
                        val existing = now.indexOfFirst { it.id == snapshot.id }
                        val changed = existing >= 0 && now[existing] != snapshot
                        val restored = DeleteSnapshot.restoreSceneAt(
                            now,
                            snapshot,
                            if (index >= 0) index else now.size,
                        )
                        if (writeScenes(restored) { restore() }) {
                            if (changed) undo.showInfo(com.justnpcx.starveil.core.ui.R.string.core_undo_restored)
                            _restoredEvent.value = RestoreEvent(snapshot.id, ++restoreSeq)
                        }
                    }
                }
                restore()
            }
        }
    }

    /** Moves a scene up or down; the order is the priority. */
    fun move(id: Long, up: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.scenes.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return@launch
            val target = if (up) index - 1 else index + 1
            if (target !in current.indices) return@launch
            val moved = current.removeAt(index)
            current.add(target, moved)
            writeScenes(current) { move(id, up) }
        }
    }
}
