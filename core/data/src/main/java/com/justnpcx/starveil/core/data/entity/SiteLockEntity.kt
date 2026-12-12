package com.justnpcx.starveil.core.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A site that must always leave through one node.
 *
 * The node is stored by its definition, not its id: ids change on every
 * subscription refresh, definitions do not. [domains] is `;`-separated rather
 * than a second table — a lock is a short list of suffixes and a join would be
 * more machinery than the data deserves.
 */
@Entity(tableName = "site_lock")
data class SiteLockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val domains: String,
    val nodeName: String,
    val nodeServer: String,
    val nodePort: Int,
)
