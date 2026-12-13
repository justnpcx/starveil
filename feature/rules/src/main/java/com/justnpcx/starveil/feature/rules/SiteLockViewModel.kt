package com.justnpcx.starveil.feature.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.policy.PolicyReapplier
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.SiteLock
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** A lock edit is being written and the tunnel rebuilt. */
    val applying: Boolean = false,
)

/**
 * The site locks, and the nodes a new one can point at.
 *
 * Availability is decided by the same rule the resolver uses — endpoint
 * first, name only to break a tie — but computed here rather than through the
 * resolver: the resolver's answer is a tag, and this layer only needs "is the
 * node there". The two must agree, so if the matching rule ever changes it
 * changes in both places; the duplication is a few comparisons and a comment,
 * not a second algorithm.
 */
@HiltViewModel
class SiteLockViewModel @Inject constructor(
    private val locks: SiteLockRepository,
    profiles: ProfileRepository,
    private val reapplier: PolicyReapplier,
) : ViewModel() {

    /** True while a write is being applied to a running tunnel. */
    private val applying = MutableStateFlow(false)

    val state: StateFlow<SiteLockUi> = combine(
        locks.observeAll(),
        profiles.observeAll(),
        applying,
    ) { stored, nodes, busy ->
        SiteLockUi(
            rows = stored.map { lock ->
                SiteLockRow(
                    lock = lock,
                    available = isAvailable(lock, nodes),
                )
            },
            profiles = nodes,
            applying = busy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SiteLockUi(),
    )

    /** Mirrors [com.justnpcx.starveil.core.kernel.config.SiteLockResolver.match]. */
    private fun isAvailable(lock: SiteLock, nodes: List<Profile>): Boolean {
        val byEndpoint = nodes.filter {
            it.server == lock.nodeServer && it.port == lock.nodePort
        }
        return when (byEndpoint.size) {
            0 -> false
            1 -> true
            else -> byEndpoint.count { it.name == lock.nodeName } == 1
        }
    }

    fun add(domains: List<String>, node: Profile) {
        val cleaned = domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            applying.value = true
            try {
                locks.add(
                    SiteLock(
                        id = 0L,
                        domains = cleaned,
                        nodeName = node.name,
                        nodeServer = node.server,
                        nodePort = node.port,
                    ),
                )
                // The running config was built before this row existed. Rebuild
                // now rather than telling the user to reconnect: a lock that
                // only takes effect on the next connect is a lock that is off
                // while the tunnel it is meant to constrain is on.
                reapplier.reapply()
            } finally {
                applying.value = false
            }
        }
    }

    /** Replaces a lock's domains and node, keeping its place in the list. */
    fun update(id: Long, domains: List<String>, node: Profile) {
        val cleaned = domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            applying.value = true
            try {
                locks.update(
                    id,
                    SiteLock(
                        id = id,
                        domains = cleaned,
                        nodeName = node.name,
                        nodeServer = node.server,
                        nodePort = node.port,
                    ),
                )
                reapplier.reapply()
            } finally {
                applying.value = false
            }
        }
    }

    fun remove(id: Long) {
        viewModelScope.launch {
            applying.value = true
            try {
                locks.remove(id)
                // Removing a lock also changes routing: the site must stop
                // being pinned to the old node now, not after a reconnect.
                reapplier.reapply()
            } finally {
                applying.value = false
            }
        }
    }
}
