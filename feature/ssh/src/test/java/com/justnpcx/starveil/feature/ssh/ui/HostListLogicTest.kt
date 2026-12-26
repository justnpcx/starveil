package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostListLogicTest {

    private fun host(
        uuid: String,
        name: String,
        address: String = "10.0.0.1",
        username: String = "root",
        groupUuid: String? = null,
        lastConnectedAt: Long? = null,
    ) = SshHostEntity(
        uuid = uuid,
        name = name,
        address = address,
        username = username,
        groupUuid = groupUuid,
        lastConnectedAt = lastConnectedAt,
    )

    private fun group(uuid: String, name: String) = SshGroupEntity(uuid = uuid, name = name)

    @Test
    fun `search matches name address username case-insensitively and dedupes`() {
        val a = host("a", "Prod Box", address = "prod.example.com", username = "deploy")
        val b = host("b", "Staging", address = "stage.example.com", username = "root")
        val dup = host("a", "Prod Box duplicate row", address = "prod.example.com", username = "deploy")
        val all = listOf(a, b, dup)

        assertEquals(listOf("a"), HostListLogic.search(all, "prod").map { it.uuid })
        assertEquals(listOf("a"), HostListLogic.search(all, "DEPLOY").map { it.uuid })
        assertEquals(listOf("b"), HostListLogic.search(all, "stage.example").map { it.uuid })
        assertEquals(listOf("a", "b"), HostListLogic.search(all, "  ").map { it.uuid })
    }

    @Test
    fun `non-blank query returns flat list without groups`() {
        val a = host("a", "Alpha", groupUuid = "g1")
        val b = host("b", "Alpine", groupUuid = "g1")
        val sections = HostListLogic.build(
            hosts = listOf(a, b),
            groups = listOf(group("g1", "Work")),
            query = "alp",
            recentLabel = "Recent",
            ungroupedLabel = "Ungrouped",
        )
        assertEquals(1, sections.size)
        val flat = sections.single() as HostListSection.Flat
        assertEquals(listOf("a", "b"), flat.hosts.map { it.uuid })
    }

    @Test
    fun `empty search result is the dedicated empty section`() {
        val sections = HostListLogic.build(
            hosts = listOf(host("a", "Alpha")),
            groups = emptyList(),
            query = "nope",
            recentLabel = "Recent",
            ungroupedLabel = "Ungrouped",
        )
        assertEquals(listOf(HostListSection.EmptySearch), sections)
    }

    @Test
    fun `recent group copies hosts capped at five and sorted by last connection`() {
        val hosts = (1..7).map { i ->
            host(
                uuid = "h$i",
                name = "Host $i",
                groupUuid = "g1",
                lastConnectedAt = 1000L + i,
            )
        }
        val sections = HostListLogic.build(
            hosts = hosts,
            groups = listOf(group("g1", "Work")),
            query = "",
            recentLabel = "Recent",
            ungroupedLabel = "Ungrouped",
        )
        val recent = sections.first() as HostListSection.Group
        assertTrue(recent.isRecent)
        assertEquals(5, recent.hosts.size)
        assertEquals(listOf("h7", "h6", "h5", "h4", "h3"), recent.hosts.map { it.uuid })

        // The same hosts stay in their own group: recent is a copy, not a move.
        val work = sections.first { it is HostListSection.Group && it.groupUuid == "g1" } as HostListSection.Group
        assertEquals(7, work.hosts.size)
        assertTrue(work.hosts.any { it.uuid == "h7" })
    }

    @Test
    fun `hosts without a connection record never enter the recent group`() {
        val sections = HostListLogic.build(
            hosts = listOf(host("a", "Alpha")),
            groups = emptyList(),
            query = "",
            recentLabel = "Recent",
            ungroupedLabel = "Ungrouped",
        )
        assertTrue(sections.none { it is HostListSection.Group && it.isRecent })
        val ungrouped = sections.single() as HostListSection.Group
        assertTrue(ungrouped.isUngrouped)
        assertEquals(listOf("a"), ungrouped.hosts.map { it.uuid })
    }

    @Test
    fun `groups sort by lowercased name and dangling group refs render ungrouped`() {
        val a = host("a", "A", groupUuid = "g2")
        val b = host("b", "B", groupUuid = "g1")
        val c = host("c", "C", groupUuid = "missing")
        val d = host("d", "D", groupUuid = null)
        val sections = HostListLogic.build(
            hosts = listOf(a, b, c, d),
            groups = listOf(group("g2", "beta"), group("g1", "Alpha"), group("g3", "Empty")),
            query = "",
            recentLabel = "Recent",
            ungroupedLabel = "Ungrouped",
        )
        val labels = sections.map { (it as HostListSection.Group).label }
        assertEquals(listOf("Alpha", "beta", "Empty", "Ungrouped"), labels)

        val alpha = sections[0] as HostListSection.Group
        assertEquals(listOf("b"), alpha.hosts.map { it.uuid })
        val empty = sections[2] as HostListSection.Group
        assertTrue(empty.hosts.isEmpty())
        val ungrouped = sections[3] as HostListSection.Group
        assertEquals(listOf("c", "d"), ungrouped.hosts.map { it.uuid })
    }
}
