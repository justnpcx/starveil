package com.justnpcx.starveil.core.data.repository

import com.justnpcx.starveil.core.data.dao.LatencySampleDao
import com.justnpcx.starveil.core.data.dao.ProfileDao
import com.justnpcx.starveil.core.data.entity.LatencySampleEntity
import com.justnpcx.starveil.core.data.entity.ProfileEntity
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.decideTargetRemap
import com.justnpcx.starveil.core.data.preferences.remapPerAppRoutes
import com.justnpcx.starveil.core.data.preferences.remapScenes
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTarget
import com.justnpcx.starveil.core.model.SceneTrigger
import com.justnpcx.starveil.core.model.VlessSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class AutoIdProfileDao : ProfileDao {
    private val rows = LinkedHashMap<Long, ProfileEntity>()
    private var nextId = 1L

    override fun observeAll(): Flow<List<ProfileEntity>> = flow { emit(rows.values.toList()) }
    override fun observeByGroup(groupId: Long): Flow<List<ProfileEntity>> =
        flow { emit(rows.values.filter { it.groupId == groupId }) }

    override suspend fun getProfileIdsByGroup(groupId: Long): List<Long> =
        rows.values.filter { it.groupId == groupId }.map { it.id }

    override suspend fun getById(id: Long): ProfileEntity? = rows[id]
    override suspend fun getAll(): List<ProfileEntity> = rows.values.toList()

    override suspend fun upsert(entity: ProfileEntity): Long {
        val id = if (entity.id == 0L) nextId++ else entity.id
        rows[id] = entity.copy(id = id)
        return id
    }

    override suspend fun upsertAll(entities: List<ProfileEntity>): List<Long> =
        entities.map { upsert(it) }

    override suspend fun update(entity: ProfileEntity) {
        rows[entity.id] = entity
    }

    override suspend fun delete(entity: ProfileEntity) {
        rows.remove(entity.id)
    }

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        rows[id]?.let { rows[id] = it.copy(favorite = favorite) }
    }

    override suspend fun setCountry(id: Long, country: String) {
        rows[id]?.let { rows[id] = it.copy(country = country) }
    }

    override suspend fun deleteById(id: Long) {
        rows.remove(id)
    }

    override suspend fun deleteByGroup(groupId: Long) {
        rows.entries.removeAll { it.value.groupId == groupId }
    }
}

private class RecordingLatencyDao : LatencySampleDao {
    val rows = mutableListOf<LatencySampleEntity>()
    val remappedPairs = mutableListOf<Pair<Long, Long>>()

    override fun observeAll(): Flow<List<LatencySampleEntity>> = flow {
        emit(rows.sortedBy { it.atMs })
    }

    override suspend fun insert(entity: LatencySampleEntity) {
        rows.removeAll { it.profileId == entity.profileId && it.atMs == entity.atMs }
        rows += entity
    }

    override suspend fun deleteForProfile(profileId: Long) {
        rows.removeAll { it.profileId == profileId }
    }

    override suspend fun trimToCap(profileId: Long, keep: Int) = Unit

    /** Mirrors `UPDATE OR REPLACE`: a conflicting (newId, atMs) row is replaced. */
    override suspend fun remapProfileId(oldId: Long, newId: Long) {
        remappedPairs += oldId to newId
        val moving = rows.filter { it.profileId == oldId }
        rows.removeAll { it.profileId == oldId }
        moving.forEach { sample ->
            rows.removeAll { it.profileId == newId && it.atMs == sample.atMs }
            rows += sample.copy(profileId = newId)
        }
    }
}

/**
 * The stored selection + scenes, updated through the same pure decisions the
 * DataStore implementation uses. Exercises repository + identity mapping +
 * target/scene decision end to end without Android.
 */
private class SelectionState(
    var selectedNodeId: Long = 0L,
    var selectedGroupId: Long = 0L,
    var scenes: List<Scene> = emptyList(),
    var perAppRoutes: Map<String, AppRoute> = emptyMap(),
) {
    val logs = mutableListOf<String>()

    val target: ConnectionTarget
        get() = when {
            selectedGroupId != 0L -> ConnectionTarget.Group(selectedGroupId)
            selectedNodeId != 0L -> ConnectionTarget.Node(selectedNodeId)
            else -> ConnectionTarget.None
        }

    val sink = object : ConnectionTargetRemapSink {
        override suspend fun remapAfterGroupRefresh(
            groupId: Long,
            remapped: Map<Long, Long>,
            vanished: Map<Long, String>,
        ): List<String> {
            val out = mutableListOf<String>()
            decideTargetRemap(
                selectedNodeId = selectedNodeId,
                selectedGroupId = selectedGroupId,
                groupId = groupId,
                remapped = remapped,
                vanished = vanished,
            )?.let { outcome ->
                if (outcome.newNodeId != null) selectedNodeId = outcome.newNodeId
                if (outcome.fallbackToGroupId != null) {
                    selectedGroupId = outcome.fallbackToGroupId
                    selectedNodeId = 0L
                }
                outcome.logLine?.let(out::add)
            }
            val (updated, sceneLogs) = remapScenes(scenes, groupId, remapped, vanished)
            if (sceneLogs.isNotEmpty()) {
                scenes = updated
                out += sceneLogs
            }
            val (updatedPerApp, perAppLogs) = remapPerAppRoutes(perAppRoutes, groupId, remapped, vanished)
            if (perAppLogs.isNotEmpty()) {
                perAppRoutes = updatedPerApp
                out += perAppLogs
            }
            logs += out
            return out
        }
    }
}

class GroupRefreshRemapTest {

    private val dao = AutoIdProfileDao()
    private val latency = RecordingLatencyDao()
    private val selection = SelectionState()
    private val logs = mutableListOf<String>()
    private val repo = RoomProfileRepository(
        dao = dao,
        remapSink = selection.sink,
        remapLog = ConnectionTargetRemapLog { logs += it },
        latencyDao = latency,
    )

    private fun node(
        name: String,
        server: String = "a.example.com",
        port: Int = 443,
        uuid: String = "11111111-1111-1111-1111-111111111111",
        groupId: Long = 7L,
    ) = Profile(
        name = name,
        type = ProfileType.VLESS,
        server = server,
        port = port,
        groupId = groupId,
        settings = VlessSettings(uuid = uuid),
    )

    private suspend fun seed(groupId: Long, profiles: List<Profile>): List<Profile> {
        val ids = repo.upsertAll(profiles.map { it.copy(groupId = groupId) })
        return ids.zip(profiles).map { (id, p) -> p.copy(id = id, groupId = groupId) }
    }

    private fun scene(id: Long, target: SceneTarget?) = Scene(
        id = id,
        name = "scene-$id",
        trigger = SceneTrigger.Mobile,
        preset = RoutePreset.GLOBAL_PROXY,
        target = target,
    )

    @Test
    fun `a selected node survives a refresh by identity and does not fall back to manual`() =
        runBlocking {
            val old = seed(7L, listOf(node("Tokyo"), node("Osaka", server = "b.example.com")))
            val selectedOld = old.first { it.name == "Tokyo" }
            selection.selectedNodeId = selectedOld.id

            // The server reorders the list and every row gets a fresh id.
            repo.replaceGroupProfiles(
                7L,
                listOf(node("Osaka", server = "b.example.com"), node("Tokyo")),
            )

            val after = repo.observeByGroup(7L).first()
            val newTokyo = after.first { it.name == "Tokyo" }
            assertTrue(newTokyo.id != selectedOld.id)
            assertEquals(ConnectionTarget.Node(newTokyo.id), selection.target)
            assertTrue((selectedOld.id to newTokyo.id) in latency.remappedPairs)
            assertTrue(selection.logs.single().contains("target remapped"))
            assertTrue(logs.single().contains("newId=${newTokyo.id}"))
        }

    @Test
    fun `a vanished identity falls back to the group and logs the old key`() = runBlocking {
        val old = seed(7L, listOf(node("Tokyo")))
        val selectedOld = old.single()
        selection.selectedNodeId = selectedOld.id

        repo.replaceGroupProfiles(7L, listOf(node("Seoul", server = "s.example.com")))

        assertEquals(ConnectionTarget.Group(7L), selection.target)
        val line = selection.logs.single()
        assertTrue(line.contains("group=7"))
        assertTrue(line.contains("oldId=${selectedOld.id}"))
        assertTrue(line.contains("oldKey=VLESS|a.example.com|443|Tokyo"))
        assertTrue(line.contains("fallback=group:7"))
        assertEquals(line, logs.single())
        assertTrue(latency.rows.none { it.profileId == selectedOld.id })
    }

    @Test
    fun `a whole-group selection is untouched by a refresh`() = runBlocking {
        val old = seed(7L, listOf(node("Tokyo")))
        selection.selectedGroupId = 7L

        repo.replaceGroupProfiles(7L, listOf(node("Tokyo")))

        assertEquals(ConnectionTarget.Group(7L), selection.target)
        assertNull(selection.logs.firstOrNull())
        assertNull(logs.firstOrNull())
        // The curve still follows the surviving identity even when the whole
        // group is selected.
        val after = repo.observeByGroup(7L).first()
        assertEquals(listOf(old.single().id to after.single().id), latency.remappedPairs)
    }

    @Test
    fun `a selected node in another group is untouched`() = runBlocking {
        val old = seed(7L, listOf(node("Tokyo")))
        val other = seed(8L, listOf(node("Osaka", server = "b.example.com", groupId = 8L)))
        selection.selectedNodeId = other.single().id

        repo.replaceGroupProfiles(7L, listOf(node("Seoul", server = "s.example.com")))

        assertEquals(ConnectionTarget.Node(other.single().id), selection.target)
        assertTrue(selection.logs.isEmpty())
        assertNotNull(old)
    }

    @Test
    fun `repeated node keys are disambiguated by the settings digest`() = runBlocking {
        val old = seed(
            7L,
            listOf(
                node("Tokyo", uuid = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                node("Tokyo", uuid = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
            ),
        )
        val oldB = old.first {
            (it.settings as VlessSettings).uuid == "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        }
        selection.selectedNodeId = oldB.id

        repo.replaceGroupProfiles(
            7L,
            listOf(
                node("Tokyo", uuid = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
                node("Tokyo", uuid = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            ),
        )

        val after = repo.observeByGroup(7L).first()
        val newB = after.first {
            (it.settings as VlessSettings).uuid == "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        }
        assertEquals(ConnectionTarget.Node(newB.id), selection.target)
        assertTrue((oldB.id to newB.id) in latency.remappedPairs)
        assertTrue(selection.logs.single().contains("newId=${newB.id}"))
    }

    @Test
    fun `scene node targets are remapped and vanished ones cleared with a log`() = runBlocking {
        val old = seed(
            7L,
            listOf(node("Tokyo"), node("Osaka", server = "b.example.com")),
        )
        val tokyo = old.first { it.name == "Tokyo" }
        val osaka = old.first { it.name == "Osaka" }
        selection.scenes = listOf(
            scene(1, SceneTarget.Node(tokyo.id)),
            scene(2, SceneTarget.Group(7L)),
            scene(3, SceneTarget.Node(999L)),
        )

        repo.replaceGroupProfiles(7L, listOf(node("Tokyo"), node("Osaka", server = "b.example.com")))

        val after = repo.observeByGroup(7L).first()
        val newTokyo = after.first { it.name == "Tokyo" }
        val newOsaka = after.first { it.name == "Osaka" }
        assertTrue(newTokyo.id != tokyo.id)
        assertTrue(newOsaka.id != osaka.id)
        assertEquals(SceneTarget.Node(newTokyo.id), selection.scenes.first { it.id == 1L }.target)
        assertEquals(SceneTarget.Group(7L), selection.scenes.first { it.id == 2L }.target)
        assertEquals(SceneTarget.Node(999L), selection.scenes.first { it.id == 3L }.target)
        assertTrue(selection.logs.single().contains("scene remapped: group=7 scene=1"))
        assertTrue(logs.single().contains("newId=${newTokyo.id}"))

        // Second refresh: Osaka disappears → its scene target becomes null.
        selection.scenes = listOf(scene(4, SceneTarget.Node(newOsaka.id)))
        selection.logs.clear()
        logs.clear()
        repo.replaceGroupProfiles(7L, listOf(node("Tokyo")))

        val updatedScene = selection.scenes.first { it.id == 4L }
        assertNull(updatedScene.target)
        val line = selection.logs.single()
        assertTrue(line.contains("scene target cleared: group=7 scene=4"))
        assertTrue(line.contains("oldKey=VLESS|b.example.com|443|Osaka"))
        assertTrue(line.contains("fallback=null"))
        assertEquals(line, logs.single())
    }

    @Test
    fun `favorite latency and country survive a refresh by nodeKey`() = runBlocking {
        val seeded = seed(7L, listOf(node("Tokyo")))
        val old = seeded.single().copy(favorite = true, latencyMs = 123L, country = "JP")
        dao.upsert(old.toEntity())

        repo.replaceGroupProfiles(7L, listOf(node("Tokyo")))

        val after = repo.observeByGroup(7L).first().single()
        assertTrue(after.id != old.id)
        assertTrue(after.favorite)
        assertEquals(123L, after.latencyMs)
        assertEquals("JP", after.country)
        // A new node gets the refreshed defaults.
        val brandNew = repo.observeByGroup(7L).first().firstOrNull { it.name == "New" }
        assertNull(brandNew)
    }

    @Test
    fun `health samples move to the new id with primary-key replace`() = runBlocking {
        val old = seed(7L, listOf(node("Tokyo"))).single()
        latency.rows += LatencySampleEntity(profileId = old.id, atMs = 1_000L, latencyMs = 42L)
        latency.rows += LatencySampleEntity(profileId = old.id, atMs = 2_000L, latencyMs = 50L)
        // A sample already under the next id at the same instant must be replaced.
        val newId = 2L
        latency.rows += LatencySampleEntity(profileId = newId, atMs = 1_000L, latencyMs = 999L)

        repo.replaceGroupProfiles(7L, listOf(node("Tokyo")))

        val after = repo.observeByGroup(7L).first().single()
        assertEquals(newId, after.id)
        assertTrue(latency.rows.none { it.profileId == old.id })
        val moved = latency.rows.filter { it.profileId == newId }.sortedBy { it.atMs }
        assertEquals(listOf(42L, 50L), moved.map { it.latencyMs })
        assertEquals(listOf(1_000L, 2_000L), moved.map { it.atMs })
        assertFalse(latency.rows.any { it.latencyMs == 999L })
    }

    @Test
    fun `per-app node routes remap by identity and vanished ones fall back to default`() = runBlocking {
        val old = seed(7L, listOf(node("Tokyo"), node("Osaka", server = "b.example.com")))
        val tokyo = old.first { it.name == "Tokyo" }
        val osaka = old.first { it.name == "Osaka" }
        selection.perAppRoutes = mapOf(
            "com.example.browser" to AppRoute.Node(tokyo.id),
            "com.example.chat" to AppRoute.Node(osaka.id),
            "com.example.direct" to AppRoute.Direct,
            "com.example.other" to AppRoute.Node(999L),
        )
        selection.logs.clear()
        logs.clear()

        // Refresh drops Osaka, keeps Tokyo under a new row id.
        repo.replaceGroupProfiles(7L, listOf(node("Tokyo")))

        val afterTokyo = repo.observeByGroup(7L).first().single { it.name == "Tokyo" }
        val routes = selection.perAppRoutes
        assertEquals(AppRoute.Node(afterTokyo.id), routes["com.example.browser"])
        assertEquals(null, routes["com.example.chat"])
        assertEquals(AppRoute.Direct, routes["com.example.direct"])
        assertEquals(AppRoute.Node(999L), routes["com.example.other"])
        val lines = selection.logs
        assertTrue(lines.any { it.startsWith("per-app remapped: group=7 package=com.example.browser") && it.contains("newId=${afterTokyo.id}") })
        assertTrue(lines.any {
            it.contains("per-app cleared: group=7 package=com.example.chat") &&
                it.contains("oldKey=VLESS|b.example.com|443|Osaka") &&
                it.contains("fallback=default")
        })
        assertEquals(lines.size, logs.size)
    }
}
