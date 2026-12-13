package com.justnpcx.starveil.core.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteLockDao {

    @Query("SELECT * FROM site_lock ORDER BY id ASC")
    fun observeAll(): Flow<List<SiteLockEntity>>

    @Query("SELECT * FROM site_lock ORDER BY id ASC")
    suspend fun all(): List<SiteLockEntity>

    @Insert
    suspend fun insert(lock: SiteLockEntity): Long

    @Query("DELETE FROM site_lock WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        "UPDATE site_lock SET domains = :domains, nodeName = :name, " +
            "nodeServer = :server, nodePort = :port WHERE id = :id",
    )
    suspend fun update(id: Long, domains: String, name: String, server: String, port: Int)
}
