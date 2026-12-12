package com.justnpcx.starveil.feature.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.SiteLock
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One lock, and whether the node it names is still in the library. */
data class SiteLockRow(
    val lock: SiteLock,
    /** False when the node is gone: the lock is failing closed and the row says so. */
    val available: Boolean,
)

data class SiteLockUi(
    val rows: List<SiteLockRow> = emptyList(),
    /** Every node, for the picker. */
    val profiles: List<Profile> = emptyList(),
)

/**
 * The site locks, and the nodes a new one can point at.
 *
 * Availability is decided by the same three facts the resolver uses — name,
 * address, port — but computed here rather than through the resolver: the
 * resolver's answer is a tag, and this layer only needs "is the node there".
 * The two must agree, so if the matching rule ever changes it changes in both
 * places; the duplication is three comparisons and a comment, not a second
 * algorithm.
 */
@HiltViewModel
class SiteLockViewModel @Inject constructor(
    private val locks: SiteLockRepository,
    profiles: ProfileRepository,
) : ViewModel() {

    val state: StateFlow<SiteLockUi> = combine(
        locks.observeAll(),
        profiles.observeAll(),
    ) { stored, nodes ->
        SiteLockUi(
            rows = stored.map { lock ->
                SiteLockRow(
                    lock = lock,
                    available = nodes.any {
                        it.name == lock.nodeName &&
                            it.server == lock.nodeServer &&
                            it.port == lock.nodePort
                    },
                )
            },
            profiles = nodes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SiteLockUi(),
    )

    fun add(domains: List<String>, node: Profile) {
        val cleaned = domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            locks.add(
                SiteLock(
                    id = 0L,
                    domains = cleaned,
                    nodeName = node.name,
                    nodeServer = node.server,
                    nodePort = node.port,
                ),
            )
        }
    }

    fun remove(id: Long) {
        viewModelScope.launch { locks.remove(id) }
    }
}
