package com.justnpcx.starveil.feature.ssh.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SshGroupDao {
    @Query("SELECT * FROM ssh_group ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    fun observeAll(): Flow<List<SshGroupEntity>>

    @Query("SELECT * FROM ssh_group ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    suspend fun getAll(): List<SshGroupEntity>

    @Query("SELECT * FROM ssh_group WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshGroupEntity)

    @Query("DELETE FROM ssh_group WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface SshHostDao {
    @Query("SELECT * FROM ssh_host ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    fun observeAll(): Flow<List<SshHostEntity>>

    @Query("SELECT * FROM ssh_host ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    suspend fun getAll(): List<SshHostEntity>

    @Query("SELECT * FROM ssh_host WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshHostEntity?

    @Query("SELECT * FROM ssh_host WHERE group_uuid = :groupUuid ORDER BY uuid ASC")
    suspend fun getByGroup(groupUuid: String): List<SshHostEntity>

    @Query("SELECT * FROM ssh_host WHERE key_uuid = :keyUuid ORDER BY uuid ASC")
    suspend fun getByKey(keyUuid: String): List<SshHostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshHostEntity)

    @Update
    suspend fun update(entity: SshHostEntity)

    @Query("DELETE FROM ssh_host WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface SshKeyDao {
    @Query("SELECT * FROM ssh_key ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    fun observeAll(): Flow<List<SshKeyEntity>>

    @Query("SELECT * FROM ssh_key ORDER BY name COLLATE NOCASE ASC, uuid ASC")
    suspend fun getAll(): List<SshKeyEntity>

    @Query("SELECT * FROM ssh_key WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshKeyEntity?

    @Query("SELECT * FROM ssh_key WHERE fingerprint = :fingerprint ORDER BY created_at ASC, uuid ASC")
    suspend fun getByFingerprint(fingerprint: String): List<SshKeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshKeyEntity)

    @Query("DELETE FROM ssh_key WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface SshKnownHostDao {
    @Query("SELECT * FROM ssh_known_host WHERE address = :address ORDER BY port ASC, algorithm ASC")
    fun observeByAddress(address: String): Flow<List<SshKnownHostEntity>>

    @Query("SELECT * FROM ssh_known_host WHERE address = :address ORDER BY port ASC, algorithm ASC")
    suspend fun getByAddress(address: String): List<SshKnownHostEntity>

    @Query("SELECT * FROM ssh_known_host WHERE address = :address AND port = :port AND algorithm = :algorithm")
    suspend fun getByKey(address: String, port: Int, algorithm: String): SshKnownHostEntity?

    @Query("SELECT * FROM ssh_known_host ORDER BY address ASC, port ASC, algorithm ASC")
    suspend fun getAll(): List<SshKnownHostEntity>

    @Query("SELECT * FROM ssh_known_host WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshKnownHostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshKnownHostEntity)

    @Query("DELETE FROM ssh_known_host WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entity: SshKnownHostHistoryEntity)

    @Query("SELECT * FROM ssh_known_host_history WHERE known_host_uuid = :uuid ORDER BY replaced_at DESC, id DESC")
    suspend fun getHistory(uuid: String): List<SshKnownHostHistoryEntity>
}

@Dao
interface SshSnippetDao {
    @Query("SELECT * FROM ssh_snippet ORDER BY enabled DESC, origin DESC, name COLLATE NOCASE ASC, uuid ASC")
    fun observeAll(): Flow<List<SshSnippetEntity>>

    @Query("SELECT * FROM ssh_snippet ORDER BY enabled DESC, origin DESC, name COLLATE NOCASE ASC, uuid ASC")
    suspend fun getAll(): List<SshSnippetEntity>

    @Query("SELECT * FROM ssh_snippet WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshSnippetEntity?

    @Query("SELECT * FROM ssh_snippet WHERE builtin_key = :builtinKey LIMIT 1")
    suspend fun getByBuiltinKey(builtinKey: String): SshSnippetEntity?

    @Query("SELECT * FROM ssh_snippet WHERE scope = 'host' AND host_uuid = :hostUuid ORDER BY uuid ASC")
    suspend fun getHostSnippets(hostUuid: String): List<SshSnippetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshSnippetEntity)

    @Query("DELETE FROM ssh_snippet WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface SshForwardRuleDao {
    @Query(
        "SELECT * FROM ssh_forward_rule WHERE host_uuid = :hostUuid " +
            "ORDER BY CASE type WHEN 'local' THEN 0 WHEN 'remote' THEN 1 ELSE 2 END, " +
            "listen_port ASC, uuid ASC",
    )
    fun observeByHost(hostUuid: String): Flow<List<SshForwardRuleEntity>>

    @Query(
        "SELECT * FROM ssh_forward_rule WHERE host_uuid = :hostUuid " +
            "ORDER BY CASE type WHEN 'local' THEN 0 WHEN 'remote' THEN 1 ELSE 2 END, " +
            "listen_port ASC, uuid ASC",
    )
    suspend fun getByHost(hostUuid: String): List<SshForwardRuleEntity>

    @Query("SELECT * FROM ssh_forward_rule ORDER BY uuid ASC")
    suspend fun getAll(): List<SshForwardRuleEntity>

    @Query("SELECT * FROM ssh_forward_rule WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshForwardRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshForwardRuleEntity)

    @Query("DELETE FROM ssh_forward_rule WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("DELETE FROM ssh_forward_rule WHERE host_uuid = :hostUuid")
    suspend fun deleteByHost(hostUuid: String)
}

@Dao
interface SshSessionDao {
    @Query("SELECT * FROM ssh_session WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): SshSessionEntity?

    @Query("SELECT * FROM ssh_session ORDER BY created_at ASC, uuid ASC")
    suspend fun getAll(): List<SshSessionEntity>

    @Query("SELECT * FROM ssh_session ORDER BY created_at ASC, uuid ASC")
    fun observeAll(): Flow<List<SshSessionEntity>>

    @Query("UPDATE ssh_session SET is_current = 0")
    suspend fun clearCurrent()

    @Query("SELECT * FROM ssh_session WHERE host_uuid = :hostUuid ORDER BY ordinal ASC")
    suspend fun getByHost(hostUuid: String): List<SshSessionEntity>

    @Query("DELETE FROM ssh_session WHERE host_uuid = :hostUuid")
    suspend fun deleteByHost(hostUuid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshSessionEntity)

    @Query("DELETE FROM ssh_session WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("SELECT COUNT(*) FROM ssh_session WHERE state IN ('connected', 'reconnecting')")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM ssh_session WHERE state IN ('connected', 'reconnecting')")
    suspend fun activeCount(): Int
}

@Dao
interface SshTombstoneDao {
    @Query("SELECT * FROM ssh_tombstone WHERE entity_type = :type AND uuid = :uuid")
    suspend fun get(type: String, uuid: String): SshTombstoneEntity?

    @Query("SELECT * FROM ssh_tombstone ORDER BY entity_type ASC, uuid ASC")
    suspend fun getAll(): List<SshTombstoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshTombstoneEntity)

    @Query("DELETE FROM ssh_tombstone WHERE entity_type = :type AND uuid = :uuid")
    suspend fun delete(type: String, uuid: String)
}

@Dao
interface SshDeviceDao {
    @Query("SELECT * FROM ssh_device WHERE is_self = 1 LIMIT 1")
    suspend fun getSelf(): SshDeviceEntity?

    @Query("SELECT * FROM ssh_device WHERE device_id = :deviceId")
    suspend fun getByDeviceId(deviceId: String): SshDeviceEntity?

    @Query("SELECT * FROM ssh_device ORDER BY first_seen_at ASC")
    suspend fun getAll(): List<SshDeviceEntity>

    @Query("SELECT * FROM ssh_device ORDER BY first_seen_at ASC")
    fun observeAll(): Flow<List<SshDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshDeviceEntity)

    @Query("UPDATE ssh_device SET name = :name WHERE device_id = :deviceId")
    suspend fun rename(deviceId: String, name: String)
}

@Dao
interface SshSyncStateDao {
    @Query("SELECT * FROM ssh_sync_state WHERE id = 1")
    suspend fun get(): SshSyncStateEntity?

    @Query("SELECT * FROM ssh_sync_state WHERE id = 1")
    fun observe(): Flow<SshSyncStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshSyncStateEntity)

    @Query("UPDATE ssh_sync_state SET pending_upload = 0 WHERE id = 1")
    suspend fun clearPendingUpload()
}

@Dao
interface SshSyncBlobDao {
    @Query("SELECT * FROM ssh_sync_blob WHERE kind = :kind")
    suspend fun get(kind: String): SshSyncBlobEntity?

    @Query("SELECT * FROM ssh_sync_blob ORDER BY kind ASC")
    suspend fun getAll(): List<SshSyncBlobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshSyncBlobEntity)

    @Query("DELETE FROM ssh_sync_blob WHERE kind = :kind")
    suspend fun delete(kind: String)
}

@Dao
interface SshWebdavDao {
    @Query("SELECT * FROM ssh_webdav_config WHERE id = 1")
    suspend fun get(): SshWebdavConfigEntity?

    @Query("SELECT * FROM ssh_webdav_config WHERE id = 1")
    fun observe(): Flow<SshWebdavConfigEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshWebdavConfigEntity)
}
