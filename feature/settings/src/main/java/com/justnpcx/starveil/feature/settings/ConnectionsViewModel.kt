package com.justnpcx.starveil.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.kernel.ConnectionLog
import com.justnpcx.starveil.core.model.ConnectionDetail
import com.justnpcx.starveil.core.model.displayName
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The three filters the table offers, and whether history is shown. */
data class ConnectionsFilters(
    /** True = only rows that are still open. The default. */
    val onlyActive: Boolean = true,
    /** Package name, or null for every app. */
    val app: String? = null,
    /** Outbound tag, or null for every node. */
    val node: String? = null,
    /** The kernel's rule text, or null for every rule. */
    val rule: String? = null,
) {
    val any: Boolean get() = app != null || node != null || rule != null
}

data class ConnectionsUiState(
    /** Already filtered, in the kernel log's order (open first). */
    val rows: List<ConnectionDetail> = emptyList(),
    /** Everything the ring holds, for the empty-state wording. */
    val total: Int = 0,
    val filters: ConnectionsFilters = ConnectionsFilters(),
    /** Distinct values in the ring, for the filter menus. */
    val apps: List<String> = emptyList(),
    val nodes: List<String> = emptyList(),
    val rules: List<String> = emptyList(),
    /** A clock, so an open row's duration ticks without the kernel reporting. */
    val nowMs: Long = 0L,
    /** Human name for a tag, when one can be resolved with certainty. */
    val nodeNameByTag: Map<String, String> = emptyMap(),
    /** The first read has not answered yet: show the static skeleton. */
    val loading: Boolean = true,
    /** The last read failed: show the inline bar; cached rows stay. */
    val error: Boolean = false,
    /** A re-read is in flight over an existing cache: show the top line. */
    val refreshing: Boolean = false,
)

/** What the last read of the connection log produced, kept for refreshes. */
private data class SourceState(
    val rows: List<ConnectionDetail>? = null,
    val loading: Boolean = true,
    val error: Boolean = false,
)

/**
 * The live connection table.
 *
 * Everything here is folded from the kernel's own events — nothing is inferred
 * from the configured rules. The only extra is the node's display name, which
 * the kernel does not carry; it is resolved for the single-node tag and left
 * as the raw tag when that would be a guess.
 */
@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    log: ConnectionLog,
    profiles: ProfileRepository,
    preferences: PreferencesRepository,
    private val closer: ConnectionCloser,
) : ViewModel() {

    /**
     * A close that the kernel refused.
     *
     * An event rather than state: the failure is about one tap, and a sticky
     * flag would make the Snackbar reappear on the next visit for a connection
     * that no longer exists.
     */
    private val _closeFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val closeFailed: kotlinx.coroutines.flow.SharedFlow<Unit> = _closeFailed

    private val filters = MutableStateFlow(ConnectionsFilters())
    private val now = MutableStateFlow(System.currentTimeMillis())
    private val nodeNameByTag = MutableStateFlow<Map<String, String>>(emptyMap())
    private val source = MutableStateFlow(SourceState())
    private val refreshing = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)

    init {
        // The source read, with its cache: the first read shows the skeleton;
        // a refresh keeps the rows and runs the thin top line (S1).
        viewModelScope.launch {
            reload.collectLatest {
                val cached = source.value.rows
                refreshing.value = cached != null
                source.update { it.copy(loading = cached == null, error = false) }
                try {
                    log.connections.collect { rows ->
                        source.value = SourceState(rows = rows, loading = false, error = false)
                        refreshing.value = false
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    source.update { it.copy(loading = false, error = true) }
                    refreshing.value = false
                }
            }
        }
        // One tick a second, only while the screen is in front of someone: the
        // duration of an open row is the only thing that needs a clock, and a
        // kernel that reports no update for an idle keep-alive would otherwise
        // leave it frozen.
        viewModelScope.launch {
            while (isActive) {
                now.value = System.currentTimeMillis()
                delay(TICK_MS)
            }
        }
        // "proxy" is the tag a single-node config gives its node, so it can be
        // resolved with certainty; "proxy-<n>" is an index into whatever list
        // the config was built from, which the app does not keep. Rather than
        // guess, those rows show the raw tag.
        viewModelScope.launch {
            combine(
                profiles.observeAll(),
                preferences.selectedProfileId,
            ) { all, selectedId ->
                val selected = all.firstOrNull { it.id == selectedId }
                if (selected != null) mapOf("proxy" to selected.displayName()) else emptyMap()
            }.collect { nodeNameByTag.value = it }
        }
    }

    val uiState: StateFlow<ConnectionsUiState> =
        combine(
            source,
            filters,
            now,
            nodeNameByTag,
            refreshing,
        ) { src, currentFilters, clock, names, busy ->
            // A debug build adds the two rows a device will not produce on
            // demand; the release build's DebugConnections returns nothing.
            val realRows = src.rows.orEmpty()
            val rows = realRows + DebugConnections.extraRows(clock)
            ConnectionsUiState(
                rows = filterRows(rows, currentFilters),
                total = rows.size,
                filters = currentFilters,
                apps = rows.map { it.appPackage }.filter { it.isNotBlank() }.distinct().sorted(),
                nodes = rows.map { it.outbound }.filter { it.isNotBlank() }.distinct().sorted(),
                rules = rows.map { it.rule }.distinct().sorted(),
                nowMs = clock,
                nodeNameByTag = names,
                loading = src.loading,
                error = src.error,
                refreshing = busy && src.rows != null,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ConnectionsUiState(),
        )

    /** Re-read the log; with a cache the table stays and the top line runs. */
    fun refresh() {
        reload.update { it + 1 }
    }

    /**
     * Ends one connection.
     *
     * Nothing is removed here: the kernel answers with a CLOSE event, and the
     * table is folded from those events. Removing the row optimistically would
     * make a refused close look like it worked.
     */
    fun closeConnection(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch {
            if (!closer.close(id)) _closeFailed.emit(Unit)
        }
    }

    /** Ends every connection the kernel is carrying. */
    fun closeAll() {
        viewModelScope.launch {
            if (!closer.closeAll()) _closeFailed.emit(Unit)
        }
    }

    fun setOnlyActive(onlyActive: Boolean) {
        filters.value = filters.value.copy(onlyActive = onlyActive)
    }

    fun setApp(app: String?) {
        filters.value = filters.value.copy(app = app)
    }

    fun setNode(node: String?) {
        filters.value = filters.value.copy(node = node)
    }

    fun setRule(rule: String?) {
        filters.value = filters.value.copy(rule = rule)
    }

    /** The no-match action: every filter off, history included. */
    fun clearFilters() {
        filters.value = ConnectionsFilters(onlyActive = false)
    }

    internal companion object {
        const val TICK_MS = 1_000L

        /**
         * Pure so the "the filters intersect" rule can be tested without a
         * kernel: a row must satisfy every filter that is set, not any of them.
         */
        fun filterRows(
            rows: List<ConnectionDetail>,
            filters: ConnectionsFilters,
        ): List<ConnectionDetail> = rows.filter { row ->
            (!filters.onlyActive || row.open) &&
                (filters.app == null || row.appPackage == filters.app) &&
                (filters.node == null || row.outbound == filters.node) &&
                (filters.rule == null || row.rule == filters.rule)
        }
    }
}
