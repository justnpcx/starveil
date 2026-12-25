package com.justnpcx.starveil.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.geo.DnsEntry
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * E1: the raw ring plus the clock the views filter against. The 1-hour window
 * is applied in [dnsQueries] so the conclusion bar, every view and the
 * expanded statistics all read the same slice.
 */
data class DnsLogUiState(
    val entries: List<DnsEntry> = emptyList(),
    val nowMs: Long = 0L,
)

/**
 * The per-query DNS log.
 *
 * It reads the same ring the aggregate row reads, so the two can never
 * disagree about how many samples there are. A slow tick keeps an open screen
 * current without making every lookup on the DNS path wake the UI.
 */
@HiltViewModel
class DnsLogViewModel internal constructor(
    private val metrics: DnsMetrics,
    private val clock: () -> Long,
    private val autoTick: Boolean,
) : ViewModel() {

    @Inject
    constructor(metrics: DnsMetrics) : this(metrics, { System.currentTimeMillis() }, true)

    private val _state = MutableStateFlow(DnsLogUiState())
    val state: StateFlow<DnsLogUiState> = _state.asStateFlow()

    init {
        if (autoTick) {
            viewModelScope.launch {
                while (isActive) {
                    refresh()
                    delay(TICK_MS)
                }
            }
        } else {
            refresh()
        }
    }

    fun refresh() {
        _state.value = DnsLogUiState(
            entries = metrics.recentEntries(),
            nowMs = clock(),
        )
    }

    fun clear() {
        metrics.clear()
        refresh()
    }

    private companion object {
        const val TICK_MS = 2_000L
    }
}
