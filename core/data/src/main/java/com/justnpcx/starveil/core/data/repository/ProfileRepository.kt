package com.justnpcx.starveil.core.data.repository

import com.justnpcx.starveil.core.data.dao.LatencySampleDao
import com.justnpcx.starveil.core.data.dao.ProfileDao
import com.justnpcx.starveil.core.data.entity.ProfileEntity
import com.justnpcx.starveil.core.data.entity.SettingsJson
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Profiles, in domain-model terms. Feature modules depend on this
 * interface, never on [ProfileDao] — the data-layer boundary.
 */
interface ProfileRepository {
    fun observeAll(): Flow<List<Profile>>
    fun observeByGroup(groupId: Long): Flow<List<Profile>>
    suspend fun getById(id: Long): Profile?
    suspend fun upsert(profile: Profile): Long

    /**
     * Store several profiles at once.
     *
     * The default delegates to [upsert] in sequence; the Room implementation
     * issues one batch INSERT to SQLite, avoiding per-row transaction overhead.
     */
    suspend fun upsertAll(profiles: List<Profile>): List<Long> {
        return profiles.map { upsert(it) }
    }

    suspend fun deleteById(id: Long)

    /**
     * Star or unstar a node.
     *
     * The default is a read-modify-write through [upsert], which is correct for
     * any implementation; the real repository overrides it with a single
     * UPDATE so a pin does not rewrite the settings JSON.
     */
    suspend fun setFavorite(id: Long, favorite: Boolean) {
        val profile = getById(id) ?: return
        if (profile.favorite == favorite) return
        upsert(profile.copy(favorite = favorite))
    }

    /**
     * Update country code in place without rewriting settings JSON.
     */
    suspend fun setCountry(id: Long, country: String) {
        val profile = getById(id) ?: return
        if (profile.country == country) return
        upsert(profile.copy(country = country))
    }

    /**
     * Remove every profile in [groupId] in one statement. Used when a group is
     * deleted: a subscription's nodes are the group, so they go with it.
     */
    suspend fun deleteByGroup(groupId: Long)

    /**
     * Replace every profile in [groupId] with [profiles] — the subscription
     * refresh path. Runs in one transaction so a failure cannot leave the
     * group half-updated (the caller keeps the last-good set instead).
     */
    suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>)
}

/**
 * Persists a selection change after a subscription refresh swapped a group's
 * rows. Implemented by the preference store; the default no-op keeps DAO-only
 * fakes working.
 *
 * Returns one diagnostic line per changed reference (target, scene), empty when
 * nothing changed.
 */
interface ConnectionTargetRemapSink {
    suspend fun remapAfterGroupRefresh(
        groupId: Long,
        remapped: Map<Long, Long>,
        vanished: Map<Long, String>,
    ): List<String>
}

/** Where the remap diagnostic lines go (logcat in production, no-op in tests). */
fun interface ConnectionTargetRemapLog {
    fun line(text: String)
}

class RoomProfileRepository @Inject constructor(
    private val dao: ProfileDao,
    /** Null only in small DAO fakes; production supplies the shared repair service. */
    private val chainIntegrity: ChainReferenceIntegrity? = null,
    /** Persists the selected target across a refresh; null in DAO-only fakes. */
    private val remapSink: ConnectionTargetRemapSink? = null,
    private val remapLog: ConnectionTargetRemapLog = ConnectionTargetRemapLog { },
    /** Carries the selected node's curve across a refresh; null in DAO-only fakes. */
    private val latencyDao: LatencySampleDao? = null,
    /** Wraps replace + sample migration in one DB transaction; identity in fakes. */
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeByGroup(groupId: Long): Flow<List<Profile>> =
        dao.observeByGroup(groupId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getById(id: Long): Profile? = dao.getById(id)?.toDomain()

    override suspend fun upsert(profile: Profile): Long {
        // Per-protocol settings (UUID / password / REALITY keys) live in
        // settingsJson. Preserve the stored blob when the caller passes a
        // profile without settings — e.g. a latency-only update must never
        // silently wipe credentials.
        val settingsJson = when {
            profile.settings != null -> SettingsJson.encode(profile.settings)
            profile.id != 0L -> dao.getById(profile.id)?.settingsJson ?: EMPTY_SETTINGS
            else -> EMPTY_SETTINGS
        }
        return dao.upsert(profile.toEntity(settingsJson = settingsJson))
    }

    override suspend fun deleteById(id: Long) {
        dao.deleteById(id)
        chainIntegrity?.repair()
    }

    override suspend fun upsertAll(profiles: List<Profile>): List<Long> {
        if (profiles.isEmpty()) return emptyList()
        val entities = profiles.map { profile ->
            val settingsJson = when {
                profile.settings != null -> SettingsJson.encode(profile.settings)
                profile.id != 0L -> dao.getById(profile.id)?.settingsJson ?: EMPTY_SETTINGS
                else -> EMPTY_SETTINGS
            }
            profile.toEntity(settingsJson = settingsJson)
        }
        return dao.upsertAll(entities)
    }

    override suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    override suspend fun setCountry(id: Long, country: String) = dao.setCountry(id, country)

    override suspend fun deleteByGroup(groupId: Long) {
        dao.deleteByGroup(groupId)
        chainIntegrity?.repair()
    }

    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) {
        var remapped: Map<Long, Long> = emptyMap()
        var vanished: Map<Long, String> = emptyMap()
        var hadPrevious = false
        // The replace deletes and re-inserts every row, so every id changed.
        // Re-match the old rows to the new ones by identity (type + server +
        // port + name, with a settings digest when a key repeats) and carry
        // the user state, the selected target and the health curve across —
        // all inside one DB transaction so a crash cannot leave half-moved
        // rows.
        runInTransaction {
            val previous = dao.getAll().filter { it.groupId == groupId }.map { it.toDomain() }
            hadPrevious = previous.isNotEmpty()
            val preserved = preserveFronts(previous, profiles)
            dao.replaceGroup(groupId, preserved.map { it.copy(groupId = groupId).toEntity() })
            val inserted = dao.getAll().filter { it.groupId == groupId }.map { it.toDomain() }
            val mapping = identityRemap(previous, inserted)
            remapped = mapping.first
            vanished = mapping.second
            remapped.forEach { (oldId, newId) -> latencyDao?.remapProfileId(oldId, newId) }
            chainIntegrity?.repair()
        }
        if (hadPrevious && (remapped.isNotEmpty() || vanished.isNotEmpty())) {
            remapSink?.remapAfterGroupRefresh(groupId, remapped, vanished)
                ?.forEach { line -> remapLog.line(line) }
        }
    }

    private companion object {
        const val EMPTY_SETTINGS = "{}"
    }
}

/**
 * Old id → new id for every row whose identity survived a group replacement,
 * and old id → identity key for every row that disappeared.
 *
 * Identity is [Profile.nodeKey] (type + server + port + name). When a group
 * carries the same key more than once, the per-protocol settings digest
 * (SHA-256 of the encoded settings, first 12 hex chars) disambiguates.
 */
internal fun identityRemap(
    previous: List<Profile>,
    inserted: List<Profile>,
): Pair<Map<Long, Long>, Map<Long, String>> {
    val remapped = LinkedHashMap<Long, Long>()
    val vanished = LinkedHashMap<Long, String>()
    val oldCounts = previous.groupingBy { it.nodeKey }.eachCount()
    val newByKey = inserted.groupBy { it.nodeKey }
    previous.forEach { old ->
        val candidates = newByKey[old.nodeKey].orEmpty()
        val match = if (candidates.size <= 1) {
            candidates.firstOrNull()
        } else {
            val digest = settingsDigest(old)
            candidates.firstOrNull { settingsDigest(it) == digest }
        }
        val ambiguous = (oldCounts[old.nodeKey] ?: 0) > 1
        val key = if (ambiguous) old.nodeKey + "|" + settingsDigest(old) else old.nodeKey
        when {
            match == null -> vanished[old.id] = key
            match.id != old.id -> remapped[old.id] = match.id
        }
    }
    return remapped to vanished
}

private fun settingsDigest(profile: Profile): String {
    val encoded = SettingsJson.encode(profile.settings)
    val bytes = MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray(Charsets.UTF_8))
    return bytes.take(6).joinToString("") { "%02x".format(it) }
}

/** Unknown stored type names fall back to OTHER — never crash on old data. */
internal fun ProfileEntity.toDomain(): Profile {
    val profileType = runCatching { ProfileType.valueOf(type) }.getOrDefault(ProfileType.OTHER)
    return Profile(
        id = id,
        name = name,
        type = profileType,
        server = server,
        port = port,
        latencyMs = latencyMs,
        groupId = groupId,
        country = country,
        favorite = favorite,
        settings = SettingsJson.decode(settingsJson, profileType),
        frontNodeKey = frontNodeKey,
    )
}

internal fun Profile.toEntity(settingsJson: String = SettingsJson.encode(settings)): ProfileEntity =
    ProfileEntity(
        id = id,
        name = name,
        type = type.name,
        server = server,
        port = port,
        latencyMs = latencyMs,
        groupId = groupId,
        country = country,
        favorite = favorite,
        settingsJson = settingsJson,
        frontNodeKey = frontNodeKey,
    )
