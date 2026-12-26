package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import java.util.Locale

/** Pure host-list grouping/filtering rules, kept out of Compose for tests. */
sealed interface HostListSection {
    val hosts: List<SshHostEntity>

    data class Group(
        val key: String,
        /** null for the virtual recent group and the ungrouped group. */
        val groupUuid: String?,
        val label: String,
        val isRecent: Boolean,
        val isUngrouped: Boolean,
        override val hosts: List<SshHostEntity>,
    ) : HostListSection

    data class Flat(override val hosts: List<SshHostEntity>) : HostListSection

    data object EmptySearch : HostListSection {
        override val hosts: List<SshHostEntity> = emptyList()
    }
}

object HostListLogic {
    const val RECENT_LIMIT = 5

    fun matches(host: SshHostEntity, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return host.name.contains(q, ignoreCase = true) ||
            host.address.contains(q, ignoreCase = true) ||
            host.username.contains(q, ignoreCase = true)
    }

    fun search(hosts: List<SshHostEntity>, query: String): List<SshHostEntity> =
        hosts.asSequence()
            .filter { matches(it, query) }
            .distinctBy { it.uuid }
            .toList()

    fun build(
        hosts: List<SshHostEntity>,
        groups: List<SshGroupEntity>,
        query: String,
        recentLabel: String,
        ungroupedLabel: String,
    ): List<HostListSection> {
        val distinctHosts = hosts.distinctBy { it.uuid }
        if (query.isNotBlank()) {
            val found = search(distinctHosts, query)
            return if (found.isEmpty()) {
                listOf(HostListSection.EmptySearch)
            } else {
                listOf(HostListSection.Flat(found))
            }
        }
        val sections = ArrayList<HostListSection>()
        val recent = distinctHosts
            .filter { it.lastConnectedAt != null }
            .sortedWith(
                compareByDescending<SshHostEntity> { it.lastConnectedAt }
                    .thenBy { it.uuid },
            )
            .take(RECENT_LIMIT)
        if (recent.isNotEmpty()) {
            sections.add(
                HostListSection.Group(
                    key = "recent",
                    groupUuid = null,
                    label = recentLabel,
                    isRecent = true,
                    isUngrouped = false,
                    hosts = recent,
                ),
            )
        }
        val groupUuids = groups.map { it.uuid }.toSet()
        val sortedGroups = groups.sortedWith(
            compareBy<SshGroupEntity> { it.name.lowercase(Locale.ROOT) }.thenBy { it.uuid },
        )
        for (group in sortedGroups) {
            val members = distinctHosts.filter { it.groupUuid == group.uuid }
            sections.add(
                HostListSection.Group(
                    key = "group:${group.uuid}",
                    groupUuid = group.uuid,
                    label = group.name,
                    isRecent = false,
                    isUngrouped = false,
                    hosts = members,
                ),
            )
        }
        // Ungrouped: null group_uuid or a dangling ref (group missing/tombstoned).
        val ungrouped = distinctHosts.filter {
            it.groupUuid == null || it.groupUuid !in groupUuids
        }
        if (ungrouped.isNotEmpty()) {
            sections.add(
                HostListSection.Group(
                    key = "ungrouped",
                    groupUuid = null,
                    label = ungroupedLabel,
                    isRecent = false,
                    isUngrouped = true,
                    hosts = ungrouped,
                ),
            )
        }
        return sections
    }
}
