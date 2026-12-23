package com.justnpcx.starveil.feature.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LogsUiState(
    val lines: List<AppLogLine> = emptyList(),
    /** null = show every level. */
    val levelFilter: AppLogLevel? = null,
    /** Case-insensitive substring filter over the message. */
    val query: String = "",
    /** How many lines have arrived, before any filtering. */
    val totalLines: Int = 0,
    /** The first read has not answered yet: show the static skeleton. */
    val loading: Boolean = true,
    /** The last read failed: show the inline bar; cached lines stay. */
    val error: Boolean = false,
    /** A re-read is in flight over an existing cache: show the top line. */
    val refreshing: Boolean = false,
) {
    /** Nothing has arrived at all (and the read is not loading or failed). */
    val isEmpty: Boolean get() = !loading && !error && totalLines == 0

    /** Lines have arrived, but the current filter hides every one. */
    val hasNoMatches: Boolean get() = !loading && totalLines > 0 && lines.isEmpty()
}

/** What the last read of the stream produced, kept so a refresh can keep it. */
private data class SourceState(
    val lines: List<AppLogLine>? = null,
    val loading: Boolean = true,
    val error: Boolean = false,
)

/**
 * The log viewer's state. It reads [LogStream] — the narrow port — so this
 * module never touches the kernel.
 */
@HiltViewModel
class LogsViewModel @Inject constructor(
    private val logStream: LogStream,
) : ViewModel() {

    private val filter = MutableStateFlow<AppLogLevel?>(null)
    private val query = MutableStateFlow("")
    private val source = MutableStateFlow(SourceState())
    private val refreshing = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            reload.collectLatest {
                val cached = source.value.lines
                refreshing.value = cached != null
                source.update { it.copy(loading = cached == null, error = false) }
                try {
                    logStream.lines.collect { lines ->
                        source.value = SourceState(lines = lines, loading = false, error = false)
                        refreshing.value = false
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep whatever cache we had; the screen shows the inline
                    // bar over it (or alone when there is no cache).
                    source.update { it.copy(loading = false, error = true) }
                    refreshing.value = false
                }
            }
        }
    }

    val uiState: StateFlow<LogsUiState> = combine(source, filter, query, refreshing) {
            src, level, q, busy ->
        val all = src.lines.orEmpty()
        val needle = q.trim()
        LogsUiState(
            // Newest first: a log viewer is read from the bottom.
            lines = all.asReversed()
                .filter { level == null || it.level == level }
                .filter { needle.isEmpty() || it.message.contains(needle, ignoreCase = true) },
            levelFilter = level,
            query = q,
            totalLines = all.size,
            loading = src.loading,
            error = src.error,
            refreshing = busy && src.lines != null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LogsUiState(),
    )

    /** Re-read the stream; with a cache the list stays and the top line runs. */
    fun refresh() {
        reload.update { it + 1 }
    }

    /** Tapping the active level clears it, so one control covers "all". */
    fun toggleLevel(level: AppLogLevel) {
        filter.value = if (filter.value == level) null else level
    }

    fun setQuery(value: String) {
        query.value = value
    }

    /** The no-match action: back to every line. */
    fun clearFilters() {
        filter.value = null
        query.value = ""
    }
}
