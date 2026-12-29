package com.justnpcx.starveil.feature.ssh.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The five sync columns shared by every synced entity (task book §数据模型).
 * Local-only columns are deliberately excluded from content_hash.
 */
data class SyncColumns(
    @ColumnInfo(name = "lamport") val lamport: Long = 0,
    @ColumnInfo(name = "device_id") val deviceId: String = "",
    @ColumnInfo(name = "parent_hash") val parentHash: String? = null,
    @ColumnInfo(name = "ancestor_hashes", defaultValue = "'[]'") val ancestorHashes: String = "[]",
    @ColumnInfo(name = "content_hash") val contentHash: String = "",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0,
)

/**
 * All SSH tables, created once at version 1.
 *
 * NO physical FOREIGN KEY anywhere (task book §逻辑引用律): cross-table
 * references are logical refs with indexes only, so sync merges with missing
 * targets stay legal; integrity is maintained by single transactions in
 * SshStore.
 */
@Entity(tableName = "ssh_group")
data class SshGroupEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @Embedded val sync: SyncColumns = SyncColumns(),
)

@Entity(
    tableName = "ssh_host",
    indices = [
        Index("group_uuid"),
        Index("key_uuid"),
        Index("jump_host_uuid"),
        Index("last_connected_at"),
    ],
)
data class SshHostEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "group_uuid") val groupUuid: String? = null,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "port") val port: Int = 22,
    @ColumnInfo(name = "username") val username: String,
    /** direct / split / node */
    @ColumnInfo(name = "route") val route: String = "direct",
    @ColumnInfo(name = "node_name") val nodeName: String? = null,
    @ColumnInfo(name = "node_server") val nodeServer: String? = null,
    @ColumnInfo(name = "node_port") val nodePort: Int? = null,
    /** key / password / password_2fa */
    @ColumnInfo(name = "auth_method") val authMethod: String = "key",
    @ColumnInfo(name = "key_uuid") val keyUuid: String? = null,
    @ColumnInfo(name = "password_save_intent", defaultValue = "0") val passwordSaveIntent: Int = 0,
    @ColumnInfo(name = "password_ciphertext") val passwordCiphertext: ByteArray? = null,
    @ColumnInfo(name = "secret_rev") val secretRev: String? = null,
    @ColumnInfo(name = "secret_rev_local") val secretRevLocal: String? = null,
    @ColumnInfo(name = "password_sync", defaultValue = "0") val passwordSync: Int = 0,
    @ColumnInfo(name = "password_sync_effective", defaultValue = "0") val passwordSyncEffective: Int = 0,
    @ColumnInfo(name = "tmux_enabled", defaultValue = "1") val tmuxEnabled: Int = 1,
    @ColumnInfo(name = "tmux_session", defaultValue = "'starveil'") val tmuxSession: String = "starveil",
    @ColumnInfo(name = "tmux_exclusive", defaultValue = "0") val tmuxExclusive: Int = 0,
    @ColumnInfo(name = "osc52_enabled", defaultValue = "0") val osc52Enabled: Int = 0,
    @ColumnInfo(name = "osc52_effective", defaultValue = "0") val osc52Effective: Int = 0,
    @ColumnInfo(name = "font_size_dp") val fontSizeDp: Double? = null,
    @ColumnInfo(name = "font_family") val fontFamily: String? = null,
    @ColumnInfo(name = "color_scheme") val colorScheme: String? = null,
    @ColumnInfo(name = "jump_host_uuid") val jumpHostUuid: String? = null,
    /** Remaining jump hops after jump_host_uuid as a JSON string array (null = none). */
    @ColumnInfo(name = "jump_chain_json") val jumpChainJson: String? = null,
    @ColumnInfo(name = "last_connected_at") val lastConnectedAt: Long? = null,
    @Embedded val sync: SyncColumns = SyncColumns(),
) {
    // ByteArray in a data class: equality/hashCode must be identity-based to
    // avoid Room warning surprises; versioning compares content fields only.
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

@Entity(tableName = "ssh_key")
data class SshKeyEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "name") val name: String,
    /** ed25519 / ecdsa-p256 / rsa */
    @ColumnInfo(name = "algorithm") val algorithm: String,
    @ColumnInfo(name = "public_key") val publicKey: String,
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "private_ciphertext") val privateCiphertext: ByteArray? = null,
    @ColumnInfo(name = "private_encrypted", defaultValue = "0") val privateEncrypted: Int = 0,
    /** generated / imported */
    @ColumnInfo(name = "source") val source: String = "generated",
    @ColumnInfo(name = "sync_opt_in", defaultValue = "0") val syncOptIn: Int = 0,
    @ColumnInfo(name = "sync_opt_in_effective", defaultValue = "0") val syncOptInEffective: Int = 0,
    @ColumnInfo(name = "secret_rev") val secretRev: String? = null,
    @ColumnInfo(name = "secret_rev_local") val secretRevLocal: String? = null,
    @ColumnInfo(name = "require_auth_each_connect", defaultValue = "0") val requireAuthEachConnect: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @Embedded val sync: SyncColumns = SyncColumns(),
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

@Entity(
    tableName = "ssh_known_host",
    indices = [Index(value = ["address", "port", "algorithm"], unique = true)],
)
data class SshKnownHostEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "port") val port: Int,
    @ColumnInfo(name = "algorithm") val algorithm: String,
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    /** local / sync / sync_confirmed (local-only, never synced as confirmed) */
    @ColumnInfo(name = "trust_source") val trustSource: String,
    @ColumnInfo(name = "trusted_at") val trustedAt: Long,
    @ColumnInfo(name = "source_device") val sourceDevice: String? = null,
    @Embedded val sync: SyncColumns = SyncColumns(),
)

@Entity(
    tableName = "ssh_known_host_history",
    indices = [Index("known_host_uuid")],
)
data class SshKnownHostHistoryEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "known_host_uuid") val knownHostUuid: String,
    @ColumnInfo(name = "old_fingerprint") val oldFingerprint: String,
    @ColumnInfo(name = "replaced_at") val replacedAt: Long,
    /** user_update / rollback */
    @ColumnInfo(name = "reason") val reason: String,
)

@Entity(
    tableName = "ssh_snippet",
    indices = [Index("host_uuid")],
)
data class SshSnippetEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "command") val command: String,
    /** global / host */
    @ColumnInfo(name = "scope") val scope: String,
    @ColumnInfo(name = "host_uuid") val hostUuid: String? = null,
    @ColumnInfo(name = "enabled", defaultValue = "1") val enabled: Int = 1,
    /** builtin / user */
    @ColumnInfo(name = "origin") val origin: String = "user",
    @ColumnInfo(name = "builtin_key") val builtinKey: String? = null,
    @Embedded val sync: SyncColumns = SyncColumns(),
)

@Entity(
    tableName = "ssh_forward_rule",
    indices = [Index("host_uuid")],
)
data class SshForwardRuleEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "host_uuid") val hostUuid: String,
    /** local / remote / dynamic (UI labels L / R / D) */
    @ColumnInfo(name = "type") val type: String,
    @ColumnInfo(name = "listen_address") val listenAddress: String = "127.0.0.1",
    @ColumnInfo(name = "listen_port") val listenPort: Int,
    @ColumnInfo(name = "target_address") val targetAddress: String? = null,
    @ColumnInfo(name = "target_port") val targetPort: Int? = null,
    @ColumnInfo(name = "enabled", defaultValue = "1") val enabled: Int = 1,
    /** Synced intent: allow binding a non-loopback address (LAN). */
    @ColumnInfo(name = "bind_lan", defaultValue = "0") val bindLan: Int = 0,
    /** Local-only effective value (F-segment degradation law). */
    @ColumnInfo(name = "bind_lan_effective", defaultValue = "0") val bindLanEffective: Int = 0,
    @Embedded val sync: SyncColumns = SyncColumns(),
)

/** Local-only, never synced. */
@Entity(
    tableName = "ssh_session",
    indices = [Index("host_uuid")],
)
data class SshSessionEntity(
    @PrimaryKey @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "host_uuid") val hostUuid: String,
    @ColumnInfo(name = "tmux_name") val tmuxName: String,
    @ColumnInfo(name = "ordinal") val ordinal: Int,
    /** connected / reconnecting / suspended / retained_disconnected */
    @ColumnInfo(name = "state") val state: String,
    @ColumnInfo(name = "suspend_reason") val suspendReason: String? = null,
    @ColumnInfo(name = "reconnect_attempt", defaultValue = "0") val reconnectAttempt: Int = 0,
    @ColumnInfo(name = "next_retry_at") val nextRetryAt: Long? = null,
    @ColumnInfo(name = "is_current", defaultValue = "0") val isCurrent: Int = 0,
    @ColumnInfo(name = "host_name_snapshot") val hostNameSnapshot: String,
    @ColumnInfo(name = "host_address_snapshot") val hostAddressSnapshot: String,
    @ColumnInfo(name = "route_snapshot") val routeSnapshot: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_active_at") val lastActiveAt: Long,
)

@Entity(tableName = "ssh_tombstone", primaryKeys = ["entity_type", "uuid"])
data class SshTombstoneEntity(
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "uuid") val uuid: String,
    @ColumnInfo(name = "lamport") val lamport: Long,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "parent_hash") val parentHash: String,
    @ColumnInfo(name = "ancestor_hashes", defaultValue = "'[]'") val ancestorHashes: String = "[]",
    @ColumnInfo(name = "deleted_at") val deletedAt: Long,
    @ColumnInfo(name = "rev") val rev: Int? = null,
)

@Entity(tableName = "ssh_device")
data class SshDeviceEntity(
    @PrimaryKey @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "first_seen_at") val firstSeenAt: Long,
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long,
    @ColumnInfo(name = "is_self", defaultValue = "0") val isSelf: Int = 0,
    @ColumnInfo(name = "ack_rev", defaultValue = "0") val ackRev: Int = 0,
    @ColumnInfo(name = "revoked_at") val revokedAt: Long? = null,
)

@Entity(tableName = "ssh_sync_state")
data class SshSyncStateEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int = 1,
    @ColumnInfo(name = "rev", defaultValue = "0") val rev: Int = 0,
    @ColumnInfo(name = "max_seen_rev", defaultValue = "0") val maxSeenRev: Int = 0,
    @ColumnInfo(name = "webdav_head_rev", defaultValue = "0") val webdavHeadRev: Int = 0,
    @ColumnInfo(name = "wrapped_vmk_passphrase") val wrappedVmkPassphrase: ByteArray? = null,
    @ColumnInfo(name = "wrapped_vmk_recovery") val wrappedVmkRecovery: ByteArray? = null,
    @ColumnInfo(name = "wrapped_vmk_biometric") val wrappedVmkBiometric: ByteArray? = null,
    @ColumnInfo(name = "kdf_salt") val kdfSalt: ByteArray? = null,
    @ColumnInfo(name = "recovery_salt") val recoverySalt: ByteArray? = null,
    @ColumnInfo(name = "wrapped_recovery_key") val wrappedRecoveryKey: ByteArray? = null,
    @ColumnInfo(name = "kdf_params") val kdfParams: String? = null,
    @ColumnInfo(name = "subscription_sync_enabled", defaultValue = "0") val subscriptionSyncEnabled: Int = 0,
    @ColumnInfo(name = "pending_upload", defaultValue = "0") val pendingUpload: Int = 0,
    @ColumnInfo(name = "local_change_counter", defaultValue = "0") val localChangeCounter: Long = 0,
    @ColumnInfo(name = "builtin_seed_version", defaultValue = "0") val builtinSeedVersion: Int = 0,
    @ColumnInfo(name = "lamport_counter", defaultValue = "0") val lamportCounter: Long = 0,
    @ColumnInfo(name = "last_head_hash") val lastHeadHash: String? = null,
    @ColumnInfo(name = "paused_head_rev") val pausedHeadRev: Int? = null,
    @ColumnInfo(name = "paused_head_hash") val pausedHeadHash: String? = null,
    @ColumnInfo(name = "paused_reason") val pausedReason: String? = null,
    @ColumnInfo(name = "inflight_rev") val inflightRev: Int? = null,
    @ColumnInfo(name = "inflight_object_hash") val inflightObjectHash: String? = null,
    @ColumnInfo(name = "inflight_parent_hash") val inflightParentHash: String? = null,
    @ColumnInfo(name = "inflight_change_counter") val inflightChangeCounter: Long? = null,
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

@Entity(tableName = "ssh_sync_blob")
data class SshSyncBlobEntity(
    @PrimaryKey @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "lamport") val lamport: Long = 0,
    @ColumnInfo(name = "device_id") val deviceId: String = "",
    @ColumnInfo(name = "parent_hash") val parentHash: String? = null,
    @ColumnInfo(name = "ancestor_hashes", defaultValue = "'[]'") val ancestorHashes: String = "[]",
    @ColumnInfo(name = "content_hash") val contentHash: String = "",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0,
)

@Entity(tableName = "ssh_webdav_config")
data class SshWebdavConfigEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int = 1,
    @ColumnInfo(name = "url") val url: String? = null,
    @ColumnInfo(name = "username") val username: String? = null,
    @ColumnInfo(name = "password_ciphertext") val passwordCiphertext: ByteArray? = null,
    @ColumnInfo(name = "auto_sync", defaultValue = "0") val autoSync: Int = 0,
    @ColumnInfo(name = "last_sync_at") val lastSyncAt: Long? = null,
    @ColumnInfo(name = "last_result") val lastResult: String? = null,
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}
